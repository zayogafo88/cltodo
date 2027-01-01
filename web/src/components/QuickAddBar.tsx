import { useRef, useState, type RefObject } from 'react';
import { ArrowUp, Bell, CalendarDays, Repeat, SlidersHorizontal, X } from 'lucide-react';
import { RECURRENCE_LABELS, type RecurrenceRule } from '../types.ts';
import { usePrefs } from '../utils/prefs.ts';
import { formatRecurrenceCompact } from '../utils/recurrence.ts';
import { DateTimePickerModal } from './DateTimePickerModal.tsx';
import { CustomRecurrenceModal } from './CustomRecurrenceModal.tsx';

export interface QuickRemind {
  date: string;
  time: string;
  label: string;
}

const p2 = (n: number) => String(n).padStart(2, '0');
const fmtDate = (d: Date) => `${d.getFullYear()}-${p2(d.getMonth() + 1)}-${p2(d.getDate())}`;
const addDays = (n: number) => {
  const d = new Date();
  d.setDate(d.getDate() + n);
  return d;
};
function nextMonday(): Date {
  const d = new Date();
  const add = ((8 - d.getDay()) % 7) || 7;
  d.setDate(d.getDate() + add);
  return d;
}

function dueLabel(date: string): string {
  if (date === fmtDate(new Date())) return '今天';
  if (date === fmtDate(addDays(1))) return '明天';
  return date.slice(5).replace('-', '月') + '日';
}

type MenuKind = 'due' | 'remind' | 'repeat' | null;

interface Props {
  variant: 'desktop' | 'mobile';
  value: string;
  onChange: (v: string) => void;
  onSubmit: () => void;
  onEscape?: () => void;
  inputRef: RefObject<HTMLInputElement | null>;
  due: string | null;
  setDue: (d: string | null) => void;
  remind: QuickRemind | null;
  setRemind: (r: QuickRemind | null) => void;
  repeat: RecurrenceRule;
  setRepeat: (r: RecurrenceRule) => void;
}

