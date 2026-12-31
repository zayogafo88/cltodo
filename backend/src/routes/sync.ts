import { Hono } from 'hono';
import type { AppEnv, RecurrenceRule } from '../types.ts';
import { requireAuth } from '../middleware/auth.ts';
import { computeReminderAt } from '../utils/recurrence.ts';
import { clampDurationMinutes, normalizeRecurrenceRule, shouldApplyLww } from '../utils/sync.ts';

export { shouldApplyLww };

export const syncRoutes = new Hono<AppEnv>();
syncRoutes.use('*', requireAuth);

type SyncGroupInput = {
  id: string;
  name?: string;
  is_collapsed?: number | boolean;
  sort_order?: number;
  updated_at?: number;
  base_updated_at?: number;
};

type SyncListInput = {
  id: string;
  name?: string;
  icon?: string;
  theme_color?: string;
  theme_gradient?: string;
  sort_order?: number;
  updated_at?: number;
  base_updated_at?: number;
  deleted_at?: number | null;
};

type SyncGroupAssignmentInput = {
  list_id: string;
  group_id: string | null;
};

type SyncTaskInput = {
  id: string;
  list_id?: string;
  title?: string;
  note?: string;
  is_completed?: number | boolean;
  completed_at?: number | null;
  is_important?: number | boolean;
  my_day_date?: string | null;
  due_date?: string | null;
  due_time?: string | null;
  duration_minutes?: number;
  recurrence_rule?: RecurrenceRule;
  sort_order?: number;
  created_at?: number;
  updated_at?: number;
  base_updated_at?: number;
  deleted_at?: number | null;
};

type SyncStepInput = {
  id: string;
  task_id?: string;
  title?: string;
  is_completed?: number | boolean;
  sort_order?: number;
  updated_at?: number;
  base_updated_at?: number;
  deleted_at?: number | null;
};

