import type { User } from '../types.ts';

const TOKEN_KEY = 'cloudtodo_token';
const USER_KEY = 'cloudtodo_user';
const SERVER_KEY = 'cloudtodo_server_url';

export function getToken(): string | null {
  return localStorage.getItem(TOKEN_KEY);
}

export function setToken(token: string | null): void {
  if (token) localStorage.setItem(TOKEN_KEY, token);
  else localStorage.removeItem(TOKEN_KEY);
}

export function getCachedUser(): User | null {
  try {
    const raw = localStorage.getItem(USER_KEY);
    if (!raw) return null;
    const parsed = JSON.parse(raw) as User;
    return parsed && typeof parsed.username === 'string' ? parsed : null;
  } catch {
    return null;
  }
}

export function setCachedUser(user: User | null): void {
  if (user) localStorage.setItem(USER_KEY, JSON.stringify(user));
  else localStorage.removeItem(USER_KEY);
}

export function getServerUrl(): string {
  return localStorage.getItem(SERVER_KEY) || '';
}

export function setServerUrl(url: string): void {
  const cleaned = url.trim().replace(/\/+$/, '');
  if (cleaned) localStorage.setItem(SERVER_KEY, cleaned);
  else localStorage.removeItem(SERVER_KEY);
}

export class ApiError extends Error {
  status: number;
  constructor(status: number, message: string) {
    super(message);
    this.status = status;
  }
}

export async function apiFetch<T>(path: string, init: RequestInit = {}): Promise<T> {
  const base = getServerUrl();
  const token = getToken();
  const headers = new Headers(init.headers ?? {});
  if (!headers.has('Content-Type') && init.body) {
    headers.set('Content-Type', 'application/json');
  }
  if (token) {
    headers.set('Authorization', `Bearer ${token}`);
  }

  const res = await fetch(`${base}${path}`, { ...init, headers });
  const data = await res.json().catch(() => ({}));
  if (!res.ok) {
    throw new ApiError(res.status, (data as { error?: string }).error || `请求失败 (${res.status})`);
  }
  return data as T;
}

export async function downloadBackupJson(scope: 'user' | 'all' = 'user'): Promise<void> {
  const base = getServerUrl();
  const token = getToken();
  const res = await fetch(`${base}/api/v1/export/json?scope=${scope}`, {
    headers: token ? { Authorization: `Bearer ${token}` } : {},
  });
  if (!res.ok) throw new Error('导出备份失败');
  const blob = await res.blob();
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = scope === 'all' ? 'cloudtodo-full-backup.json' : 'cloudtodo-backup.json';
  a.click();
  URL.revokeObjectURL(url);
}
