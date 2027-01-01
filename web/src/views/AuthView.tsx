import { useEffect, useState } from 'react';
import { Check, Lock, ShieldCheck, UserPlus } from 'lucide-react';
import { apiFetch, getServerUrl, setCachedUser, setServerUrl, setToken } from '../api/client.ts';
import type { User } from '../types.ts';

type Props = {
  onAuthed: (user: User) => void;
  onUseOffline?: () => void;
  onCancel?: () => void;
};

type Tab = 'login' | 'register' | 'setup';

export function AuthView({ onAuthed, onUseOffline, onCancel }: Props) {
  const [tab, setTab] = useState<Tab>('login');
  const [adminInitialized, setAdminInitialized] = useState(true);
  const [allowPublicReg, setAllowPublicReg] = useState(false);

  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [inviteCode, setInviteCode] = useState('');
  const [setupCode, setSetupCode] = useState('');
  const [serverInput, setServerInput] = useState(getServerUrl());
  const [showServer, setShowServer] = useState(false);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);

  useEffect(() => {
    apiFetch<{ adminInitialized: boolean; allowPublicRegistration: boolean }>('/api/v1/auth/bootstrap-status')
      .then((res) => {
        setAdminInitialized(res.adminInitialized);
        setAllowPublicReg(res.allowPublicRegistration);
        if (!res.adminInitialized) setTab('setup');
      })
      .catch(() => {});
  }, []);

  async function handleSubmit(e: React.FormEvent) {
    e.preventDefault();
    setError('');
    setLoading(true);
    setServerUrl(serverInput);

    try {
      let res: { token: string; user: User };
      if (tab === 'setup') {
        res = await apiFetch('/api/v1/auth/setup-admin', {
          method: 'POST',
          body: JSON.stringify({ setupCode, username, password, deviceName: 'Web' }),
        });
      } else if (tab === 'register') {
        res = await apiFetch('/api/v1/auth/register', {
          method: 'POST',
          body: JSON.stringify({ username, password, inviteCode, deviceName: 'Web' }),
        });
      } else {
        res = await apiFetch('/api/v1/auth/login', {
          method: 'POST',
          body: JSON.stringify({ username, password, deviceName: 'Web' }),
        });
      }
      setToken(res.token);
      setCachedUser(res.user);
      onAuthed(res.user);
    } catch (err) {
      setError(err instanceof Error ? err.message : '操作失败');
    } finally {
      setLoading(false);
    }
  }

  return (
    <div className="min-h-screen theme-aurora flex items-center justify-center p-4">
      <div className="w-full max-w-[420px] bg-white/95 backdrop-blur-md rounded-3xl shadow-2xl p-6 sm:p-7 space-y-5">
        <div className="text-center space-y-1.5">
          <div className="w-12 h-12 rounded-2xl theme-aurora mx-auto flex items-center justify-center text-white shadow-md">
            <Check className="w-6 h-6" strokeWidth={3} />
          </div>
          <h1 className="text-xl font-extrabold tracking-tight text-slate-900">CloudToDo</h1>
          <p className="text-xs text-slate-500">微软 To Do 自建平替 · Cloudflare Workers + D1</p>
        </div>

        <div className="grid grid-cols-2 sm:grid-cols-3 gap-1 bg-slate-100 p-1 rounded-xl text-xs font-semibold">
          <button
            type="button"
            onClick={() => { setTab('login'); setError(''); }}
            className={`py-2 rounded-lg flex items-center justify-center gap-1 transition ${
              tab === 'login' ? 'bg-white text-indigo-600 shadow-sm' : 'text-slate-500 hover:text-slate-700'
            }`}
          >
            <Lock className="w-3.5 h-3.5" /> 登录
          </button>
          <button
            type="button"
            onClick={() => { setTab('register'); setError(''); }}
            className={`py-2 rounded-lg flex items-center justify-center gap-1 transition ${
              tab === 'register' ? 'bg-white text-indigo-600 shadow-sm' : 'text-slate-500 hover:text-slate-700'
            }`}
          >
            <UserPlus className="w-3.5 h-3.5" /> {allowPublicReg ? '注册' : '邀请注册'}
          </button>
          {!adminInitialized && (
            <button
              type="button"
              onClick={() => { setTab('setup'); setError(''); }}
              className={`py-2 rounded-lg flex items-center justify-center gap-1 transition ${
                tab === 'setup' ? 'bg-white text-indigo-600 shadow-sm' : 'text-slate-500 hover:text-slate-700'
              }`}
            >
              <ShieldCheck className="w-3.5 h-3.5" /> 初始化
            </button>
          )}
        </div>

        {(() => {
          const pendingJoin = typeof sessionStorage !== 'undefined' ? sessionStorage.getItem('ctd_pending_join_code') : null;
          if (!pendingJoin) return null;
          return (
            <div className="p-3 rounded-xl bg-indigo-50 border border-indigo-200 text-xs text-indigo-700 font-medium text-center">
              请先登录，登录成功后将自动加入共享清单（<span className="font-mono font-bold">{pendingJoin}</span>）
            </div>
          );
        })()}

        <form onSubmit={handleSubmit} className="space-y-3">
          {tab === 'setup' && (
            <>
              <div className="p-3 rounded-xl bg-amber-50 border border-amber-200 text-xs text-amber-800">
                首次部署未创建管理员。输入环境变量 <code>ADMIN_SETUP_CODE</code> 初始化唯一管理员，完成后该入口自动关闭。
              </div>
              <input
                type="text"
                required
                placeholder="环境变量 ADMIN_SETUP_CODE"
                value={setupCode}
                onChange={(e) => setSetupCode(e.target.value)}
                className="w-full px-3.5 py-2.5 rounded-xl bg-slate-100 text-sm font-mono focus:outline-none focus:ring-2 focus:ring-indigo-500"
              />
            </>
          )}

          {tab === 'register' && !allowPublicReg && (
            <input
              type="text"
              required
              placeholder="注册邀请码（例如 CTD-XXXXXX）"
              value={inviteCode}
              onChange={(e) => setInviteCode(e.target.value.toUpperCase())}
              className="w-full px-3.5 py-2.5 rounded-xl bg-indigo-50 border border-indigo-200 text-sm font-mono uppercase focus:outline-none focus:ring-2 focus:ring-indigo-500"
            />
          )}

          <input
            type="text"
            required
            placeholder="用户名"
            value={username}
            onChange={(e) => setUsername(e.target.value)}
            className="w-full px-3.5 py-2.5 rounded-xl bg-slate-100 text-sm focus:outline-none focus:ring-2 focus:ring-indigo-500"
          />
          <input
            type="password"
            required
            placeholder={tab === 'setup' ? '管理员密码（至少 8 位）' : '密码'}
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            className="w-full px-3.5 py-2.5 rounded-xl bg-slate-100 text-sm focus:outline-none focus:ring-2 focus:ring-indigo-500"
          />

          <button
            type="button"
            onClick={() => setShowServer((v) => !v)}
            className="text-xs text-slate-500 hover:text-indigo-600 transition"
          >
            {showServer ? '隐藏自定义服务器地址' : '自定义 Worker 服务器地址（可选）'}
          </button>

          {showServer && (
            <input
              type="url"
              placeholder="留空默认当前域名，例如 https://cloudtodo.cloudtodo.workers.dev"
              value={serverInput}
              onChange={(e) => setServerInput(e.target.value)}
              className="w-full px-3 py-2 rounded-xl bg-slate-50 border border-slate-200 text-xs font-mono text-slate-600 focus:outline-none focus:ring-2 focus:ring-indigo-500"
            />
          )}

          {error && <div className="p-2.5 rounded-xl bg-rose-50 border border-rose-200 text-xs text-rose-600">{error}</div>}

          <button
            type="submit"
            disabled={loading}
            className="w-full py-2.5 rounded-xl bg-indigo-600 hover:bg-indigo-700 disabled:opacity-60 text-white text-sm font-bold shadow-md transition"
          >
            {loading ? '提交中...' : tab === 'setup' ? '初始化唯一管理员' : tab === 'register' ? '注册并登录' : '登录'}
          </button>

          {(onUseOffline || onCancel) && (
            <button
              type="button"
              onClick={onCancel ?? onUseOffline}
              className="w-full py-2.5 rounded-xl bg-slate-100 hover:bg-slate-200 text-slate-700 text-xs font-semibold transition"
            >
              {onCancel ? '返回继续离线使用' : '不登录，先离线使用（数据存本地，随时登录同步）'}
            </button>
          )}
        </form>
      </div>
    </div>
  );
}
