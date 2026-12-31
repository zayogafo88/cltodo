import { Hono } from 'hono';
import type { AppEnv } from '../types.ts';
import {
  constantTimeEqual,
  createBearerToken,
  generateId,
  hashPassword,
  verifyPassword,
} from '../utils/crypto.ts';
import { normalizeCode } from '../utils/shareCode.ts';
import { requireAuth } from '../middleware/auth.ts';

const SESSION_TTL_MS = 1000 * 60 * 60 * 24 * 30; // 30 days

async function ensureDefaultList(db: D1Database, userId: string, now: number): Promise<void> {
  const existing = await db
    .prepare(`SELECT id FROM lists WHERE owner_id = ?1 AND is_default = 1 AND deleted_at IS NULL`)
    .bind(userId)
    .first();
  if (existing) return;

  const listId = generateId();
  await db.batch([
    db
      .prepare(
        `INSERT INTO lists (id, owner_id, name, icon, theme_color, theme_gradient, is_default, sort_order, created_at, updated_at)
         VALUES (?1, ?2, '任务', '📥', '#334155', 'theme-graphite', 1, 0, ?3, ?3)`
      )
      .bind(listId, userId, now),
    db
      .prepare(`INSERT INTO list_members (list_id, user_id, role, joined_at) VALUES (?1, ?2, 'owner', ?3)`)
      .bind(listId, userId, now),
  ]);
}

async function getSetting(db: D1Database, key: string, fallback = 'false'): Promise<string> {
  const row = await db.prepare(`SELECT value FROM system_settings WHERE key = ?1`).bind(key).first<{ value: string }>();
  return row?.value ?? fallback;
}

export const authRoutes = new Hono<AppEnv>();

authRoutes.get('/bootstrap-status', async (c) => {
  const adminRow = await c.env.DB.prepare(`SELECT id FROM users WHERE role = 'admin' LIMIT 1`).first();
  const allowPublic = (await getSetting(c.env.DB, 'allow_public_registration', 'false')) === 'true';
  return c.json({
    adminInitialized: Boolean(adminRow),
    allowPublicRegistration: allowPublic,
  });
});

authRoutes.post('/setup-admin', async (c) => {
  const existingAdmin = await c.env.DB.prepare(`SELECT id FROM users WHERE role = 'admin' LIMIT 1`).first();
  if (existingAdmin) {
    return c.json({ error: '管理员已初始化，该入口已关闭' }, 409);
  }

  const expectedCode = c.env.ADMIN_SETUP_CODE?.trim();
  if (!expectedCode) {
    return c.json({ error: '服务端尚未配置 ADMIN_SETUP_CODE 环境变量' }, 500);
  }

  const body = await c.req.json<{ setupCode?: string; username?: string; password?: string; deviceName?: string }>();
  const setupCode = (body.setupCode ?? '').trim();
  const username = (body.username ?? '').trim();
  const password = body.password ?? '';

  if (!setupCode || !constantTimeEqual(setupCode, expectedCode)) {
    return c.json({ error: '初始化口令错误' }, 403);
  }
  if (username.length < 2 || username.length > 32) {
    return c.json({ error: '用户名长度需在 2-32 个字符之间' }, 400);
  }
  if (password.length < 8) {
    return c.json({ error: '管理员密码至少需要 8 位' }, 400);
  }

  const now = Date.now();
  const userId = generateId();
  const { hash, salt } = await hashPassword(password);
  const { token, tokenHash } = await createBearerToken();
  const sessionId = generateId();

  await c.env.DB.batch([
    c.env.DB.prepare(
      `INSERT INTO users (id, username, password_hash, password_salt, role, is_active, created_at, updated_at)
       VALUES (?1, ?2, ?3, ?4, 'admin', 1, ?5, ?5)`
    ).bind(userId, username, hash, salt, now),
    c.env.DB.prepare(
      `INSERT INTO system_settings (key, value, updated_at) VALUES ('admin_initialized', 'true', ?1)
       ON CONFLICT(key) DO UPDATE SET value = 'true', updated_at = ?1`
    ).bind(now),
    c.env.DB.prepare(
      `INSERT INTO sessions (id, user_id, token_hash, device_name, created_at, expires_at, last_used_at)
       VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?5)`
    ).bind(sessionId, userId, tokenHash, body.deviceName ?? 'Web', now, now + SESSION_TTL_MS),
  ]);

  await ensureDefaultList(c.env.DB, userId, now);

  return c.json({
    token,
    user: { id: userId, username, role: 'admin', is_active: 1 },
  }, 201);
});

