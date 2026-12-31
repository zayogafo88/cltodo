-- CloudToDo D1 Additive Migration: Personal List Groups (matching Microsoft To Do folders)
-- Non-destructive: creates two new tables only, never alters existing users/lists/tasks rows.
-- Per-user mapping allows each member of a shared list to group it independently.

CREATE TABLE IF NOT EXISTS list_groups (
  id TEXT PRIMARY KEY,
  user_id TEXT NOT NULL,
  name TEXT NOT NULL,
  is_collapsed INTEGER NOT NULL DEFAULT 0,
  sort_order INTEGER NOT NULL DEFAULT 0,
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL,
  FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_list_groups_user ON list_groups(user_id);

CREATE TABLE IF NOT EXISTS list_group_items (
  user_id TEXT NOT NULL,
  list_id TEXT NOT NULL,
  group_id TEXT NOT NULL,
  sort_order INTEGER NOT NULL DEFAULT 0,
  PRIMARY KEY (user_id, list_id),
  FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
  FOREIGN KEY (group_id) REFERENCES list_groups(id) ON DELETE CASCADE,
  FOREIGN KEY (list_id) REFERENCES lists(id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_list_group_items_group ON list_group_items(group_id);
