import { Hono } from 'hono';
import type { AppEnv } from '../types.ts';
import { requireAuth } from '../middleware/auth.ts';
import { generateId } from '../utils/crypto.ts';
import { generateShareCode, normalizeCode } from '../utils/shareCode.ts';

export const listsRoutes = new Hono<AppEnv>();
listsRoutes.use('*', requireAuth);

async function isMember(db: D1Database, listId: string, userId: string): Promise<{ role: 'owner' | 'member' } | null> {
  return db
    .prepare(
      `SELECT m.role FROM list_members m
       INNER JOIN lists l ON l.id = m.list_id
       WHERE m.list_id = ?1 AND m.user_id = ?2 AND l.deleted_at IS NULL`
    )
    .bind(listId, userId)
    .first<{ role: 'owner' | 'member' }>();
}

listsRoutes.get('/', async (c) => {
  const user = c.get('user');
  const { results } = await c.env.DB.prepare(
    `SELECT l.*,
            m.role AS my_role,
            lg.group_id AS group_id,
            (SELECT COUNT(*) FROM list_members lm WHERE lm.list_id = l.id) AS member_count,
            (SELECT COUNT(*) FROM tasks t WHERE t.list_id = l.id AND t.is_completed = 0 AND t.deleted_at IS NULL) AS pending_count
     FROM lists l
     INNER JOIN list_members m ON m.list_id = l.id
     LEFT JOIN list_group_items lg ON lg.list_id = l.id AND lg.user_id = ?1
     WHERE m.user_id = ?1 AND l.deleted_at IS NULL
     ORDER BY l.is_default DESC, l.sort_order ASC, l.created_at ASC`
  )
    .bind(user.id)
    .all();

  return c.json({ lists: results });
});

listsRoutes.post('/', async (c) => {
  const user = c.get('user');
  const body = await c.req.json<{
    name?: string;
    icon?: string;
    theme_color?: string;
    theme_gradient?: string;
  }>();
  const name = (body.name ?? '').trim();
  if (!name) return c.json({ error: '清单名称不能为空' }, 400);

  const now = Date.now();
  const id = generateId();

  await c.env.DB.batch([
    c.env.DB.prepare(
      `INSERT INTO lists (id, owner_id, name, icon, theme_color, theme_gradient, is_default, sort_order, created_at, updated_at)
       VALUES (?1, ?2, ?3, ?4, ?5, ?6, 0, ?7, ?8, ?8)`
    ).bind(
      id,
      user.id,
      name,
      body.icon ?? '📋',
      body.theme_color ?? '#3b5bdb',
      body.theme_gradient ?? 'theme-aurora',
      now,
      now
    ),
    c.env.DB.prepare(`INSERT INTO list_members (list_id, user_id, role, joined_at) VALUES (?1, ?2, 'owner', ?3)`).bind(
      id,
      user.id,
      now
    ),
  ]);

  const list = await c.env.DB.prepare(`SELECT * FROM lists WHERE id = ?1`).bind(id).first();
  return c.json({ list: { ...list, my_role: 'owner', member_count: 1, pending_count: 0 } }, 201);
});

listsRoutes.patch('/:id', async (c) => {
  const user = c.get('user');
  const listId = c.req.param('id');
  const member = await isMember(c.env.DB, listId, user.id);
  if (!member) return c.json({ error: '清单不存在或无权限' }, 404);

  const body = await c.req.json<{
    name?: string;
    icon?: string;
    theme_color?: string;
    theme_gradient?: string;
    sort_order?: number;
  }>();
  const now = Date.now();

  await c.env.DB.prepare(
    `UPDATE lists
     SET name = COALESCE(?1, name),
         icon = COALESCE(?2, icon),
         theme_color = COALESCE(?3, theme_color),
         theme_gradient = COALESCE(?4, theme_gradient),
         sort_order = COALESCE(?5, sort_order),
         updated_at = ?6
     WHERE id = ?7 AND deleted_at IS NULL`
  )
    .bind(
      body.name !== undefined ? body.name.trim() : null,
      body.icon ?? null,
      body.theme_color ?? null,
      body.theme_gradient ?? null,
      body.sort_order ?? null,
      now,
      listId
    )
    .run();

  const updated = await c.env.DB.prepare(`SELECT * FROM lists WHERE id = ?1`).bind(listId).first();
  return c.json({ list: updated });
});

listsRoutes.delete('/:id', async (c) => {
  const user = c.get('user');
  const listId = c.req.param('id');
  const list = await c.env.DB.prepare(`SELECT id, owner_id, is_default FROM lists WHERE id = ?1 AND deleted_at IS NULL`)
    .bind(listId)
    .first<{ id: string; owner_id: string; is_default: number }>();

  if (!list) return c.json({ error: '清单不存在' }, 404);
  if (list.is_default) return c.json({ error: '默认「任务」清单不可删除' }, 400);
  if (list.owner_id !== user.id) return c.json({ error: '仅清单房主可删除该清单' }, 403);

  const now = Date.now();
  await c.env.DB.batch([
    c.env.DB.prepare(`UPDATE lists SET deleted_at = ?1, updated_at = ?1, share_enabled = 0, share_code = NULL WHERE id = ?2`).bind(
      now,
      listId
    ),
    c.env.DB.prepare(`UPDATE tasks SET deleted_at = ?1, updated_at = ?1 WHERE list_id = ?2 AND deleted_at IS NULL`).bind(
      now,
      listId
    ),
  ]);

  return c.json({ ok: true });
});

