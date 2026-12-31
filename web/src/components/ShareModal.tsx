import { useEffect, useState } from 'react';
import QRCode from 'qrcode';
import { Copy, RefreshCw, X } from 'lucide-react';
import { apiFetch } from '../api/client.ts';
import type { ListMember, TodoList } from '../types.ts';

type Props = {
  list: TodoList;
  currentUserId: string;
  onClose: () => void;
  onUpdated: () => void;
  onLeft?: () => void;
  onToast: (msg: string) => void;
};

export function ShareModal({ list, currentUserId, onClose, onUpdated, onLeft, onToast }: Props) {
  const [shareCode, setShareCode] = useState<string | null>(list.share_code);
  const [shareEnabled, setShareEnabled] = useState<boolean>(Boolean(list.share_enabled));
  const [members, setMembers] = useState<ListMember[]>([]);
  const [qrUrl, setQrUrl] = useState<string>('');

  async function loadMembers() {
    try {
      const res = await apiFetch<{ members: ListMember[] }>(`/api/v1/lists/${list.id}/members`);
      setMembers(res.members);
    } catch (err) {
      onToast(err instanceof Error ? err.message : '加载成员失败');
    }
  }

  useEffect(() => {
    loadMembers();
  }, [list.id]);

  useEffect(() => {
    if (shareEnabled && shareCode) {
      const link = `${window.location.origin}/?join=${shareCode}`;
      QRCode.toDataURL(link, { width: 160, margin: 1 }).then(setQrUrl).catch(() => {});
    } else {
      setQrUrl('');
    }
  }, [shareEnabled, shareCode]);

  async function enableOrResetShare() {
    try {
      const res = await apiFetch<{ shareEnabled: boolean; shareCode: string }>(`/api/v1/lists/${list.id}/share`, {
        method: 'POST',
      });
      setShareEnabled(res.shareEnabled);
      setShareCode(res.shareCode);
      onUpdated();
      onToast(`共享邀请码已生成：${res.shareCode}`);
    } catch (err) {
      onToast(err instanceof Error ? err.message : '操作失败');
    }
  }

  async function closeShare() {
    if (!window.confirm('关闭共享后，其他成员将立即失去该清单的访问权限，确定继续？')) return;
    try {
      await apiFetch(`/api/v1/lists/${list.id}/share`, { method: 'DELETE' });
      setShareEnabled(false);
      setShareCode(null);
      setMembers((prev) => prev.filter((m) => m.role === 'owner'));
      onUpdated();
      onToast('已关闭共享并移除其他成员');
    } catch (err) {
      onToast(err instanceof Error ? err.message : '关闭共享失败');
    }
  }

  async function removeMember(userId: string, username: string) {
    try {
      await apiFetch(`/api/v1/lists/${list.id}/members/${userId}`, { method: 'DELETE' });
      setMembers((prev) => prev.filter((m) => m.id !== userId));
      onUpdated();
      onToast(`已移除成员 ${username}`);
    } catch (err) {
      onToast(err instanceof Error ? err.message : '移除失败');
    }
  }

  async function leaveSharedList() {
    if (!window.confirm(`确定退出共享清单「${list.name}」？`)) return;
    try {
      await apiFetch(`/api/v1/lists/${list.id}/members/${currentUserId}`, { method: 'DELETE' });
      onUpdated();
      onLeft?.();
      onClose();
      onToast(`已退出清单「${list.name}」`);
    } catch (err) {
      onToast(err instanceof Error ? err.message : '退出失败');
    }
  }

  const isOwner = list.my_role === 'owner';

  return (
    <div className="fixed inset-0 z-50 bg-black/45 backdrop-blur-xs flex items-center justify-center p-4">
      <div className="w-full max-w-[420px] bg-white rounded-3xl p-5 shadow-2xl space-y-4">
        <div className="flex items-center justify-between">
          <div>
            <h3 className="text-base font-bold text-slate-900">共享清单 · {list.name}</h3>
            <p className="text-xs text-slate-500">无需邮箱，通过 6 位邀请码或二维码双向同步</p>
          </div>
          <button onClick={onClose} className="w-8 h-8 rounded-full bg-slate-100 hover:bg-slate-200 flex items-center justify-center">
            <X className="w-4 h-4" />
          </button>
        </div>

        {shareEnabled && shareCode ? (
          <div className="rounded-2xl bg-slate-50 border border-slate-200 p-4 flex items-center justify-between gap-4">
            <div className="space-y-2">
              <div className="text-xs text-slate-500 font-medium">6 位共享邀请码</div>
              <div className="text-2xl font-mono font-extrabold tracking-[0.22em] text-indigo-600">{shareCode}</div>
              <div className="flex items-center gap-2">
                <button
                  onClick={() => {
                    navigator.clipboard?.writeText(shareCode);
                    onToast(`已复制共享码 ${shareCode}`);
                  }}
                  className="px-2.5 py-1 rounded-lg bg-indigo-600 text-white text-xs font-semibold flex items-center gap-1"
                >
                  <Copy className="w-3 h-3" /> 复制
                </button>
                {isOwner && (
                  <button
                    onClick={enableOrResetShare}
                    className="px-2.5 py-1 rounded-lg bg-white border border-slate-200 text-slate-600 text-xs font-medium flex items-center gap-1 hover:bg-slate-100"
                  >
                    <RefreshCw className="w-3 h-3" /> 重置
                  </button>
                )}
              </div>
            </div>
            {qrUrl && <img src={qrUrl} alt="共享二维码" className="w-24 h-24 rounded-xl border border-slate-200 bg-white p-1" />}
          </div>
        ) : (
          <div className="rounded-2xl bg-slate-50 border border-dashed border-slate-300 p-5 text-center space-y-3">
            <p className="text-xs text-slate-500">当前清单未开启共享</p>
            {isOwner && (
              <button onClick={enableOrResetShare} className="px-4 py-2 rounded-xl bg-indigo-600 text-white text-xs font-semibold">
                开启共享并生成 6 位码
              </button>
            )}
          </div>
        )}

        <div className="space-y-2">
          <div className="text-xs font-semibold text-slate-500">当前成员 ({members.length})</div>
          <div className="space-y-1.5 max-h-44 overflow-y-auto">
            {members.map((m) => (
              <div key={m.id} className="flex items-center justify-between p-2.5 rounded-xl bg-slate-50 text-xs">
                <div className="flex items-center gap-2">
                  <span className="w-7 h-7 rounded-full bg-indigo-600 text-white font-bold flex items-center justify-center uppercase">
                    {m.username.slice(0, 1)}
                  </span>
                  <span className="font-bold text-slate-800">{m.username}</span>
                </div>
                {m.role === 'owner' ? (
                  <span className="px-2 py-0.5 rounded bg-indigo-100 text-indigo-700 font-semibold">房主</span>
                ) : isOwner ? (
                  <button onClick={() => removeMember(m.id, m.username)} className="text-rose-500 hover:underline font-medium">
                    移除
                  </button>
                ) : (
                  <span className="text-slate-400">成员</span>
                )}
              </div>
            ))}
          </div>
        </div>

        <div className="flex items-center justify-between pt-2 border-t border-slate-100">
          {isOwner && shareEnabled ? (
            <button onClick={closeShare} className="text-xs text-rose-500 font-semibold hover:underline">
              关闭共享
            </button>
          ) : !isOwner ? (
            <button onClick={leaveSharedList} className="text-xs text-rose-500 font-semibold hover:underline">
              退出共享清单
            </button>
          ) : (
            <span />
          )}
          <button onClick={onClose} className="px-4 py-2 rounded-xl bg-slate-900 text-white text-xs font-semibold">
            完成
          </button>
        </div>
      </div>
    </div>
  );
}
