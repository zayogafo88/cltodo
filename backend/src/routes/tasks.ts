import { Hono } from 'hono';
import type { AppEnv, RecurrenceRule } from '../types.ts';
import { requireAuth } from '../middleware/auth.ts';
import { generateId } from '../utils/crypto.ts';
import { computeNextDueDate, computeReminderAt, todayDateString } from '../utils/recurrence.ts';
import { normalizeRecurrenceRule } from '../utils/sync.ts';

export const tasksRoutes = new Hono<AppEnv>();
tasksRoutes.use('*', requireAuth);

async function canAccessList(db: D1Database, listId: string, userId: string): Promise<boolean> {
  const row = await db
    .prepare(
      `SELECT 1 FROM list_members m
       INNER JOIN lists l ON l.id = m.list_id
       WHERE m.list_id = ?1 AND m.user_id = ?2 AND l.deleted_at IS NULL`
    )
    .bind(listId, userId)
    .first();
  return Boolean(row);
}

async function canAccessTask(db: D1Database, taskId: string, userId: string): Promise<{ list_id: string } | null> {
  return db
    .prepare(
      `SELECT t.list_id FROM tasks t
       INNER JOIN list_members m ON m.list_id = t.list_id
       INNER JOIN lists l ON l.id = t.list_id
       WHERE t.id = ?1 AND m.user_id = ?2 AND t.deleted_at IS NULL AND l.deleted_at IS NULL`
    )
    .bind(taskId, userId)
    .first<{ list_id: string }>();
}

tasksRoutes.get('/smart-counts', async (c) => {
  const user = c.get('user');
  const today = c.req.query('today') || todayDateString();
  const row = await c.env.DB.prepare(
    `SELECT
       SUM(CASE WHEN (COALESCE(umd.my_day_date, t.my_day_date) = ?2 OR (?3 = 1 AND t.due_date = ?2)) THEN 1 ELSE 0 END) AS myday,
       SUM(CASE WHEN t.is_important = 1 THEN 1 ELSE 0 END) AS important,
       SUM(CASE WHEN (t.due_date IS NOT NULL OR t.recurrence_rule != 'none') THEN 1 ELSE 0 END) AS planned
     FROM tasks t
     INNER JOIN list_members m ON m.list_id = t.list_id
     INNER JOIN lists l ON l.id = t.list_id
     LEFT JOIN user_my_day umd ON umd.task_id = t.id AND umd.user_id = ?1
     WHERE m.user_id = ?1 AND t.deleted_at IS NULL AND l.deleted_at IS NULL AND t.is_completed = 0`
  )
    .bind(user.id, today, c.req.query('dueToday') === '1' ? 1 : 0)
    .first<{ myday: number | null; important: number | null; planned: number | null }>();

  return c.json({
    myday: row?.myday ?? 0,
    important: row?.important ?? 0,
    planned: row?.planned ?? 0,
  });
});

