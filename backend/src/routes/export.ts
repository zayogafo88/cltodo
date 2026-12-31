import { Hono } from 'hono';
import type { AppEnv } from '../types.ts';
import { requireAuth } from '../middleware/auth.ts';

export const exportRoutes = new Hono<AppEnv>();
exportRoutes.use('*', requireAuth);

exportRoutes.get('/json', async (c) => {
  const user = c.get('user');
  const scope = c.req.query('scope');
  const isFullAdminExport = scope === 'all' && user.role === 'admin';

  if (isFullAdminExport) {
    const [users, lists, members, tasks, steps, invites, settings] = await Promise.all([
      c.env.DB.prepare(`SELECT id, username, role, is_active, created_at FROM users`).all(),
      c.env.DB.prepare(`SELECT * FROM lists`).all(),
      c.env.DB.prepare(`SELECT * FROM list_members`).all(),
      c.env.DB.prepare(`SELECT * FROM tasks`).all(),
      c.env.DB.prepare(`SELECT * FROM task_steps`).all(),
      c.env.DB.prepare(`SELECT * FROM invite_codes`).all(),
      c.env.DB.prepare(`SELECT * FROM system_settings`).all(),
    ]);

    const payload = {
      version: 1,
      scope: 'all',
      exportedAt: new Date().toISOString(),
      data: {
        users: users.results,
        lists: lists.results,
        list_members: members.results,
        tasks: tasks.results,
        task_steps: steps.results,
        invite_codes: invites.results,
        system_settings: settings.results,
      },
    };
    c.header('Content-Disposition', 'attachment; filename="cloudtodo-full-backup.json"');
    return c.json(payload);
  }

  const [lists, tasks, steps] = await Promise.all([
    c.env.DB.prepare(
      `SELECT l.* FROM lists l INNER JOIN list_members m ON m.list_id = l.id WHERE m.user_id = ?1 AND l.deleted_at IS NULL`
    )
      .bind(user.id)
      .all(),
    c.env.DB.prepare(
      `SELECT t.* FROM tasks t INNER JOIN list_members m ON m.list_id = t.list_id WHERE m.user_id = ?1 AND t.deleted_at IS NULL`
    )
      .bind(user.id)
      .all(),
    c.env.DB.prepare(
      `SELECT s.* FROM task_steps s INNER JOIN tasks t ON t.id = s.task_id INNER JOIN list_members m ON m.list_id = t.list_id WHERE m.user_id = ?1 AND s.deleted_at IS NULL`
    )
      .bind(user.id)
      .all(),
  ]);

  const payload = {
    version: 1,
    scope: 'user',
    username: user.username,
    exportedAt: new Date().toISOString(),
    data: {
      lists: lists.results,
      tasks: tasks.results,
      task_steps: steps.results,
    },
  };
  c.header('Content-Disposition', `attachment; filename="cloudtodo-backup-${user.username}.json"`);
  return c.json(payload);
});
