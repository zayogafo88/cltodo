import type { MiddlewareHandler } from 'hono';
import type { AppEnv, AuthUser } from '../types.ts';
import { sha256Hex } from '../utils/crypto.ts';

export const requireAuth: MiddlewareHandler<AppEnv> = async (c, next) => {
  const header = c.req.header('Authorization') ?? '';
  if (!header.startsWith('Bearer ')) {
    return c.json({ error: 'Unauthorized: missing Bearer token' }, 401);
  }
  const token = header.slice(7).trim();
  if (!token) {
    return c.json({ error: 'Unauthorized: empty token' }, 401);
  }

  const tokenHash = await sha256Hex(token);
  const now = Date.now();

  const row = await c.env.DB.prepare(
    `SELECT s.id AS session_id, s.expires_at, s.last_used_at, u.id, u.username, u.role, u.is_active
     FROM sessions s
     INNER JOIN users u ON u.id = s.user_id
     WHERE s.token_hash = ?1`
  )
    .bind(tokenHash)
    .first<{
      session_id: string;
      expires_at: number;
      last_used_at: number;
      id: string;
      username: string;
      role: 'admin' | 'user';
      is_active: number;
    }>();

  if (!row || row.expires_at < now) {
    return c.json({ error: 'Unauthorized: invalid or expired session' }, 401);
  }
  if (!row.is_active) {
    return c.json({ error: 'Forbidden: account is disabled' }, 403);
  }

  // Throttle last_used_at writes to at most once per hour to conserve D1 write quota
  if (now - (row.last_used_at ?? 0) > 3600_000) {
    c.executionCtx?.waitUntil?.(
      c.env.DB.prepare(`UPDATE sessions SET last_used_at = ?1 WHERE id = ?2`).bind(now, row.session_id).run()
    );
  }

  const user: AuthUser = {
    id: row.id,
    username: row.username,
    role: row.role,
    is_active: row.is_active,
  };
  c.set('user', user);
  c.set('sessionId', row.session_id);
  c.set('tokenHash', tokenHash);
  await next();
};

export const requireAdmin: MiddlewareHandler<AppEnv> = async (c, next) => {
  const user = c.get('user');
  if (!user || user.role !== 'admin') {
    return c.json({ error: 'Forbidden: admin access required' }, 403);
  }
  await next();
};