// Unified single-request push + incremental pull for offline-first Web & Android clients
syncRoutes.post('/', async (c) => {
  const user = c.get('user');
  const body = await c.req
    .json<{
      cursor?: number;
      tz_offset_minutes?: number;
      push?: {
        groups?: SyncGroupInput[];
        deleted_group_ids?: string[];
        lists?: SyncListInput[];
        group_assignments?: SyncGroupAssignmentInput[];
        tasks?: SyncTaskInput[];
        steps?: SyncStepInput[];
      };
    }>()
    .catch(() => ({} as { cursor?: number; tz_offset_minutes?: number; push?: undefined }));

  const cursor = Number.isFinite(Number(body.cursor)) && Number(body.cursor) > 0 ? Number(body.cursor) : 0;
  const tzOffset = Number.isFinite(Number(body.tz_offset_minutes)) ? Number(body.tz_offset_minutes) : undefined;
  const writeTs = Math.max(Date.now(), cursor + 1);
  const push = body.push ?? {};
  const db = c.env.DB;

  const LOCAL_DEFAULT_LIST_ID = 'local-default';
  let resolvedDefaultListId: string | null | undefined = undefined;
  async function getUserDefaultListId(): Promise<string | null> {
    if (resolvedDefaultListId !== undefined) return resolvedDefaultListId;
    const row = await db
      .prepare(`SELECT id FROM lists WHERE owner_id = ?1 AND is_default = 1 AND deleted_at IS NULL LIMIT 1`)
      .bind(user.id)
      .first<{ id: string }>();
    resolvedDefaultListId = row?.id ?? null;
    return resolvedDefaultListId;
  }

  let applied = 0;

  // 1. Groups (create / update)
  for (const g of push.groups ?? []) {
    if (!g?.id) continue;
    const existing = await db
      .prepare(`SELECT id, name, is_collapsed, sort_order, updated_at FROM list_groups WHERE id = ?1 AND user_id = ?2`)
      .bind(g.id, user.id)
      .first<{ id: string; name: string; is_collapsed: number; sort_order: number; updated_at: number }>();

    if (!existing) {
      const name = (g.name ?? '').trim();
      if (!name) continue;
      await db
        .prepare(
          `INSERT OR IGNORE INTO list_groups (id, user_id, name, is_collapsed, sort_order, created_at, updated_at)
           VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?6)`
        )
        .bind(g.id, user.id, name, g.is_collapsed ? 1 : 0, g.sort_order ?? writeTs, writeTs)
        .run();
      applied++;
      continue;
    }

    if (!shouldApplyLww(existing.updated_at, g.updated_at, g.base_updated_at, writeTs)) continue;
    const nextName = g.name !== undefined ? g.name.trim() || existing.name : existing.name;
    const nextCollapsed = g.is_collapsed !== undefined ? (g.is_collapsed ? 1 : 0) : existing.is_collapsed;
    const nextSort = g.sort_order !== undefined && Number.isFinite(g.sort_order) ? g.sort_order : existing.sort_order;
    await db
      .prepare(`UPDATE list_groups SET name = ?1, is_collapsed = ?2, sort_order = ?3, updated_at = ?4 WHERE id = ?5 AND user_id = ?6`)
      .bind(nextName, nextCollapsed, nextSort, writeTs, g.id, user.id)
      .run();
    applied++;
  }

  // 2. Lists (create / update / soft-delete)
  for (const l of push.lists ?? []) {
    if (!l?.id || l.id === LOCAL_DEFAULT_LIST_ID) continue;
    const existing = await db
      .prepare(
        `SELECT id, owner_id, name, icon, theme_color, theme_gradient, is_default, sort_order, updated_at, deleted_at
         FROM lists WHERE id = ?1`
      )
      .bind(l.id)
      .first<{
        id: string;
        owner_id: string;
        name: string;
        icon: string;
        theme_color: string;
        theme_gradient: string;
        is_default: number;
        sort_order: number;
        updated_at: number;
        deleted_at: number | null;
      }>();

    if (!existing) {
      if (l.deleted_at) continue;
      const name = (l.name ?? '').trim() || '未命名列表';
      const sortOrder = l.sort_order !== undefined && Number.isFinite(l.sort_order) ? l.sort_order : writeTs;
      await db.batch([
        db
          .prepare(
            `INSERT INTO lists (id, owner_id, name, icon, theme_color, theme_gradient, is_default, sort_order, created_at, updated_at)
             VALUES (?1, ?2, ?3, ?4, ?5, ?6, 0, ?7, ?8, ?8)`
          )
          .bind(
            l.id,
            user.id,
            name,
            l.icon ?? '📋',
            l.theme_color ?? '#3b5bdb',
            l.theme_gradient ?? 'theme-aurora',
            sortOrder,
            writeTs
          ),
        db
          .prepare(`INSERT OR IGNORE INTO list_members (list_id, user_id, role, joined_at) VALUES (?1, ?2, 'owner', ?3)`)
          .bind(l.id, user.id, writeTs),
      ]);
      applied++;
      continue;
    }

    const member = await db
      .prepare(`SELECT role FROM list_members WHERE list_id = ?1 AND user_id = ?2`)
      .bind(l.id, user.id)
      .first<{ role: string }>();
    if (!member) continue;
    if (!shouldApplyLww(existing.updated_at, l.updated_at, l.base_updated_at, writeTs)) continue;

    if (l.deleted_at) {
      if (existing.owner_id !== user.id || existing.is_default) continue;
      await db.batch([
        db
          .prepare(`UPDATE lists SET deleted_at = ?1, updated_at = ?1, share_enabled = 0, share_code = NULL WHERE id = ?2`)
          .bind(writeTs, l.id),
        db
          .prepare(`UPDATE tasks SET deleted_at = ?1, updated_at = ?1 WHERE list_id = ?2 AND deleted_at IS NULL`)
          .bind(writeTs, l.id),
        db.prepare(`DELETE FROM list_group_items WHERE list_id = ?1`).bind(l.id),
      ]);
      applied++;
      continue;
    }

    const nextName = l.name !== undefined ? l.name.trim() || existing.name : existing.name;
    const nextIcon = l.icon ?? existing.icon;
    const nextColor = l.theme_color ?? existing.theme_color;
    const nextGradient = l.theme_gradient ?? existing.theme_gradient;
    const nextSort = l.sort_order !== undefined && Number.isFinite(l.sort_order) ? l.sort_order : existing.sort_order;
    await db
      .prepare(
        `UPDATE lists SET name = ?1, icon = ?2, theme_color = ?3, theme_gradient = ?4, sort_order = ?5, updated_at = ?6
         WHERE id = ?7 AND deleted_at IS NULL`
      )
      .bind(nextName, nextIcon, nextColor, nextGradient, nextSort, writeTs, l.id)
      .run();
    applied++;
  }

  // 3. Group assignments
  for (const ga of push.group_assignments ?? []) {
    if (!ga?.list_id || ga.list_id === LOCAL_DEFAULT_LIST_ID) continue;
    const member = await db
      .prepare(
        `SELECT l.is_default FROM list_members m
         INNER JOIN lists l ON l.id = m.list_id
         WHERE m.list_id = ?1 AND m.user_id = ?2 AND l.deleted_at IS NULL`
      )
      .bind(ga.list_id, user.id)
      .first<{ is_default: number }>();
    if (!member || member.is_default) continue;

    if (!ga.group_id) {
      await db.prepare(`DELETE FROM list_group_items WHERE user_id = ?1 AND list_id = ?2`).bind(user.id, ga.list_id).run();
      applied++;
    } else {
      const grp = await db
        .prepare(`SELECT id FROM list_groups WHERE id = ?1 AND user_id = ?2`)
        .bind(ga.group_id, user.id)
        .first();
      if (!grp) continue;
      await db
        .prepare(
          `INSERT INTO list_group_items (user_id, list_id, group_id, sort_order)
           VALUES (?1, ?2, ?3, ?4)
           ON CONFLICT(user_id, list_id) DO UPDATE SET group_id = excluded.group_id, sort_order = excluded.sort_order`
        )
        .bind(user.id, ga.list_id, ga.group_id, writeTs)
        .run();
      applied++;
    }
  }

  // 4. Deleted groups (lists and tasks remain intact)
  for (const gid of push.deleted_group_ids ?? []) {
    if (!gid) continue;
    await db.batch([
      db.prepare(`DELETE FROM list_group_items WHERE user_id = ?1 AND group_id = ?2`).bind(user.id, gid),
      db.prepare(`DELETE FROM list_groups WHERE id = ?1 AND user_id = ?2`).bind(gid, user.id),
    ]);
    applied++;
  }

  // 5. Tasks (create / update / soft-delete)
  for (const t of push.tasks ?? []) {
    if (!t?.id) continue;
    const resolvedListId =
      t.list_id === LOCAL_DEFAULT_LIST_ID ? (await getUserDefaultListId()) ?? undefined : t.list_id;
    const existing = await db.prepare(`SELECT * FROM tasks WHERE id = ?1`).bind(t.id).first<Record<string, unknown>>();

    if (!existing) {
      if (t.deleted_at || !resolvedListId) continue;
      const member = await db
        .prepare(
          `SELECT 1 FROM list_members m INNER JOIN lists l ON l.id = m.list_id
           WHERE m.list_id = ?1 AND m.user_id = ?2 AND l.deleted_at IS NULL`
        )
        .bind(resolvedListId, user.id)
        .first();
      if (!member) continue;
      const title = (t.title ?? '').trim();
      if (!title) continue;

      const dueDate = t.due_date || null;
      const dueTime = t.due_time || null;
      const reminderAt = computeReminderAt(dueDate, dueTime, tzOffset);
      const isCompleted = t.is_completed ? 1 : 0;
      const completedAt = isCompleted ? (t.completed_at ?? writeTs) : null;
      const createdAt =
        t.created_at && Number.isFinite(t.created_at) && t.created_at > 0 && t.created_at <= writeTs
          ? t.created_at
          : writeTs;
      const myDayDate = t.my_day_date || null;
      const sortOrder = t.sort_order !== undefined && Number.isFinite(t.sort_order) ? t.sort_order : createdAt;

      await db.batch([
        db
          .prepare(
            `INSERT INTO tasks (id, list_id, creator_id, title, note, is_completed, completed_at, is_important, my_day_date, due_date, due_time, duration_minutes, reminder_at, recurrence_rule, sort_order, created_at, updated_at)
             VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?11, ?12, ?13, ?14, ?15, ?16, ?17)`
          )
          .bind(
            t.id,
            resolvedListId,
            user.id,
            title,
            t.note ?? '',
            isCompleted,
            completedAt,
            t.is_important ? 1 : 0,
            myDayDate,
            dueDate,
            dueTime,
            clampDurationMinutes(t.duration_minutes, 60),
            reminderAt,
            normalizeRecurrenceRule(t.recurrence_rule),
            sortOrder,
            createdAt,
            writeTs
          ),
        db
          .prepare(
            `INSERT INTO user_my_day (user_id, task_id, my_day_date, updated_at) VALUES (?1, ?2, ?3, ?4)
             ON CONFLICT(user_id, task_id) DO UPDATE SET my_day_date = excluded.my_day_date, updated_at = excluded.updated_at`
          )
          .bind(user.id, t.id, myDayDate, writeTs),
      ]);
      applied++;
      continue;
    }

    const currentListId = String(existing.list_id);
    const hasCurrentAccess = await db
      .prepare(`SELECT 1 FROM list_members WHERE list_id = ?1 AND user_id = ?2`)
      .bind(currentListId, user.id)
      .first();
    if (!hasCurrentAccess) continue;

    if (resolvedListId && resolvedListId !== currentListId) {
      const hasTargetAccess = await db
        .prepare(
          `SELECT 1 FROM list_members m INNER JOIN lists l ON l.id = m.list_id
           WHERE m.list_id = ?1 AND m.user_id = ?2 AND l.deleted_at IS NULL`
        )
        .bind(resolvedListId, user.id)
        .first();
      if (!hasTargetAccess) continue;
    }

    if (!shouldApplyLww(Number(existing.updated_at), t.updated_at, t.base_updated_at, writeTs)) continue;

    if (t.deleted_at) {
      await db.batch([
        db.prepare(`UPDATE tasks SET deleted_at = ?1, updated_at = ?1 WHERE id = ?2`).bind(writeTs, t.id),
        db
          .prepare(`UPDATE task_steps SET deleted_at = ?1, updated_at = ?1 WHERE task_id = ?2 AND deleted_at IS NULL`)
          .bind(writeTs, t.id),
      ]);
      applied++;
      continue;
    }

    const nextListId = resolvedListId ?? currentListId;
    const nextTitle = t.title !== undefined ? t.title.trim() || String(existing.title) : String(existing.title);
    const nextNote = t.note !== undefined ? t.note : String(existing.note ?? '');
    const nextCompleted = t.is_completed !== undefined ? (t.is_completed ? 1 : 0) : Number(existing.is_completed ?? 0);
    const nextCompletedAt =
      t.is_completed !== undefined
        ? nextCompleted
          ? (t.completed_at ?? (existing.completed_at as number | null) ?? writeTs)
          : null
        : (existing.completed_at as number | null);
    const nextImportant = t.is_important !== undefined ? (t.is_important ? 1 : 0) : Number(existing.is_important ?? 0);
    const nextDueDate = t.due_date !== undefined ? (t.due_date || null) : (existing.due_date as string | null);
    const nextDueTime = t.due_time !== undefined ? (t.due_time || null) : (existing.due_time as string | null);
    const nextDuration =
      t.duration_minutes !== undefined
        ? clampDurationMinutes(t.duration_minutes, Number(existing.duration_minutes ?? 60))
        : Number(existing.duration_minutes ?? 60);
    const nextReminderAt = computeReminderAt(nextDueDate, nextDueTime, tzOffset);
    const nextRecurrence =
      t.recurrence_rule !== undefined
        ? normalizeRecurrenceRule(t.recurrence_rule)
        : normalizeRecurrenceRule(existing.recurrence_rule);
    const nextSort =
      t.sort_order !== undefined && Number.isFinite(t.sort_order) ? t.sort_order : Number(existing.sort_order ?? 0);
    const nextTaskMyDay =
      String(existing.creator_id) === user.id && t.my_day_date !== undefined
        ? (t.my_day_date || null)
        : (existing.my_day_date as string | null);

    const stmts = [
      db
        .prepare(
          `UPDATE tasks
           SET list_id = ?1,
               title = ?2,
               note = ?3,
               is_completed = ?4,
               completed_at = ?5,
               is_important = ?6,
               my_day_date = ?7,
               due_date = ?8,
               due_time = ?9,
               duration_minutes = ?10,
               reminder_at = ?11,
               recurrence_rule = ?12,
               sort_order = ?13,
               updated_at = ?14,
               deleted_at = NULL
           WHERE id = ?15`
        )
        .bind(
          nextListId,
          nextTitle,
          nextNote,
          nextCompleted,
          nextCompletedAt,
          nextImportant,
          nextTaskMyDay,
          nextDueDate,
          nextDueTime,
          nextDuration,
          nextReminderAt,
          nextRecurrence,
          nextSort,
          writeTs,
          t.id
        ),
    ];

    if (t.my_day_date !== undefined) {
      stmts.push(
        db
          .prepare(
            `INSERT INTO user_my_day (user_id, task_id, my_day_date, updated_at) VALUES (?1, ?2, ?3, ?4)
             ON CONFLICT(user_id, task_id) DO UPDATE SET my_day_date = excluded.my_day_date, updated_at = excluded.updated_at`
          )
          .bind(user.id, t.id, t.my_day_date || null, writeTs)
      );
    }

    await db.batch(stmts);
    applied++;
  }

  // 6. Steps (create / update / soft-delete)
  for (const s of push.steps ?? []) {
    if (!s?.id) continue;
    const existing = await db
      .prepare(`SELECT id, task_id, title, is_completed, sort_order, updated_at FROM task_steps WHERE id = ?1`)
      .bind(s.id)
      .first<{ id: string; task_id: string; title: string; is_completed: number; sort_order: number; updated_at: number }>();

    const taskId = existing?.task_id ?? s.task_id;
    if (!taskId) continue;

    const access = await db
      .prepare(
        `SELECT 1 FROM tasks t
         INNER JOIN list_members m ON m.list_id = t.list_id
         WHERE t.id = ?1 AND m.user_id = ?2`
      )
      .bind(taskId, user.id)
      .first();
    if (!access) continue;

    if (!existing) {
      if (s.deleted_at) continue;
      const title = (s.title ?? '').trim();
      if (!title) continue;
      const sortOrder = s.sort_order !== undefined && Number.isFinite(s.sort_order) ? s.sort_order : writeTs;
      await db
        .prepare(
          `INSERT INTO task_steps (id, task_id, title, is_completed, sort_order, created_at, updated_at)
           VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?6)`
        )
        .bind(s.id, taskId, title, s.is_completed ? 1 : 0, sortOrder, writeTs)
        .run();
      applied++;
      continue;
    }

    if (!shouldApplyLww(existing.updated_at, s.updated_at, s.base_updated_at, writeTs)) continue;

    if (s.deleted_at) {
      await db.prepare(`UPDATE task_steps SET deleted_at = ?1, updated_at = ?1 WHERE id = ?2`).bind(writeTs, s.id).run();
      applied++;
      continue;
    }

    const nextTitle = s.title !== undefined ? s.title.trim() || existing.title : existing.title;
    const nextCompleted = s.is_completed !== undefined ? (s.is_completed ? 1 : 0) : existing.is_completed;
    const nextSort = s.sort_order !== undefined && Number.isFinite(s.sort_order) ? s.sort_order : existing.sort_order;
    await db
      .prepare(`UPDATE task_steps SET title = ?1, is_completed = ?2, sort_order = ?3, updated_at = ?4, deleted_at = NULL WHERE id = ?5`)
      .bind(nextTitle, nextCompleted, nextSort, writeTs, s.id)
      .run();
    applied++;
  }

  // Pull phase
  const serverTime = Math.max(Date.now(), writeTs);
  const full = cursor <= 0;

  const [listsRes, groupsRes, tasksRes, stepsRes] = await Promise.all([
    db
      .prepare(
        `SELECT l.*,
                m.role AS my_role,
                lg.group_id AS group_id,
                (SELECT COUNT(*) FROM list_members lm WHERE lm.list_id = l.id) AS member_count
         FROM lists l
         INNER JOIN list_members m ON m.list_id = l.id
         LEFT JOIN list_group_items lg ON lg.list_id = l.id AND lg.user_id = ?1
         WHERE m.user_id = ?1 AND l.deleted_at IS NULL
         ORDER BY l.is_default DESC, l.sort_order ASC, l.created_at ASC`
      )
      .bind(user.id)
      .all(),
    db
      .prepare(
        `SELECT id, name, is_collapsed, sort_order, created_at, updated_at
         FROM list_groups
         WHERE user_id = ?1
         ORDER BY sort_order ASC, created_at ASC`
      )
      .bind(user.id)
      .all(),
    full
      ? db
          .prepare(
            `SELECT t.*,
                    CASE WHEN umd.task_id IS NOT NULL THEN umd.my_day_date ELSE t.my_day_date END AS effective_my_day_date,
                    u.username AS creator_username,
                    l.name AS list_name,
                    l.theme_gradient AS list_theme_gradient
             FROM tasks t
             INNER JOIN list_members m ON m.list_id = t.list_id
             INNER JOIN lists l ON l.id = t.list_id
             INNER JOIN users u ON u.id = t.creator_id
             LEFT JOIN user_my_day umd ON umd.task_id = t.id AND umd.user_id = ?1
             WHERE m.user_id = ?1 AND l.deleted_at IS NULL AND t.deleted_at IS NULL`
          )
          .bind(user.id)
          .all<Record<string, unknown>>()
      : db
          .prepare(
            `SELECT t.*,
                    CASE WHEN umd.task_id IS NOT NULL THEN umd.my_day_date ELSE t.my_day_date END AS effective_my_day_date,
                    u.username AS creator_username,
                    l.name AS list_name,
                    l.theme_gradient AS list_theme_gradient
             FROM tasks t
             INNER JOIN list_members m ON m.list_id = t.list_id
             INNER JOIN lists l ON l.id = t.list_id
             INNER JOIN users u ON u.id = t.creator_id
             LEFT JOIN user_my_day umd ON umd.task_id = t.id AND umd.user_id = ?1
             WHERE m.user_id = ?1 AND (t.updated_at > ?2 OR COALESCE(umd.updated_at, 0) > ?2 OR m.joined_at > ?2)`
          )
          .bind(user.id, cursor)
          .all<Record<string, unknown>>(),
    full
      ? db
          .prepare(
            `SELECT s.*
             FROM task_steps s
             INNER JOIN tasks t ON t.id = s.task_id
             INNER JOIN list_members m ON m.list_id = t.list_id
             INNER JOIN lists l ON l.id = t.list_id
             WHERE m.user_id = ?1 AND l.deleted_at IS NULL AND t.deleted_at IS NULL AND s.deleted_at IS NULL
             ORDER BY s.sort_order ASC, s.created_at ASC`
          )
          .bind(user.id)
          .all()
      : db
          .prepare(
            `SELECT s.*
             FROM task_steps s
             INNER JOIN tasks t ON t.id = s.task_id
             INNER JOIN list_members m ON m.list_id = t.list_id
             WHERE m.user_id = ?1 AND (s.updated_at > ?2 OR m.joined_at > ?2)
             ORDER BY s.sort_order ASC, s.created_at ASC`
          )
          .bind(user.id, cursor)
          .all(),
  ]);

  const tasks = tasksRes.results.map((row) => ({
    ...row,
    my_day_date: (row.effective_my_day_date as string | null) ?? null,
  }));

  return c.json({
    ok: true,
    applied,
    user: {
      id: user.id,
      username: user.username,
      role: user.role,
      is_active: user.is_active,
    },
    serverTime,
    cursor,
    full,
    lists: listsRes.results,
    groups: groupsRes.results,
    tasks,
    steps: stepsRes.results,
  });
});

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
