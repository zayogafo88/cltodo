-- Remove the restrictive CHECK constraint on tasks.recurrence_rule so
-- 'yearly' and custom recurrence rules (e.g. 'custom:2:weeks:5,6', 'custom:3:years')
-- can be stored without SQLITE_CONSTRAINT errors.
-- D1 enforces foreign_keys=ON with ON DELETE CASCADE, so we snapshot child tables
-- (task_steps and user_my_day) before rebuilding tasks and restore them immediately after.

CREATE TABLE _bak_task_steps AS SELECT * FROM task_steps;
CREATE TABLE _bak_user_my_day AS SELECT * FROM user_my_day;

CREATE TABLE tasks_new (
  id TEXT PRIMARY KEY,
  list_id TEXT NOT NULL,
  creator_id TEXT NOT NULL,
  title TEXT NOT NULL,
  note TEXT NOT NULL DEFAULT '',
  is_completed INTEGER NOT NULL DEFAULT 0,
  completed_at INTEGER,
  is_important INTEGER NOT NULL DEFAULT 0,
  my_day_date TEXT,
  due_date TEXT,
  due_time TEXT,
  duration_minutes INTEGER NOT NULL DEFAULT 60,
  reminder_at INTEGER,
  recurrence_rule TEXT NOT NULL DEFAULT 'none',
  sort_order INTEGER NOT NULL DEFAULT 0,
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL,
  deleted_at INTEGER,
  FOREIGN KEY (list_id) REFERENCES lists(id) ON DELETE CASCADE,
  FOREIGN KEY (creator_id) REFERENCES users(id) ON DELETE CASCADE
);

INSERT INTO tasks_new (
  id, list_id, creator_id, title, note, is_completed, completed_at, is_important,
  my_day_date, due_date, due_time, duration_minutes, reminder_at, recurrence_rule,
  sort_order, created_at, updated_at, deleted_at
)
SELECT
  id, list_id, creator_id, title, note, is_completed, completed_at, is_important,
  my_day_date, due_date, due_time, duration_minutes, reminder_at, recurrence_rule,
  sort_order, created_at, updated_at, deleted_at
FROM tasks;

DROP TABLE tasks;
ALTER TABLE tasks_new RENAME TO tasks;

CREATE INDEX IF NOT EXISTS idx_tasks_list ON tasks(list_id);
CREATE INDEX IF NOT EXISTS idx_tasks_due_date ON tasks(due_date);
CREATE INDEX IF NOT EXISTS idx_tasks_updated ON tasks(updated_at);
CREATE INDEX IF NOT EXISTS idx_tasks_my_day ON tasks(my_day_date);

INSERT OR IGNORE INTO task_steps (
  id, task_id, title, is_completed, sort_order, created_at, updated_at, deleted_at
)
SELECT
  id, task_id, title, is_completed, sort_order, created_at, updated_at, deleted_at
FROM _bak_task_steps;

INSERT OR IGNORE INTO user_my_day (
  user_id, task_id, my_day_date, updated_at
)
SELECT
  user_id, task_id, my_day_date, updated_at
FROM _bak_user_my_day;

DROP TABLE _bak_task_steps;
DROP TABLE _bak_user_my_day;