tasksRoutes.get('/', async (c) => {
  const user = c.get('user');
  const listId = c.req.query('listId');
  const smart = c.req.query('smart');
  const date = c.req.query('date');
  const month = c.req.query('month'); // YYYY-MM
  const q = (c.req.query('q') ?? '').trim();
  const today = c.req.query('today') || todayDateString();

  const conditions: string[] = ['m.user_id = ?1', 't.deleted_at IS NULL', 'l.deleted_at IS NULL'];
  const params: unknown[] = [user.id];

  if (q) {
    const like = `%${q}%`;
    params.push(like, like);
    conditions.push(`(t.title LIKE ?${params.length - 1} OR t.note LIKE ?${params.length})`);
  } else if (listId) {
    params.push(listId);
    conditions.push(`t.list_id = ?${params.length}`);
  } else if (smart === 'myday') {
    params.push(today);
    conditions.push(
      c.req.query('dueToday') === '1'
        ? `(COALESCE(umd.my_day_date, t.my_day_date) = ?${params.length} OR t.due_date = ?${params.length})`
        : `COALESCE(umd.my_day_date, t.my_day_date) = ?${params.length}`
    );
  } else if (smart === 'important') {
    conditions.push(`t.is_important = 1`);
  } else if (smart === 'planned') {
    conditions.push(`(t.due_date IS NOT NULL OR t.recurrence_rule != 'none')`);
  }

  if (date) {
    params.push(date);
    conditions.push(`t.due_date = ?${params.length}`);
  } else if (month && /^\d{4}-\d{2}$/.test(month)) {
    params.push(`${month}-%`);
    conditions.push(`t.due_date LIKE ?${params.length}`);
  }

  const sql = `
    SELECT t.*,
           COALESCE(umd.my_day_date, t.my_day_date) AS effective_my_day_date,
           u.username AS creator_username,
           l.name AS list_name,
           l.theme_gradient AS list_theme_gradient
    FROM tasks t
    INNER JOIN list_members m ON m.list_id = t.list_id
    INNER JOIN lists l ON l.id = t.list_id
    INNER JOIN users u ON u.id = t.creator_id
    LEFT JOIN user_my_day umd ON umd.task_id = t.id AND umd.user_id = ?1
    WHERE ${conditions.join(' AND ')}
    ORDER BY t.is_completed ASC, t.is_important DESC, t.due_date ASC NULLS LAST, t.due_time ASC NULLS LAST, t.created_at DESC
  `;

  const { results: taskRows } = await c.env.DB.prepare(sql).bind(...params).all<Record<string, unknown>>();
  const taskIds = taskRows.map((t) => String(t.id));

  const stepsMap: Record<string, unknown[]> = {};
  if (taskIds.length > 0) {
    const placeholders = taskIds.map((_, i) => `?${i + 1}`).join(',');
    const { results: stepRows } = await c.env.DB.prepare(
      `SELECT * FROM task_steps WHERE task_id IN (${placeholders}) AND deleted_at IS NULL ORDER BY sort_order ASC, created_at ASC`
    )
      .bind(...taskIds)
      .all<Record<string, unknown>>();

    for (const step of stepRows) {
      const tid = String(step.task_id);
      if (!stepsMap[tid]) stepsMap[tid] = [];
      stepsMap[tid].push(step);
    }
  }

  const tasks = taskRows.map((row) => ({
    ...row,
    my_day_date: row.effective_my_day_date ?? null,
    steps: stepsMap[String(row.id)] ?? [],
  }));

  return c.json({ tasks });
});

// Calendar badge counts for a given YYYY-MM
tasksRoutes.get('/calendar-badges', async (c) => {
  const user = c.get('user');
  const month = c.req.query('month');
  if (!month || !/^\d{4}-\d{2}$/.test(month)) {
    return c.json({ error: 'month 参数格式需为 YYYY-MM' }, 400);
  }
  const { results } = await c.env.DB.prepare(
    `SELECT t.due_date AS date, COUNT(*) AS count
     FROM tasks t
     INNER JOIN list_members m ON m.list_id = t.list_id
     INNER JOIN lists l ON l.id = t.list_id
     WHERE m.user_id = ?1 AND t.deleted_at IS NULL AND l.deleted_at IS NULL
       AND t.is_completed = 0 AND t.due_date LIKE ?2
     GROUP BY t.due_date`
  )
    .bind(user.id, `${month}-%`)
    .all<{ date: string; count: number }>();

  const counts: Record<string, number> = {};
  for (const r of results) counts[r.date] = r.count;
  return c.json({ counts });
});

