import { Hono } from 'hono';
import { cors } from 'hono/cors';
import type { AppEnv } from './types.ts';
import { authRoutes } from './routes/auth.ts';
import { listsRoutes } from './routes/lists.ts';
import { groupsRoutes } from './routes/groups.ts';
import { tasksRoutes } from './routes/tasks.ts';
import { syncRoutes } from './routes/sync.ts';
import { adminRoutes } from './routes/admin.ts';
import { exportRoutes } from './routes/export.ts';

const app = new Hono<AppEnv>();

app.use(
  '/api/*',
  cors({
    origin: '*',
    allowMethods: ['GET', 'POST', 'PATCH', 'PUT', 'DELETE', 'OPTIONS'],
    allowHeaders: ['Content-Type', 'Authorization'],
  })
);

app.get('/api/v1/health', (c) =>
  c.json({
    ok: true,
    service: c.env.APP_NAME ?? 'CloudToDo',
    timestamp: Date.now(),
  })
);

app.route('/api/v1/auth', authRoutes);
app.route('/api/v1/lists', listsRoutes);
app.route('/api/v1/groups', groupsRoutes);
app.route('/api/v1/tasks', tasksRoutes);
app.route('/api/v1/sync', syncRoutes);
app.route('/api/v1/admin', adminRoutes);
app.route('/api/v1/export', exportRoutes);

// Fall back to Static Assets (built Web/PWA app) when configured
app.get('*', async (c) => {
  if (c.env.ASSETS) {
    return c.env.ASSETS.fetch(c.req.raw);
  }
  return c.json({ ok: true, message: 'CloudToDo API is running. Build web/dist to serve the PWA.' });
});

export default app;
