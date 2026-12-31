import { Hono } from 'hono';
import type { AppEnv } from '../types.ts';
import { requireAuth } from '../middleware/auth.ts';
import { generateId } from '../utils/crypto.ts';

export const groupsRoutes = new Hono<AppEnv>();
groupsRoutes.use('*', requireAuth);

groupsRoutes.get('/', async (c) => {
  const user = c.get('user');
  const { results } = await c.env.DB.prepare(
    `SELECT id, name, is_collapsed, sort_order, created_at, updated_at
     FROM list_groups
     WHERE user_id = ?1
     ORDER BY sort_order ASC, created_at ASC`
  )
    .bind(user.id)
    .all();

  return c.json({ groups: results });
});

groupsRoutes.post('/', async (c) => {
  const user = c.get('user');
  const body = await c.req.json<{ name?: string }>();
  const name = (body.name ?? '').trim();
  if (!name) return c.json({ error: '组名称不能为空' }, 400);

  const now = Date.now();
  const id = generateId();

  await c.env.DB.prepare(
    `INSERT INTO list_groups (id, user_id, name, is_collapsed, sort_order, created_at, updated_at)
     VALUES (?1, ?2, ?3, 0, ?4, ?4, ?4)`
  )
    .bind(id, user.id, name, now)
    .run();

  const group = await c.env.DB.prepare(
    `SELECT id, name, is_collapsed, sort_order, created_at, updated_at FROM list_groups WHERE id = ?1`
  )
    .bind(id)
    .first();

  return c.json({ group }, 201);
});

groupsRoutes.patch('/:id', async (c) => {
  const user = c.get('user');
  const groupId = c.req.param('id');
  const existing = await c.env.DB.prepare(`SELECT id FROM list_groups WHERE id = ?1 AND user_id = ?2`)
    .bind(groupId, user.id)
    .first();
  if (!existing) return c.json({ error: '分组不存在' }, 404);

  const body = await c.req.json<{
    name?: string;
    is_collapsed?: boolean | number;
    sort_order?: number;
  }>();
  const nextName = body.name !== undefined ? body.name.trim() : null;
  if (nextName !== null && !nextName) return c.json({ error: '组名称不能为空' }, 400);
  const nextCollapsed =
    body.is_collapsed !== undefined ? (body.is_collapsed ? 1 : 0) : null;
  const now = Date.now();

  await c.env.DB.prepare(
    `UPDATE list_groups
     SET name = COALESCE(?1, name),
         is_collapsed = COALESCE(?2, is_collapsed),
         sort_order = COALESCE(?3, sort_order),
         updated_at = ?4
     WHERE id = ?5 AND user_id = ?6`
  )
    .bind(nextName, nextCollapsed, body.sort_order ?? null, now, groupId, user.id)
    .run();

  const group = await c.env.DB.prepare(
    `SELECT id, name, is_collapsed, sort_order, created_at, updated_at FROM list_groups WHERE id = ?1`
  )
    .bind(groupId)
    .first();

  return c.json({ group });
});

// Add a list to this group (moves it out of any previous group automatically)
groupsRoutes.post('/:id/lists', async (c) => {
  const user = c.get('user');
  const groupId = c.req.param('id');
  const body = await c.req.json<{ list_id?: string }>();
  const listId = (body.list_id ?? '').trim();
  if (!listId) return c.json({ error: '缺少 list_id' }, 400);

  const group = await c.env.DB.prepare(`SELECT id FROM list_groups WHERE id = ?1 AND user_id = ?2`)
    .bind(groupId, user.id)
    .first();
  if (!group) return c.json({ error: '分组不存在' }, 404);

  const listMember = await c.env.DB.prepare(
    `SELECT l.is_default FROM list_members m
     INNER JOIN lists l ON l.id = m.list_id
     WHERE m.list_id = ?1 AND m.user_id = ?2 AND l.deleted_at IS NULL`
  )
    .bind(listId, user.id)
    .first<{ is_default: number }>();
  if (!listMember) return c.json({ error: '清单不存在或无权限' }, 404);
  if (listMember.is_default) return c.json({ error: '默认「任务」清单不可移入分组' }, 400);

  const now = Date.now();
  await c.env.DB.prepare(
    `INSERT INTO list_group_items (user_id, list_id, group_id, sort_order)
     VALUES (?1, ?2, ?3, ?4)
     ON CONFLICT(user_id, list_id) DO UPDATE SET group_id = excluded.group_id, sort_order = excluded.sort_order`
  )
    .bind(user.id, listId, groupId, now)
    .run();

  return c.json({ ok: true });
});

// Remove a list from this group (moves list back to top level; never deletes the list)
groupsRoutes.delete('/:id/lists/:listId', async (c) => {
  const user = c.get('user');
  const groupId = c.req.param('id');
  const listId = c.req.param('listId');

  await c.env.DB.prepare(
    `DELETE FROM list_group_items WHERE user_id = ?1 AND group_id = ?2 AND list_id = ?3`
  )
    .bind(user.id, groupId, listId)
    .run();

  return c.json({ ok: true });
});

// Ungroup & delete the group only (lists and tasks remain completely intact!)
groupsRoutes.delete('/:id', async (c) => {
  const user = c.get('user');
  const groupId = c.req.param('id');

  await c.env.DB.batch([
    c.env.DB.prepare(`DELETE FROM list_group_items WHERE user_id = ?1 AND group_id = ?2`).bind(
      user.id,
      groupId
    ),
    c.env.DB.prepare(`DELETE FROM list_groups WHERE id = ?1 AND user_id = ?2`).bind(
      groupId,
      user.id
    ),
  ]);

  return c.json({ ok: true });
});
