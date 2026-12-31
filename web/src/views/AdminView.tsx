import { useEffect, useState } from 'react';
import { Download, KeyRound, Plus, Shield, Trash2, Users } from 'lucide-react';
import { apiFetch, downloadBackupJson } from '../api/client.ts';
import type { AdminOverview, AdminUser, InviteCode } from '../types.ts';

type Props = {
  onToast: (msg: string) => void;
};

export function AdminView({ onToast }: Props) {
  const [overview, setOverview] = useState<AdminOverview | null>(null);
  const [users, setUsers] = useState<AdminUser[]>([]);
  const [invites, setInvites] = useState<InviteCode[]>([]);
  const [maxUses, setMaxUses] = useState(5);
  const [expiresInDays, setExpiresInDays] = useState(7);

  async function loadAll() {
    try {
      const [ov, us, inv] = await Promise.all([
        apiFetch<AdminOverview>('/api/v1/admin/overview'),
        apiFetch<{ users: AdminUser[] }>('/api/v1/admin/users'),
        apiFetch<{ invites: InviteCode[] }>('/api/v1/admin/invites'),
      ]);
      setOverview(ov);
      setUsers(us.users);
      setInvites(inv.invites);
    } catch (err) {
      onToast(err instanceof Error ? err.message : '加载管理数据失败');
    }
  }

  useEffect(() => {
    loadAll();
  }, []);

  async function togglePublicReg(next: boolean) {
    await apiFetch('/api/v1/admin/settings', {
      method: 'PATCH',
      body: JSON.stringify({ allowPublicRegistration: next }),
    });
    setOverview((prev) => (prev ? { ...prev, allowPublicRegistration: next } : prev));
    onToast(next ? '已开启公开注册' : '已关闭公开注册，仅限邀请码注册');
  }

  async function createInvite() {
    const res = await apiFetch<{ invite: InviteCode }>('/api/v1/admin/invites', {
      method: 'POST',
      body: JSON.stringify({ maxUses, expiresInDays }),
    });
    setInvites((prev) => [res.invite, ...prev]);
    navigator.clipboard?.writeText(res.invite.code).catch(() => {});
    onToast(`已生成并复制邀请码：${res.invite.code}`);
  }

  async function revokeInvite(code: string) {
    await apiFetch(`/api/v1/admin/invites/${code}`, { method: 'DELETE' });
    setInvites((prev) => prev.map((i) => (i.code === code ? { ...i, revoked: 1 } : i)));
    onToast(`已作废邀请码 ${code}`);
  }

  async function toggleUserActive(u: AdminUser) {
    const next = !u.is_active;
    await apiFetch(`/api/v1/admin/users/${u.id}`, {
      method: 'PATCH',
      body: JSON.stringify({ is_active: next }),
    });
    setUsers((prev) => prev.map((x) => (x.id === u.id ? { ...x, is_active: next ? 1 : 0 } : x)));
    onToast(`已${next ? '启用' : '禁用'}用户 ${u.username}`);
  }

  async function resetPassword(u: AdminUser) {
    const nextPwd = window.prompt(`为用户「${u.username}」设置新密码（至少 6 位）：`);
    if (!nextPwd || nextPwd.length < 6) return;
    await apiFetch(`/api/v1/admin/users/${u.id}/reset-password`, {
      method: 'POST',
      body: JSON.stringify({ newPassword: nextPwd }),
    });
    onToast(`已重置 ${u.username} 的密码并强制下线旧设备`);
  }

  async function deleteUser(u: AdminUser) {
    if (!window.confirm(`确定移除用户「${u.username}」及其数据？此操作不可撤销。`)) return;
    await apiFetch(`/api/v1/admin/users/${u.id}`, { method: 'DELETE' });
    setUsers((prev) => prev.filter((x) => x.id !== u.id));
    onToast(`已移除用户 ${u.username}`);
  }

  return (
    <div className="h-full overflow-y-auto bg-slate-50 p-4 sm:p-6 space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="text-xl font-bold text-slate-900 flex items-center gap-2">
            <Shield className="w-5 h-5 text-indigo-600" /> 管理员后台
          </h2>
          <p className="text-xs text-slate-500 mt-0.5">用户管理、邀请码控制、数据概览与全站备份</p>
        </div>
        <button
          onClick={() => downloadBackupJson('all').then(() => onToast('已导出全站 JSON 备份')).catch(() => onToast('导出失败'))}
          className="px-4 py-2 rounded-xl bg-indigo-600 hover:bg-indigo-700 text-white text-xs font-semibold flex items-center gap-1.5 shadow-sm transition"
        >
          <Download className="w-4 h-4" /> 一键导出全量 JSON
        </button>
      </div>

      <div className="grid grid-cols-2 lg:grid-cols-4 gap-3">
        {[
          { label: '用户数', val: overview?.usersCount ?? '-', color: 'text-slate-900' },
          { label: '清单数', val: overview?.listsCount ?? '-', color: 'text-indigo-600' },
          { label: '总任务数', val: overview?.tasksCount ?? '-', color: 'text-slate-900' },
          { label: '待办未完成', val: overview?.pendingCount ?? '-', color: 'text-amber-600' },
        ].map((card) => (
          <div key={card.label} className="bg-white rounded-2xl border border-slate-200 p-4 shadow-xs">
            <div className="text-xs text-slate-500">{card.label}</div>
            <div className={`text-2xl font-extrabold mt-1 ${card.color}`}>{card.val}</div>
          </div>
        ))}
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-2 gap-4">
        <div className="bg-white rounded-2xl border border-slate-200 p-4 space-y-4 shadow-xs">
          <div className="flex items-center justify-between border-b border-slate-100 pb-3">
            <div>
              <h3 className="text-sm font-bold text-slate-900 flex items-center gap-1.5">
                <KeyRound className="w-4 h-4 text-indigo-600" /> 注册控制与邀请码
              </h3>
              <p className="text-xs text-slate-500">免邮件邀请制，默认关闭公开注册</p>
            </div>
            <label className="flex items-center gap-2 text-xs font-semibold cursor-pointer">
              <span className="text-slate-600">{overview?.allowPublicRegistration ? '公开注册：开' : '公开注册：关'}</span>
              <input
                type="checkbox"
                checked={Boolean(overview?.allowPublicRegistration)}
                onChange={(e) => togglePublicReg(e.target.checked)}
                className="w-4 h-4 accent-indigo-600"
              />
            </label>
          </div>

          <div className="flex flex-wrap gap-2">
            <select
              value={maxUses}
              onChange={(e) => setMaxUses(Number(e.target.value))}
              className="px-3 py-2 rounded-xl bg-slate-100 text-xs font-medium"
            >
              <option value={1}>限用 1 次</option>
              <option value={5}>限用 5 次</option>
              <option value={20}>限用 20 次</option>
            </select>
            <select
              value={expiresInDays}
              onChange={(e) => setExpiresInDays(Number(e.target.value))}
              className="px-3 py-2 rounded-xl bg-slate-100 text-xs font-medium"
            >
              <option value={1}>24 小时有效</option>
              <option value={7}>7 天有效</option>
              <option value={30}>30 天有效</option>
            </select>
            <button
              onClick={createInvite}
              className="px-3.5 py-2 rounded-xl bg-indigo-600 hover:bg-indigo-700 text-white text-xs font-semibold flex items-center gap-1"
            >
              <Plus className="w-3.5 h-3.5" /> 生成邀请码
            </button>
          </div>

          <div className="space-y-2 max-h-72 overflow-y-auto">
            {invites.map((inv) => {
              const expired = Boolean(inv.expires_at && inv.expires_at < Date.now());
              const invalid = Boolean(inv.revoked || expired || inv.used_count >= inv.max_uses);
              return (
                <div key={inv.code} className="flex items-center justify-between p-2.5 rounded-xl bg-slate-50 border border-slate-100 text-xs">
                  <div className="flex items-center gap-2.5">
                    <span className="font-mono font-bold text-indigo-600">{inv.code}</span>
                    <span className="text-slate-500">
                      {inv.used_count}/{inv.max_uses} 次
                    </span>
                  </div>
                  {invalid ? (
                    <span className="text-slate-400">{inv.revoked ? '已作废' : expired ? '已过期' : '已用完'}</span>
                  ) : (
                    <button onClick={() => revokeInvite(inv.code)} className="text-rose-500 hover:underline font-semibold">
                      作废
                    </button>
                  )}
                </div>
              );
            })}
            {invites.length === 0 && <div className="text-xs text-slate-400 py-4 text-center">暂无邀请码</div>}
          </div>
        </div>

        <div className="bg-white rounded-2xl border border-slate-200 p-4 space-y-3 shadow-xs">
          <div className="border-b border-slate-100 pb-3">
            <h3 className="text-sm font-bold text-slate-900 flex items-center gap-1.5">
              <Users className="w-4 h-4 text-indigo-600" /> 用户列表管理
            </h3>
            <p className="text-xs text-slate-500">禁用账号或重置密码将立即撤销对应登录令牌</p>
          </div>
          <div className="space-y-2 max-h-80 overflow-y-auto">
            {users.map((u) => (
              <div key={u.id} className="flex flex-wrap items-center justify-between gap-2 p-2.5 rounded-xl bg-slate-50 border border-slate-100 text-xs">
                <div>
                  <div className="font-bold text-slate-800 flex items-center gap-1.5">
                    {u.username}
                    <span className={`px-1.5 py-0.5 rounded ${u.role === 'admin' ? 'bg-indigo-100 text-indigo-700' : 'bg-slate-200 text-slate-600'}`}>
                      {u.role === 'admin' ? '管理员' : '成员'}
                    </span>
                    {!u.is_active && <span className="px-1.5 py-0.5 rounded bg-rose-100 text-rose-600">已禁用</span>}
                  </div>
                  <div className="text-slate-500 mt-0.5">
                    {u.lists_count} 清单 · {u.tasks_count} 任务
                  </div>
                </div>
                {u.role !== 'admin' && (
                  <div className="flex items-center gap-1.5">
                    <button onClick={() => toggleUserActive(u)} className="px-2 py-1 rounded-lg bg-white border border-slate-200 hover:bg-slate-100 font-medium">
                      {u.is_active ? '禁用' : '启用'}
                    </button>
                    <button onClick={() => resetPassword(u)} className="px-2 py-1 rounded-lg bg-white border border-slate-200 hover:bg-slate-100 font-medium">
                      重置密码
                    </button>
                    <button onClick={() => deleteUser(u)} className="p-1 rounded-lg text-rose-500 hover:bg-rose-50">
                      <Trash2 className="w-3.5 h-3.5" />
                    </button>
                  </div>
                )}
              </div>
            ))}
          </div>
        </div>
      </div>
    </div>
  );
}
