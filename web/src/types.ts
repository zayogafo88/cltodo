export type RecurrenceRule =
  | 'none'
  | 'daily'
  | 'weekdays'
  | 'weekly'
  | 'monthly'
  | 'yearly'
  | `custom:${string}`;

export type SmartViewKey = 'myday' | 'important' | 'planned';

export type User = {
  id: string;
  username: string;
  role: 'admin' | 'user';
  is_active: number;
};

export type ListGroup = {
  id: string;
  name: string;
  is_collapsed: number;
  sort_order: number;
  updated_at?: number;
};

export type TodoList = {
  id: string;
  owner_id: string;
  name: string;
  icon: string;
  theme_color: string;
  theme_gradient: string;
  is_default: number;
  share_enabled: number;
  share_code: string | null;
  sort_order: number;
  group_id?: string | null;
  my_role?: 'owner' | 'member';
  member_count?: number;
  pending_count?: number;
  updated_at?: number;
};

export type TaskStep = {
  id: string;
  task_id: string;
  title: string;
  is_completed: number;
  sort_order: number;
  updated_at?: number;
};

export type TaskItem = {
  id: string;
  list_id: string;
  creator_id: string;
  creator_username?: string;
  list_name?: string;
  list_theme_gradient?: string;
  title: string;
  note: string;
  is_completed: number;
  completed_at: number | null;
  is_important: number;
  my_day_date: string | null;
  due_date: string | null;
  due_time: string | null;
  duration_minutes: number;
  reminder_at: number | null;
  recurrence_rule: RecurrenceRule;
  created_at?: number;
  updated_at?: number;
  effective_my_day_date?: string | null;
  steps: TaskStep[];
};

export type ListMember = {
  id: string;
  username: string;
  role: 'owner' | 'member';
  joined_at: number;
};

export type AdminOverview = {
  usersCount: number;
  listsCount: number;
  tasksCount: number;
  pendingCount: number;
  allowPublicRegistration: boolean;
};

export type AdminUser = {
  id: string;
  username: string;
  role: 'admin' | 'user';
  is_active: number;
  created_at: number;
  lists_count: number;
  tasks_count: number;
};

export type InviteCode = {
  code: string;
  max_uses: number;
  used_count: number;
  expires_at: number | null;
  revoked: number;
  created_at: number;
};

export const THEME_OPTIONS = [
  { key: 'theme-aurora', label: '极光蓝', color: '#3b5bdb' },
  { key: 'theme-sunset', label: '暮光紫', color: '#9c36b5' },
  { key: 'theme-forest', label: '森野绿', color: '#2f9e6f' },
  { key: 'theme-amber', label: '琥珀橙', color: '#f08c00' },
  { key: 'theme-rose', label: '玫瑰粉', color: '#e64980' },
  { key: 'theme-graphite', label: '石墨灰', color: '#334155' },
] as const;

export const RECURRENCE_LABELS: Record<string, string> = {
  none: '不重复',
  daily: '每 1 天',
  weekdays: '工作日',
  weekly: '每 1 周',
  monthly: '每 1 个月',
  yearly: '每 1 年',
};

export function localTodayString(): string {
  const d = new Date();
  const y = d.getFullYear();
  const m = String(d.getMonth() + 1).padStart(2, '0');
  const day = String(d.getDate()).padStart(2, '0');
  return `${y}-${m}-${day}`;
}