// Enable or reset 6-character share code
listsRoutes.post('/:id/share', async (c) => {
  const user = c.get('user');
  const listId = c.req.param('id');
  const list = await c.env.DB.prepare(`SELECT id, owner_id, is_default FROM lists WHERE id = ?1 AND deleted_at IS NULL`)
    .bind(listId)
    .first<{ id: string; owner_id: string; is_default: number }>();

  if (!list) return c.json({ error: '清单不存在' }, 404);
  if (list.is_default) return c.json({ error: '默认清单不支持共享，请新建自定义清单' }, 400);
  if (list.owner_id !== user.id) return c.json({ error: '仅清单房主可开启或重置共享码' }, 403);

  const code = generateShareCode();
  const now = Date.now();
  await c.env.DB.prepare(`UPDATE lists SET share_enabled = 1, share_code = ?1, updated_at = ?2 WHERE id = ?3`)
    .bind(code, now, listId)
    .run();

  return c.json({ shareEnabled: true, shareCode: code });
});

listsRoutes.delete('/:id/share', async (c) => {
  const user = c.get('user');
  const listId = c.req.param('id');
  const list = await c.env.DB.prepare(`SELECT id, owner_id FROM lists WHERE id = ?1 AND deleted_at IS NULL`)
    .bind(listId)
    .first<{ id: string; owner_id: string }>();

  if (!list) return c.json({ error: '清单不存在' }, 404);
  if (list.owner_id !== user.id) return c.json({ error: '仅清单房主可关闭共享' }, 403);

  const now = Date.now();
  await c.env.DB.batch([
    c.env.DB.prepare(`UPDATE lists SET share_enabled = 0, share_code = NULL, updated_at = ?1 WHERE id = ?2`).bind(
      now,
      listId
    ),
    c.env.DB.prepare(`DELETE FROM list_members WHERE list_id = ?1 AND user_id != ?2`).bind(listId, list.owner_id),
  ]);

  return c.json({ shareEnabled: false, shareCode: null });
});

listsRoutes.post('/join', async (c) => {
  const user = c.get('user');
  const body = await c.req.json<{ code?: string }>();
  const code = normalizeCode(body.code ?? '');
  if (code.length !== 6) return c.json({ error: '请输入有效的 6 位共享邀请码' }, 400);

  const list = await c.env.DB.prepare(
    `SELECT * FROM lists WHERE share_code = ?1 AND share_enabled = 1 AND deleted_at IS NULL`
  )
    .bind(code)
    .first<{ id: string; name: string; owner_id: string }>();

  if (!list) return c.json({ error: '共享邀请码无效或已关闭共享' }, 404);
  if (list.owner_id === user.id) {
    return c.json({ error: '你是该清单的房主，无需重复加入' }, 400);
  }

  const existing = await c.env.DB.prepare(`SELECT 1 FROM list_members WHERE list_id = ?1 AND user_id = ?2`)
    .bind(list.id, user.id)
    .first();
  if (existing) {
    return c.json({ error: '你已在该共享清单中，无需重复加入' }, 409);
  }

  const now = Date.now();
  await c.env.DB.prepare(`INSERT INTO list_members (list_id, user_id, role, joined_at) VALUES (?1, ?2, 'member', ?3)`)
    .bind(list.id, user.id, now)
    .run();

  return c.json({ ok: true, list });
});

listsRoutes.get('/:id/members', async (c) => {
  const user = c.get('user');
  const listId = c.req.param('id');
  const member = await isMember(c.env.DB, listId, user.id);
  if (!member) return c.json({ error: '无权查看成员列表' }, 403);

  const { results } = await c.env.DB.prepare(
    `SELECT u.id, u.username, m.role, m.joined_at
     FROM list_members m
     INNER JOIN users u ON u.id = m.user_id
     WHERE m.list_id = ?1
     ORDER BY m.role DESC, m.joined_at ASC`
  )
    .bind(listId)
    .all();

  return c.json({ members: results });
});

listsRoutes.delete('/:id/members/:userId', async (c) => {
  const user = c.get('user');
  const listId = c.req.param('id');
  const targetUserId = c.req.param('userId');

  const list = await c.env.DB.prepare(`SELECT id, owner_id FROM lists WHERE id = ?1 AND deleted_at IS NULL`)
    .bind(listId)
    .first<{ id: string; owner_id: string }>();
  if (!list) return c.json({ error: '清单不存在' }, 404);

  if (list.owner_id !== user.id && targetUserId !== user.id) {
    return c.json({ error: '仅房主可移除其他成员' }, 403);
  }
  if (targetUserId === list.owner_id) {
    return c.json({ error: '不能移除清单房主' }, 400);
  }

  await c.env.DB.prepare(`DELETE FROM list_members WHERE list_id = ?1 AND user_id = ?2`).bind(listId, targetUserId).run();
  return c.json({ ok: true });
});
