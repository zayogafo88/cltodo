import { Hono } from 'hono';
import type { AppEnv } from '../types.ts';
import { requireAdmin, requireAuth } from '../middleware/auth.ts';
import { hashPassword } from '../utils/crypto.ts';
import { generateInviteCode } from '../utils/shareCode.ts';

export const adminRoutes = new Hono<AppEnv>();
adminRoutes.use('*', requireAuth, requireAdmin);

adminRoutes.get('/overview', async (c) => {
  const [users, lists, tasks, pending, allowPublicRow] = await Promise.all([
    c.env.DB.prepare(`SELECT COUNT(*) AS cnt FROM users`).first<{ cnt: number }>(),
    c.env.DB.prepare(`SELECT COUNT(*) AS cnt FROM lists WHERE deleted_at IS NULL`).first<{ cnt: number }>(),
    c.env.DB.prepare(`SELECT COUNT(*) AS cnt FROM tasks WHERE deleted_at IS NULL`).first<{ cnt: number }>(),
    c.env.DB.prepare(`SELECT COUNT(*) AS cnt FROM tasks WHERE deleted_at IS NULL AND is_completed = 0`).first<{ cnt: number }>(),
    c.env.DB.prepare(`SELECT value FROM system_settings WHERE key = 'allow_public_registration'`).first<{ value: string }>(),
  ]);

  return c.json({
    usersCount: users?.cnt ?? 0,
    listsCount: lists?.cnt ?? 0,
    tasksCount: tasks?.cnt ?? 0,
    pendingCount: pending?.cnt ?? 0,
    allowPublicRegistration: allowPublicRow?.value === 'true',
  });
});

adminRoutes.get('/users', async (c) => {
  const { results } = await c.env.DB.prepare(
    `SELECT u.id, u.username, u.role, u.is_active, u.created_at,
            (SELECT COUNT(*) FROM lists l WHERE l.owner_id = u.id AND l.deleted_at IS NULL) AS lists_count,
            (SELECT COUNT(*) FROM tasks t WHERE t.creator_id = u.id AND t.deleted_at IS NULL) AS tasks_count
     FROM users u
     ORDER BY u.role ASC, u.created_at ASC`
  ).all();

  return c.json({ users: results });
});

adminRoutes.patch('/users/:id', async (c) => {
  const targetId = c.req.param('id');
  const currentUser = c.get('user');
  const body = await c.req.json<{ is_active?: boolean | number }>();

  if (targetId === currentUser.id && body.is_active === false) {
    return c.json({ error: '不能禁用当前登录的管理员账号' }, 400);
  }

  const now = Date.now();
  const isActive = body.is_active ? 1 : 0;
  await c.env.DB.prepare(`UPDATE users SET is_active = ?1, updated_at = ?2 WHERE id = ?3`)
    .bind(isActive, now, targetId)
    .run();

  if (!isActive) {
    await c.env.DB.prepare(`DELETE FROM sessions WHERE user_id = ?1`).bind(targetId).run();
  }

  return c.json({ ok: true, is_active: isActive });
});

adminRoutes.post('/users/:id/reset-password', async (c) => {
  const targetId = c.req.param('id');
  const body = await c.req.json<{ newPassword?: string }>();
  const newPassword = body.newPassword ?? '';
  if (newPassword.length < 6) {
    return c.json({ error: '新密码长度至少为 6 位' }, 400);
  }

  const { hash, salt } = await hashPassword(newPassword);
  const now = Date.now();
  await c.env.DB.batch([
    c.env.DB.prepare(`UPDATE users SET password_hash = ?1, password_salt = ?2, updated_at = ?3 WHERE id = ?4`).bind(
      hash,
      salt,
      now,
      targetId
    ),
    c.env.DB.prepare(`DELETE FROM sessions WHERE user_id = ?1`).bind(targetId),
  ]);

  return c.json({ ok: true });
});

adminRoutes.delete('/users/:id', async (c) => {
  const targetId = c.req.param('id');
  const currentUser = c.get('user');
  if (targetId === currentUser.id) {
    return c.json({ error: '不能删除当前管理员账号' }, 400);
  }
  await c.env.DB.prepare(`DELETE FROM users WHERE id = ?1`).bind(targetId).run();
  return c.json({ ok: true });
});

adminRoutes.patch('/settings', async (c) => {
  const body = await c.req.json<{ allowPublicRegistration?: boolean }>();
  const now = Date.now();
  if (body.allowPublicRegistration !== undefined) {
    await c.env.DB.prepare(
      `INSERT INTO system_settings (key, value, updated_at) VALUES ('allow_public_registration', ?1, ?2)
       ON CONFLICT(key) DO UPDATE SET value = ?1, updated_at = ?2`
    )
      .bind(body.allowPublicRegistration ? 'true' : 'false', now)
      .run();
  }
  return c.json({ ok: true, allowPublicRegistration: Boolean(body.allowPublicRegistration) });
});

adminRoutes.get('/invites', async (c) => {
  const { results } = await c.env.DB.prepare(
    `SELECT * FROM invite_codes ORDER BY created_at DESC LIMIT 100`
  ).all();
  return c.json({ invites: results });
});

adminRoutes.post('/invites', async (c) => {
  const admin = c.get('user');
  const body = await c.req.json<{ maxUses?: number; expiresInDays?: number | null }>();
  const maxUses = Math.max(1, Math.min(1000, Number(body.maxUses ?? 1)));
  const now = Date.now();
  const expiresAt = body.expiresInDays ? now + Number(body.expiresInDays) * 24 * 60 * 60 * 1000 : null;
  const code = generateInviteCode();

  await c.env.DB.prepare(
    `INSERT INTO invite_codes (code, created_by, max_uses, used_count, expires_at, revoked, created_at)
     VALUES (?1, ?2, ?3, 0, ?4, 0, ?5)`
  )
    .bind(code, admin.id, maxUses, expiresAt, now)
    .run();

  const invite = await c.env.DB.prepare(`SELECT * FROM invite_codes WHERE code = ?1`).bind(code).first();
  return c.json({ invite }, 201);
});

adminRoutes.delete('/invites/:code', async (c) => {
  const code = c.req.param('code').toUpperCase();
  await c.env.DB.prepare(`UPDATE invite_codes SET revoked = 1 WHERE code = ?1`).bind(code).run();
  return c.json({ ok: true });
});
