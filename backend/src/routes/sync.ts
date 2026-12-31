import { Hono } from 'hono';
import type { AppEnv } from '../types.ts';
import { requireAuth } from '../middleware/auth.ts';
import { computeReminderAt } from '../utils/recurrence.ts';

export const syncRoutes = new Hono<AppEnv>();
syncRoutes.use('*', requireAuth);

// Incremental cursor pull for Android Room DB & multi-device sync
syncRoutes.get('/pull', async (c) => {
  const user = c.get('user');
  const cursor = Number(c.req.query('cursor') ?? '0') || 0;
  const serverTime = Date.now();

  const { results: lists } = await c.env.DB.prepare(
    `SELECT l.* FROM lists l
     INNER JOIN list_members m ON m.list_id = l.id
     WHERE m.user_id = ?1 AND l.updated_at > ?2`
  )
    .bind(user.id, cursor)
    .all();

  const { results: tasks } = await c.env.DB.prepare(
    `SELECT t.*, COALESCE(umd.my_day_date, t.my_day_date) AS my_day_date
     FROM tasks t
     INNER JOIN list_members m ON m.list_id = t.list_id
     LEFT JOIN user_my_day umd ON umd.task_id = t.id AND umd.user_id = ?1
     WHERE m.user_id = ?1 AND t.updated_at > ?2`
  )
    .bind(user.id, cursor)
    .all();

  const { results: steps } = await c.env.DB.prepare(
    `SELECT s.* FROM task_steps s
     INNER JOIN tasks t ON t.id = s.task_id
     INNER JOIN list_members m ON m.list_id = t.list_id
     WHERE m.user_id = ?1 AND s.updated_at > ?2`
  )
    .bind(user.id, cursor)
    .all();

  return c.json({
    serverTime,
    cursor,
    lists,
    tasks,
    steps,
  });
});

// Batch LWW push for offline queue reconciliation
syncRoutes.post('/push', async (c) => {
  const user = c.get('user');
  const now = Date.now();
  const body = await c.req.json<{
    tasks?: Array<{
      id: string;
      list_id: string;
      title: string;
      note?: string;
      is_completed?: number;
      is_important?: number;
      my_day_date?: string | null;
      due_date?: string | null;
      due_time?: string | null;
      duration_minutes?: number;
      recurrence_rule?: string;
      updated_at?: number;
      deleted_at?: number | null;
    }>;
  }>();

  let applied = 0;
  for (const t of body.tasks ?? []) {
    const member = await c.env.DB.prepare(`SELECT 1 FROM list_members WHERE list_id = ?1 AND user_id = ?2`)
      .bind(t.list_id, user.id)
      .first();
    if (!member) continue;

    const existing = await c.env.DB.prepare(`SELECT updated_at FROM tasks WHERE id = ?1`)
      .bind(t.id)
      .first<{ updated_at: number }>();

    const incomingUpdated = t.updated_at ?? now;
    if (existing && existing.updated_at > incomingUpdated) continue; // Server newer -> LWW skip

    const reminderAt = computeReminderAt(t.due_date ?? null, t.due_time ?? null);
    await c.env.DB.prepare(
      `INSERT INTO tasks (id, list_id, creator_id, title, note, is_completed, is_important, my_day_date, due_date, due_time, duration_minutes, reminder_at, recurrence_rule, created_at, updated_at, deleted_at)
       VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?11, ?12, ?13, ?14, ?14, ?15)
       ON CONFLICT(id) DO UPDATE SET
         list_id = excluded.list_id,
         title = excluded.title,
         note = excluded.note,
         is_completed = excluded.is_completed,
         is_important = excluded.is_important,
         due_date = excluded.due_date,
         due_time = excluded.due_time,
         duration_minutes = excluded.duration_minutes,
         reminder_at = excluded.reminder_at,
         recurrence_rule = excluded.recurrence_rule,
         updated_at = excluded.updated_at,
         deleted_at = excluded.deleted_at`
    )
      .bind(
        t.id,
        t.list_id,
        user.id,
        t.title,
        t.note ?? '',
        t.is_completed ? 1 : 0,
        t.is_important ? 1 : 0,
        t.my_day_date ?? null,
        t.due_date ?? null,
        t.due_time ?? null,
        t.duration_minutes ?? 60,
        reminderAt,
        t.recurrence_rule ?? 'none',
        now,
        t.deleted_at ?? null
      )
      .run();

    applied++;
  }

  return c.json({ ok: true, applied, serverTime: now });
});
