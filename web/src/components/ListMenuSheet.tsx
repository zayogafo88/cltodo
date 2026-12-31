import { useState } from 'react';
import { ArrowDown, ArrowUp, ChevronLeft, Copy, Home, Palette, Pencil, Send, Share2, Trash2, ArrowUpDown, X } from 'lucide-react';
import { THEME_OPTIONS, type TodoList } from '../types.ts';
import { SORT_LABELS, type SortKey, type SortPref } from '../utils/prefs.ts';

interface Props {
  list: TodoList;
  sort: SortPref | null;
  onClose: () => void;
  onRename: () => void;
  onSort: (s: SortPref | null) => void;
  onShortcut: () => void;
  onTheme: (key: string) => void;
  onSend: () => void;
  onDuplicate: () => void;
  onShare: () => void;
  onDelete: () => void;
}

export function ListMenuSheet(p: Props) {
  const [view, setView] = useState<'menu' | 'sort' | 'theme'>('menu');
  const row =
    'w-full flex items-center gap-3 px-4 py-3 text-sm text-slate-700 hover:bg-slate-100 transition text-left';

  const pickSort = (k: SortKey) => {
    if (p.sort?.key === k) p.onSort({ key: k, asc: !p.sort.asc });
    else p.onSort({ key: k, asc: k === 'alpha' || k === 'due' });
  };

  return (
    <div className="fixed inset-0 z-[70] flex items-end sm:items-center justify-center">
      <div className="absolute inset-0 bg-black/40" onClick={p.onClose} />
      <div className="relative w-full sm:w-[340px] bg-white rounded-t-3xl sm:rounded-3xl shadow-2xl pb-[max(0.75rem,env(safe-area-inset-bottom))] sm:pb-3 overflow-hidden max-h-[85vh] overflow-y-auto">
        <div className="flex items-center gap-2 px-4 pt-4 pb-2">
          {view !== 'menu' && (
            <button onClick={() => setView('menu')} className="p-1 rounded-full hover:bg-slate-100">
              <ChevronLeft className="w-5 h-5" />
            </button>
          )}
          <div className="flex-1 font-bold text-slate-800 truncate">
            {view === 'menu' ? `${p.list.icon} ${p.list.name}` : view === 'sort' ? '排序依据' : '更改主题'}
          </div>
          <button onClick={p.onClose} className="p-1 rounded-full hover:bg-slate-100">
            <X className="w-5 h-5 text-slate-500" />
          </button>
        </div>

        {view === 'menu' && (
          <div>
            {!p.list.is_default && (
              <button className={row} onClick={p.onRename}>
                <Pencil className="w-5 h-5 text-slate-500" /> 重命名列表
              </button>
            )}
            <button className={row} onClick={() => setView('sort')}>
              <ArrowUpDown className="w-5 h-5 text-slate-500" /> 排序依据
            </button>
            <button className={row} onClick={p.onShortcut}>
              <Home className="w-5 h-5 text-slate-500" /> 将快捷方式添加到主屏幕
            </button>
            <button className={row} onClick={() => setView('theme')}>
              <Palette className="w-5 h-5 text-slate-500" /> 更改主题
            </button>
            <button className={row} onClick={p.onSend}>
              <Send className="w-5 h-5 text-slate-500" /> 发送副本
            </button>
            <button className={row} onClick={p.onDuplicate}>
              <Copy className="w-5 h-5 text-slate-500" /> 复制列表
            </button>
            {!p.list.is_default && (
              <>
                <button className={row} onClick={p.onShare}>
                  <Share2 className="w-5 h-5 text-slate-500" /> 共享列表
                </button>
                <button className={`${row} text-rose-600`} onClick={p.onDelete}>
                  <Trash2 className="w-5 h-5" /> 删除列表
                </button>
              </>
            )}
          </div>
        )}

        {view === 'sort' && (
          <div>
            {(Object.keys(SORT_LABELS) as SortKey[]).map((k) => {
              const active = p.sort?.key === k;
              return (
                <button
                  key={k}
                  className={`${row} ${active ? 'text-indigo-600 font-semibold' : ''}`}
                  onClick={() => pickSort(k)}
                >
                  <span className="flex-1">{SORT_LABELS[k]}</span>
                  {active && (p.sort!.asc ? <ArrowUp className="w-4 h-4" /> : <ArrowDown className="w-4 h-4" />)}
                </button>
              );
            })}
            <button className={row} onClick={() => p.onSort(null)}>
              恢复默认顺序
            </button>
          </div>
        )}

        {view === 'theme' && (
          <div className="grid grid-cols-4 gap-4 p-4">
            {THEME_OPTIONS.map((o) => (
              <button key={o.key} onClick={() => p.onTheme(o.key)} className="flex flex-col items-center gap-1.5">
                <span
                  className={`w-11 h-11 rounded-full ${o.key} ${
                    p.list.theme_gradient === o.key ? 'ring-2 ring-offset-2 ring-indigo-500' : ''
                  }`}
                />
                <span className="text-[11px] text-slate-600">{o.label}</span>
              </button>
            ))}
          </div>
        )}
      </div>
    </div>
  );
}