tasksRoutes.post('/', async (c) => {
  const user = c.get('user');
  const body = await c.req.json<{
    id?: string;
    list_id?: string;
    title?: string;
    note?: string;
    is_important?: boolean | number;
    my_day_date?: string | null;
    due_date?: string | null;
    due_time?: string | null;
    duration_minutes?: number;
    recurrence_rule?: RecurrenceRule;
  }>();

  const title = (body.title ?? '').trim();
  if (!title) return c.json({ error: '任务标题不能为空' }, 400);

  let targetListId = body.list_id;
  if (!targetListId) {
    const defaultList = await c.env.DB.prepare(
      `SELECT id FROM lists WHERE owner_id = ?1 AND is_default = 1 AND deleted_at IS NULL LIMIT 1`
    )
      .bind(user.id)
      .first<{ id: string }>();
    if (!defaultList) return c.json({ error: '未找到默认清单' }, 404);
    targetListId = defaultList.id;
  }

  if (!(await canAccessList(c.env.DB, targetListId, user.id))) {
    return c.json({ error: '目标清单不存在或无权限' }, 403);
  }

  const now = Date.now();
  const id = body.id || generateId();
  const dueDate = body.due_date || null;
  const dueTime = body.due_time || null;
  const reminderAt = computeReminderAt(dueDate, dueTime);
  const recurrence: RecurrenceRule = normalizeRecurrenceRule(body.recurrence_rule);
  const myDayDate = body.my_day_date || null;
  const durationMinutes = Number.isFinite(body.duration_minutes) ? Math.max(15, Math.min(480, Number(body.duration_minutes))) : 60;

  await c.env.DB.batch([
    c.env.DB.prepare(
      `INSERT INTO tasks (id, list_id, creator_id, title, note, is_completed, is_important, my_day_date, due_date, due_time, duration_minutes, reminder_at, recurrence_rule, sort_order, created_at, updated_at)
       VALUES (?1, ?2, ?3, ?4, ?5, 0, ?6, ?7, ?8, ?9, ?10, ?11, ?12, ?13, ?13, ?13)`
    ).bind(
      id,
      targetListId,
      user.id,
      title,
      body.note ?? '',
      body.is_important ? 1 : 0,
      myDayDate,
      dueDate,
      dueTime,
      durationMinutes,
      reminderAt,
      recurrence,
      now
    ),
    c.env.DB.prepare(
      `INSERT INTO user_my_day (user_id, task_id, my_day_date, updated_at) VALUES (?1, ?2, ?3, ?4)
       ON CONFLICT(user_id, task_id) DO UPDATE SET my_day_date = ?3, updated_at = ?4`
    ).bind(user.id, id, myDayDate, now),
  ]);

  const created = await c.env.DB.prepare(
    `SELECT t.*, u.username AS creator_username, l.name AS list_name
     FROM tasks t
     INNER JOIN users u ON u.id = t.creator_id
     INNER JOIN lists l ON l.id = t.list_id
     WHERE t.id = ?1`
  )
    .bind(id)
    .first();

  return c.json({ task: { ...created, my_day_date: myDayDate, steps: [] } }, 201);
});

tasksRoutes.patch('/:id', async (c) => {
  const user = c.get('user');
  const taskId = c.req.param('id');
  const access = await canAccessTask(c.env.DB, taskId, user.id);
  if (!access) return c.json({ error: '任务不存在或无权限' }, 404);

  const body = await c.req.json<{
    list_id?: string;
    title?: string;
    note?: string;
    is_important?: boolean | number;
    my_day_date?: string | null;
    due_date?: string | null;
    due_time?: string | null;
    duration_minutes?: number;
    recurrence_rule?: RecurrenceRule;
  }>();

  if (body.list_id && body.list_id !== access.list_id) {
    if (!(await canAccessList(c.env.DB, body.list_id, user.id))) {
      return c.json({ error: '无权移动到目标清单' }, 403);
    }
  }

  const current = await c.env.DB.prepare(`SELECT * FROM tasks WHERE id = ?1`).bind(taskId).first<Record<string, unknown>>();
  if (!current) return c.json({ error: '任务不存在' }, 404);

  const nextDueDate = body.due_date !== undefined ? (body.due_date || null) : (current.due_date as string | null);
  const nextDueTime = body.due_time !== undefined ? (body.due_time || null) : (current.due_time as string | null);
  const nextReminderAt = computeReminderAt(nextDueDate, nextDueTime);
  const now = Date.now();

  const stmts = [
    c.env.DB.prepare(
      `UPDATE tasks
       SET list_id = ?1,
           title = ?2,
           note = ?3,
           is_important = ?4,
           due_date = ?5,
           due_time = ?6,
           duration_minutes = ?7,
           reminder_at = ?8,
           recurrence_rule = ?9,
           updated_at = ?10
       WHERE id = ?11`
    ).bind(
      body.list_id ?? current.list_id,
      body.title !== undefined ? body.title.trim() : current.title,
      body.note !== undefined ? body.note : current.note,
      body.is_important !== undefined ? (body.is_important ? 1 : 0) : current.is_important,
      nextDueDate,
      nextDueTime,
      body.duration_minutes !== undefined ? Math.max(15, Math.min(480, Number(body.duration_minutes))) : current.duration_minutes,
      nextReminderAt,
      body.recurrence_rule !== undefined ? normalizeRecurrenceRule(body.recurrence_rule) : current.recurrence_rule,
      now,
      taskId
    ),
  ];

  if (body.my_day_date !== undefined) {
    const val = body.my_day_date || null;
    stmts.push(
      c.env.DB.prepare(
        `INSERT INTO user_my_day (user_id, task_id, my_day_date, updated_at) VALUES (?1, ?2, ?3, ?4)
         ON CONFLICT(user_id, task_id) DO UPDATE SET my_day_date = ?3, updated_at = ?4`
      ).bind(user.id, taskId, val, now)
    );
  }

  await c.env.DB.batch(stmts);

  const updated = await c.env.DB.prepare(
    `SELECT t.*, COALESCE(umd.my_day_date, t.my_day_date) AS effective_my_day_date, u.username AS creator_username, l.name AS list_name
     FROM tasks t
     INNER JOIN users u ON u.id = t.creator_id
     INNER JOIN lists l ON l.id = t.list_id
     LEFT JOIN user_my_day umd ON umd.task_id = t.id AND umd.user_id = ?2
     WHERE t.id = ?1`
  )
    .bind(taskId, user.id)
    .first<Record<string, unknown>>();

  const { results: steps } = await c.env.DB.prepare(
    `SELECT * FROM task_steps WHERE task_id = ?1 AND deleted_at IS NULL ORDER BY sort_order ASC, created_at ASC`
  )
    .bind(taskId)
    .all();

  return c.json({
    task: { ...updated, my_day_date: updated?.effective_my_day_date ?? null, steps },
  });
});