authRoutes.post('/register', async (c) => {
  const body = await c.req.json<{ username?: string; password?: string; inviteCode?: string; deviceName?: string }>();
  const username = (body.username ?? '').trim();
  const password = body.password ?? '';
  const inviteCode = normalizeCode(body.inviteCode ?? '');

  if (username.length < 2 || username.length > 32) {
    return c.json({ error: '用户名长度需在 2-32 个字符之间' }, 400);
  }
  if (password.length < 6) {
    return c.json({ error: '密码长度至少为 6 位' }, 400);
  }

  const allowPublic = (await getSetting(c.env.DB, 'allow_public_registration', 'false')) === 'true';
  const now = Date.now();

  if (!allowPublic) {
    if (!inviteCode) {
      return c.json({ error: '当前未开放公开注册，请填写注册邀请码' }, 403);
    }
    const invite = await c.env.DB.prepare(
      `SELECT code, max_uses, used_count, expires_at, revoked FROM invite_codes WHERE code = ?1`
    )
      .bind(inviteCode)
      .first<{ code: string; max_uses: number; used_count: number; expires_at: number | null; revoked: number }>();

    if (!invite || invite.revoked) {
      return c.json({ error: '邀请码无效或已作废' }, 403);
    }
    if (invite.expires_at && invite.expires_at < now) {
      return c.json({ error: '邀请码已过期' }, 403);
    }
    if (invite.used_count >= invite.max_uses) {
      return c.json({ error: '邀请码使用次数已达上限' }, 403);
    }
  }

  const dup = await c.env.DB.prepare(`SELECT id FROM users WHERE username = ?1`).bind(username).first();
  if (dup) {
    return c.json({ error: '该用户名已被注册' }, 409);
  }

  const userId = generateId();
  const { hash, salt } = await hashPassword(password);
  const { token, tokenHash } = await createBearerToken();
  const sessionId = generateId();

  const stmts = [
    c.env.DB.prepare(
      `INSERT INTO users (id, username, password_hash, password_salt, role, is_active, created_at, updated_at)
       VALUES (?1, ?2, ?3, ?4, 'user', 1, ?5, ?5)`
    ).bind(userId, username, hash, salt, now),
    c.env.DB.prepare(
      `INSERT INTO sessions (id, user_id, token_hash, device_name, created_at, expires_at, last_used_at)
       VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?5)`
    ).bind(sessionId, userId, tokenHash, body.deviceName ?? 'Web', now, now + SESSION_TTL_MS),
  ];

  if (!allowPublic && inviteCode) {
    stmts.push(
      c.env.DB.prepare(`UPDATE invite_codes SET used_count = used_count + 1 WHERE code = ?1`).bind(inviteCode)
    );
  }

  await c.env.DB.batch(stmts);
  await ensureDefaultList(c.env.DB, userId, now);

  return c.json({
    token,
    user: { id: userId, username, role: 'user', is_active: 1 },
  }, 201);
});

authRoutes.post('/login', async (c) => {
  const body = await c.req.json<{ username?: string; password?: string; deviceName?: string }>();
  const username = (body.username ?? '').trim();
  const password = body.password ?? '';

  if (!username || !password) {
    return c.json({ error: '请输入用户名和密码' }, 400);
  }

  const user = await c.env.DB.prepare(
    `SELECT id, username, password_hash, password_salt, role, is_active FROM users WHERE username = ?1`
  )
    .bind(username)
    .first<{
      id: string;
      username: string;
      password_hash: string;
      password_salt: string;
      role: 'admin' | 'user';
      is_active: number;
    }>();

  if (!user) {
    return c.json({ error: '用户名或密码错误' }, 401);
  }
  if (!user.is_active) {
    return c.json({ error: '该账号已被管理员禁用' }, 403);
  }

  const ok = await verifyPassword(password, user.password_hash, user.password_salt);
  if (!ok) {
    return c.json({ error: '用户名或密码错误' }, 401);
  }

  const now = Date.now();
  const { token, tokenHash } = await createBearerToken();
  const sessionId = generateId();

  await c.env.DB.prepare(
    `INSERT INTO sessions (id, user_id, token_hash, device_name, created_at, expires_at, last_used_at)
     VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?5)`
  )
    .bind(sessionId, user.id, tokenHash, body.deviceName ?? 'Web', now, now + SESSION_TTL_MS)
    .run();

  await ensureDefaultList(c.env.DB, user.id, now);

  return c.json({
    token,
    user: { id: user.id, username: user.username, role: user.role, is_active: user.is_active },
  });
});

authRoutes.post('/logout', requireAuth, async (c) => {
  const sessionId = c.get('sessionId');
  await c.env.DB.prepare(`DELETE FROM sessions WHERE id = ?1`).bind(sessionId).run();
  return c.json({ ok: true });
});

authRoutes.post('/change-password', requireAuth, async (c) => {
  const authUser = c.get('user');
  const currentSessionId = c.get('sessionId');
  const body = await c.req.json<{ oldPassword?: string; newPassword?: string }>();
  const oldPassword = body.oldPassword ?? '';
  const newPassword = body.newPassword ?? '';

  if (!oldPassword || newPassword.length < 6) {
    return c.json({ error: '请输入当前密码，且新密码至少 6 位' }, 400);
  }

  const row = await c.env.DB.prepare(`SELECT password_hash, password_salt FROM users WHERE id = ?1`)
    .bind(authUser.id)
    .first<{ password_hash: string; password_salt: string }>();
  if (!row || !(await verifyPassword(oldPassword, row.password_hash, row.password_salt))) {
    return c.json({ error: '当前密码错误' }, 403);
  }

  const { hash, salt } = await hashPassword(newPassword);
  const now = Date.now();
  await c.env.DB.batch([
    c.env.DB.prepare(`UPDATE users SET password_hash = ?1, password_salt = ?2, updated_at = ?3 WHERE id = ?4`).bind(
      hash,
      salt,
      now,
      authUser.id
    ),
    c.env.DB.prepare(`DELETE FROM sessions WHERE user_id = ?1 AND id != ?2`).bind(authUser.id, currentSessionId),
  ]);

  return c.json({ ok: true });
});

authRoutes.get('/me', requireAuth, async (c) => {
  return c.json({ user: c.get('user') });
});