export function QuickAddBar(p: Props) {
  const prefs = usePrefs();
  const [menu, setMenu] = useState<MenuKind>(null);
  const [pos, setPos] = useState<{ left: number; bottom: number }>({ left: 8, bottom: 80 });
  const [dtPickerTab, setDtPickerTab] = useState<'date' | 'time' | null>(null);
  const [customRepeatOpen, setCustomRepeatOpen] = useState(false);
  const hasText = p.value.trim().length > 0;

  function openMenu(kind: Exclude<MenuKind, null>, el: HTMLElement) {
    if (menu === kind) {
      setMenu(null);
      return;
    }
    const r = el.getBoundingClientRect();
    const w = 224;
    setPos({
      left: Math.max(8, Math.min(r.left, window.innerWidth - w - 8)),
      bottom: window.innerHeight - r.top + 6,
    });
    setMenu(kind);
  }

  const refocus = () => window.setTimeout(() => p.inputRef.current?.focus(), 0);
  const close = () => {
    setMenu(null);
    refocus();
  };

  const chipBase =
    'inline-flex items-center gap-1 px-2.5 py-1.5 rounded-full text-xs font-medium shrink-0 whitespace-nowrap transition border';
  const chipCls = (active: boolean) =>
    `${chipBase} ${
      active
        ? 'bg-indigo-50 text-indigo-700 border-indigo-200'
        : 'bg-white text-slate-600 border-slate-200 hover:bg-slate-50'
    }`;

  const mi =
    'w-full text-left px-3 py-2 text-sm text-slate-700 hover:bg-slate-100 rounded-lg transition';

  const todayStr = fmtDate(new Date());
  const tomorrowStr = fmtDate(addDays(1));
  const mondayStr = fmtDate(nextMonday());
  const mdLabel = (s: string, t: string) => `${dueLabel(s)} ${t}`;
  const later = (() => {
    const n = new Date();
    return n.getHours() >= 21 ? { date: tomorrowStr, time: '09:00' } : { date: todayStr, time: '22:00' };
  })();

  const submitRef = useRef(p.onSubmit);
  submitRef.current = p.onSubmit;

  return (
    <div className="w-full min-w-0">
      <div className="flex items-center gap-2.5 w-full min-w-0">
        <span className="w-5 h-5 rounded-full border-2 border-slate-300 shrink-0" />
        <input
          ref={p.inputRef}
          type="text"
          autoFocus={p.variant === 'mobile'}
          placeholder="添加任务"
          value={p.value}
          onChange={(e) => p.onChange(e.target.value)}
          onKeyDown={(e) => {
            if (e.key === 'Escape') p.onEscape?.();
            else if (e.key === 'Enter' && !e.nativeEvent.isComposing) {
              e.preventDefault();
              p.onSubmit();
              p.inputRef.current?.focus();
            }
          }}
          className="flex-1 w-0 min-w-0 bg-transparent text-base sm:text-sm text-slate-800 focus:outline-none"
        />
        <button
          type="button"
          onMouseDown={(e) => e.preventDefault()}
          onClick={() => {
            p.onSubmit();
            p.inputRef.current?.focus();
          }}
          disabled={!hasText}
          title="添加"
          className={`w-9 h-9 rounded-full flex items-center justify-center shrink-0 transition ${
            hasText ? 'bg-indigo-600 text-white hover:bg-indigo-700' : 'bg-slate-100 text-slate-400'
          }`}
        >
          <ArrowUp className="w-5 h-5" />
        </button>
      </div>

      <div className="flex items-center gap-1.5 overflow-x-auto no-scrollbar pt-2.5 mt-2.5 border-t border-slate-100">
        <button
          type="button"
          onMouseDown={(e) => e.preventDefault()}
          onClick={(e) => openMenu('due', e.currentTarget)}
          className={chipCls(Boolean(p.due))}
        >
          <CalendarDays className="w-3.5 h-3.5" />
          {p.due ? dueLabel(p.due) : '截止日期'}
        </button>
        <button
          type="button"
          onMouseDown={(e) => e.preventDefault()}
          onClick={(e) => openMenu('remind', e.currentTarget)}
          className={chipCls(Boolean(p.remind))}
        >
          <Bell className="w-3.5 h-3.5" />
          {p.remind ? p.remind.label : '提醒我'}
        </button>
        <button
          type="button"
          onMouseDown={(e) => e.preventDefault()}
          onClick={(e) => openMenu('repeat', e.currentTarget)}
          className={chipCls(p.repeat !== 'none')}
        >
          <Repeat className="w-3.5 h-3.5" />
          {p.repeat !== 'none' ? formatRecurrenceCompact(p.repeat, prefs.startOfWeek) : '重复'}
        </button>
      </div>

      {menu && (
        <>
          <div className="fixed inset-0 z-[60]" onClick={close} />
          <div
            style={{ left: pos.left, bottom: pos.bottom }}
            className="fixed z-[61] w-56 rounded-2xl bg-white border border-slate-200 shadow-2xl p-1.5"
          >
            {menu === 'due' && (
              <>
                <button className={mi} onClick={() => { p.setDue(todayStr); close(); }}>今天</button>
                <button className={mi} onClick={() => { p.setDue(tomorrowStr); close(); }}>明天</button>
                <button className={mi} onClick={() => { p.setDue(mondayStr); close(); }}>下周一</button>
                <button
                  className={mi}
                  onClick={() => {
                    setMenu(null);
                    setDtPickerTab('date');
                  }}
                >
                  选择日期与时间...
                </button>
                {p.due && (
                  <button className={`${mi} text-rose-500 flex items-center gap-1.5`} onClick={() => { p.setDue(null); close(); }}>
                    <X className="w-3.5 h-3.5" /> 清除
                  </button>
                )}
              </>
            )}
            {menu === 'remind' && (
              <>
                <button
                  className={mi}
                  onClick={() => {
                    const d = new Date(Date.now() + 3600_000);
                    p.setRemind({ date: fmtDate(d), time: `${p2(d.getHours())}:${p2(d.getMinutes())}`, label: '1小时后' });
                    close();
                  }}
                >
                  1小时后
                </button>
                <button
                  className={mi}
                  onClick={() => {
                    p.setRemind({ ...later, label: mdLabel(later.date, later.time) });
                    close();
                  }}
                >
                  今日晚些时候 <span className="text-slate-400">{later.time}</span>
                </button>
                <button className={mi} onClick={() => { p.setRemind({ date: tomorrowStr, time: '09:00', label: '明天 09:00' }); close(); }}>
                  明天 <span className="text-slate-400">09:00</span>
                </button>
                <button className={mi} onClick={() => { p.setRemind({ date: mondayStr, time: '09:00', label: '下周一 09:00' }); close(); }}>
                  下周一 <span className="text-slate-400">09:00</span>
                </button>
                <button
                  className={mi}
                  onClick={() => {
                    setMenu(null);
                    setDtPickerTab('time');
                  }}
                >
                  选择日期和时间...
                </button>
                {p.remind && (
                  <button className={`${mi} text-rose-500 flex items-center gap-1.5`} onClick={() => { p.setRemind(null); close(); }}>
                    <X className="w-3.5 h-3.5" /> 清除
                  </button>
                )}
              </>
            )}
            {menu === 'repeat' && (
              <>
                {(['daily', 'weekdays', 'weekly', 'monthly', 'yearly'] as const).map((r) => (
                  <button
                    key={r}
                    className={`${mi} ${p.repeat === r ? 'font-semibold text-indigo-600' : ''}`}
                    onClick={() => { p.setRepeat(r); close(); }}
                  >
                    {RECURRENCE_LABELS[r]}
                  </button>
                ))}
                <button
                  className={`${mi} flex items-center gap-1.5 ${p.repeat.startsWith('custom:') ? 'font-semibold text-indigo-600' : ''}`}
                  onClick={() => {
                    setMenu(null);
                    setCustomRepeatOpen(true);
                  }}
                >
                  <SlidersHorizontal className="w-3.5 h-3.5" /> 自定义
                </button>
                {p.repeat !== 'none' && (
                  <button className={`${mi} text-rose-500 flex items-center gap-1.5`} onClick={() => { p.setRepeat('none'); close(); }}>
                    <X className="w-3.5 h-3.5" /> 清除
                  </button>
                )}
              </>
            )}
          </div>
        </>
      )}

      {dtPickerTab && (
        <DateTimePickerModal
          initialDate={p.remind?.date ?? p.due ?? todayStr}
          initialTime={p.remind?.time ?? null}
          initialTab={dtPickerTab}
          onClose={() => {
            setDtPickerTab(null);
            refocus();
          }}
          onSave={(date, time) => {
            p.setDue(date);
            if (time) {
              p.setRemind({ date, time, label: mdLabel(date, time) });
            } else {
              p.setRemind(null);
            }
            setDtPickerTab(null);
            refocus();
          }}
        />
      )}

      {customRepeatOpen && (
        <CustomRecurrenceModal
          initialRule={p.repeat}
          baseDate={p.remind?.date ?? p.due ?? todayStr}
          onClose={() => {
            setCustomRepeatOpen(false);
            refocus();
          }}
          onConfirm={(rule) => {
            p.setRepeat(rule);
            setCustomRepeatOpen(false);
            refocus();
          }}
        />
      )}
    </div>
  );
}