// Toggle complete; auto-spawn next occurrence ONLY when completing the latest occurrence of a recurring task
tasksRoutes.post('/:id/complete', async (c) => {
  const user = c.get('user');
  const taskId = c.req.param('id');
  const access = await canAccessTask(c.env.DB, taskId, user.id);
  if (!access) return c.json({ error: '任务不存在或无权限' }, 404);

  const body = await c.req.json<{ completed?: boolean }>().catch(() => ({ completed: undefined }));
  const current = await c.env.DB.prepare(`SELECT * FROM tasks WHERE id = ?1`).bind(taskId).first<Record<string, unknown>>();
  if (!current) return c.json({ error: '任务不存在' }, 404);

  const targetCompleted = body.completed !== undefined ? Boolean(body.completed) : !Boolean(current.is_completed);
  const now = Date.now();

  await c.env.DB.prepare(
    `UPDATE tasks SET is_completed = ?1, completed_at = ?2, updated_at = ?3 WHERE id = ?4`
  )
    .bind(targetCompleted ? 1 : 0, targetCompleted ? now : null, now, taskId)
    .run();

  let nextTask: Record<string, unknown> | null = null;
  const rule = normalizeRecurrenceRule(current.recurrence_rule);

  if (targetCompleted && !current.is_completed && rule !== 'none') {
    const currentDueDate = (current.due_date as string | null) ?? null;
    const nextDueDate = computeNextDueDate(currentDueDate, rule);

    // Only spawn if this task is the latest occurrence in the series (no later/existing sibling)
    let hasLaterSibling = false;
    if (nextDueDate) {
      const sibling = await c.env.DB.prepare(
        `SELECT id FROM tasks
         WHERE list_id = ?1 AND title = ?2 AND recurrence_rule = ?3 AND id != ?4 AND deleted_at IS NULL
           AND (
             due_date = ?5
             OR (?6 IS NOT NULL AND due_date IS NOT NULL AND due_date > ?6)
             OR (?6 IS NULL AND is_completed = 0 AND due_date IS NOT NULL)
           )
         LIMIT 1`
      )
        .bind(current.list_id, current.title, rule, taskId, nextDueDate, currentDueDate)
        .first<{ id: string }>();
      hasLaterSibling = Boolean(sibling);
    }

    if (nextDueDate && !hasLaterSibling) {
      const dueTime = (current.due_time as string | null) ?? null;
      const nextReminderAt = computeReminderAt(nextDueDate, dueTime);
      const nextId = generateId();

      const { results: origSteps } = await c.env.DB.prepare(
        `SELECT title, sort_order FROM task_steps WHERE task_id = ?1 AND deleted_at IS NULL ORDER BY sort_order ASC`
      )
        .bind(taskId)
        .all<{ title: string; sort_order: number }>();

      const stmts = [
        c.env.DB.prepare(
          `INSERT INTO tasks (id, list_id, creator_id, title, note, is_completed, is_important, my_day_date, due_date, due_time, duration_minutes, reminder_at, recurrence_rule, sort_order, created_at, updated_at)
           VALUES (?1, ?2, ?3, ?4, ?5, 0, ?6, NULL, ?7, ?8, ?9, ?10, ?11, ?12, ?13, ?13)`
        ).bind(
          nextId,
          current.list_id,
          current.creator_id,
          current.title,
          current.note,
          current.is_important,
          nextDueDate,
          dueTime,
          current.duration_minutes ?? 60,
          nextReminderAt,
          rule,
          current.sort_order ?? 0,
          now
        ),
      ];

      for (const st of origSteps) {
        stmts.push(
          c.env.DB.prepare(
            `INSERT INTO task_steps (id, task_id, title, is_completed, sort_order, created_at, updated_at)
             VALUES (?1, ?2, ?3, 0, ?4, ?5, ?5)`
          ).bind(generateId(), nextId, st.title, st.sort_order, now)
        );
      }

      await c.env.DB.batch(stmts);
      nextTask = await c.env.DB.prepare(`SELECT * FROM tasks WHERE id = ?1`).bind(nextId).first();
    }
  }

  return c.json({ ok: true, is_completed: targetCompleted ? 1 : 0, nextTask });
});

