export type Env = {
  DB: D1Database;
  ASSETS?: Fetcher;
  ADMIN_SETUP_CODE?: string;
  APP_NAME?: string;
};

export type AuthUser = {
  id: string;
  username: string;
  role: 'admin' | 'user';
  is_active: number;
};

export type AppVariables = {
  user: AuthUser;
  sessionId: string;
  tokenHash: string;
};

export type AppEnv = {
  Bindings: Env;
  Variables: AppVariables;
};

export type RecurrenceRule =
  | 'none'
  | 'daily'
  | 'weekdays'
  | 'weekly'
  | 'monthly'
  | 'yearly'
  | `custom:${string}`;