tasksRoutes.delete('/:id', async (c) => {
  const user = c.get('user');
  const taskId = c.req.param('id');
  const access = await canAccessTask(c.env.DB, taskId, user.id);
  if (!access) return c.json({ error: '任务不存在或无权限' }, 404);

  const now = Date.now();
  await c.env.DB.batch([
    c.env.DB.prepare(`UPDATE tasks SET deleted_at = ?1, updated_at = ?1 WHERE id = ?2`).bind(now, taskId),
    c.env.DB.prepare(`UPDATE task_steps SET deleted_at = ?1, updated_at = ?1 WHERE task_id = ?2 AND deleted_at IS NULL`).bind(
      now,
      taskId
    ),
  ]);
  return c.json({ ok: true });
});

// Subtask steps
tasksRoutes.post('/:id/steps', async (c) => {
  const user = c.get('user');
  const taskId = c.req.param('id');
  if (!(await canAccessTask(c.env.DB, taskId, user.id))) {
    return c.json({ error: '任务不存在或无权限' }, 404);
  }
  const body = await c.req.json<{ title?: string }>();
  const title = (body.title ?? '').trim();
  if (!title) return c.json({ error: '子任务标题不能为空' }, 400);

  const id = generateId();
  const now = Date.now();
  await c.env.DB.prepare(
    `INSERT INTO task_steps (id, task_id, title, is_completed, sort_order, created_at, updated_at)
     VALUES (?1, ?2, ?3, 0, ?4, ?4, ?4)`
  )
    .bind(id, taskId, title, now)
    .run();

  const step = await c.env.DB.prepare(`SELECT * FROM task_steps WHERE id = ?1`).bind(id).first();
  return c.json({ step }, 201);
});

tasksRoutes.patch('/steps/:stepId', async (c) => {
  const user = c.get('user');
  const stepId = c.req.param('stepId');
  const row = await c.env.DB.prepare(
    `SELECT s.id, s.task_id FROM task_steps s
     INNER JOIN tasks t ON t.id = s.task_id
     INNER JOIN list_members m ON m.list_id = t.list_id
     WHERE s.id = ?1 AND m.user_id = ?2 AND s.deleted_at IS NULL`
  )
    .bind(stepId, user.id)
    .first();
  if (!row) return c.json({ error: '子任务不存在或无权限' }, 404);

  const body = await c.req.json<{ title?: string; is_completed?: boolean | number }>();
  const now = Date.now();
  await c.env.DB.prepare(
    `UPDATE task_steps
     SET title = COALESCE(?1, title),
         is_completed = COALESCE(?2, is_completed),
         updated_at = ?3
     WHERE id = ?4`
  )
    .bind(
      body.title !== undefined ? body.title.trim() : null,
      body.is_completed !== undefined ? (body.is_completed ? 1 : 0) : null,
      now,
      stepId
    )
    .run();

  const step = await c.env.DB.prepare(`SELECT * FROM task_steps WHERE id = ?1`).bind(stepId).first();
  return c.json({ step });
});

tasksRoutes.delete('/steps/:stepId', async (c) => {
  const user = c.get('user');
  const stepId = c.req.param('stepId');
  const row = await c.env.DB.prepare(
    `SELECT s.id FROM task_steps s
     INNER JOIN tasks t ON t.id = s.task_id
     INNER JOIN list_members m ON m.list_id = t.list_id
     WHERE s.id = ?1 AND m.user_id = ?2`
  )
    .bind(stepId, user.id)
    .first();
  if (!row) return c.json({ error: '子任务不存在或无权限' }, 404);

  const now = Date.now();
  await c.env.DB.prepare(`UPDATE task_steps SET deleted_at = ?1, updated_at = ?1 WHERE id = ?2`).bind(now, stepId).run();
  return c.json({ ok: true });
});
