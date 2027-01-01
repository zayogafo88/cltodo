import { useMemo, useState } from 'react';
import { ChevronLeft, ChevronRight } from 'lucide-react';
import { localTodayString } from '../types.ts';
import { orderedWeekdayHeaders, usePrefs, weekStartDay } from '../utils/prefs.ts';

interface Props {
  initialDate: string | null;
  initialTime: string | null;
  initialTab?: 'date' | 'time';
  onClose: () => void;
  onSave: (date: string, time: string | null) => void;
}

const WEEKDAY_CN = ['周日', '周一', '周二', '周三', '周四', '周五', '周六'];

function parseDateParts(iso: string | null): { y: number; m: number; d: number } {
  const src = iso && /^\d{4}-\d{2}-\d{2}$/.test(iso) ? iso : localTodayString();
  const [y, m, d] = src.split('-').map(Number);
  return { y, m, d };
}

function toIsoDate(y: number, m: number, d: number): string {
  return `${y}-${String(m).padStart(2, '0')}-${String(d).padStart(2, '0')}`;
}

export function DateTimePickerModal({
  initialDate,
  initialTime,
  initialTab = 'date',
  onClose,
  onSave,
}: Props) {
  const prefs = usePrefs();
  const init = parseDateParts(initialDate);
  const [tab, setTab] = useState<'date' | 'time'>(initialTab);
  const [selectedDate, setSelectedDate] = useState<string>(toIsoDate(init.y, init.m, init.d));
  const [viewYear, setViewYear] = useState<number>(init.y);
  const [viewMonth, setViewMonth] = useState<number>(init.m); // 1..12

  const initTimeParts = initialTime && /^\d{2}:\d{2}$/.test(initialTime) ? initialTime.split(':').map(Number) : null;
  const [timeEnabled, setTimeEnabled] = useState<boolean>(Boolean(initTimeParts) || initialTab === 'time');
  const [hour, setHour] = useState<number>(initTimeParts ? initTimeParts[0] : 9);
  const [minute, setMinute] = useState<number>(initTimeParts ? initTimeParts[1] : 0);

  const selectedObj = useMemo(() => {
    const p = parseDateParts(selectedDate);
    return new Date(p.y, p.m - 1, p.d);
  }, [selectedDate]);

  const weekdayHeaders = useMemo(() => orderedWeekdayHeaders(prefs.startOfWeek), [prefs.startOfWeek]);

  const cells = useMemo(() => {
    const first = new Date(viewYear, viewMonth - 1, 1);
    const daysInMonth = new Date(viewYear, viewMonth, 0).getDate();
    const startOffset = (first.getDay() - weekStartDay(prefs.startOfWeek) + 7) % 7;
    const out: Array<number | null> = [];
    for (let i = 0; i < startOffset; i++) out.push(null);
    for (let d = 1; d <= daysInMonth; d++) out.push(d);
    while (out.length % 7 !== 0) out.push(null);
    return out;
  }, [viewYear, viewMonth, prefs.startOfWeek]);

  const shiftMonth = (delta: number) => {
    const dt = new Date(viewYear, viewMonth - 1 + delta, 1);
    setViewYear(dt.getFullYear());
    setViewMonth(dt.getMonth() + 1);
  };

  const formattedTime = `${String(hour).padStart(2, '0')}:${String(minute).padStart(2, '0')}`;

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4 backdrop-blur-[2px]"
      onClick={onClose}
    >
      <div
        className="w-full max-w-[340px] overflow-hidden rounded-2xl bg-white text-slate-900 shadow-2xl border border-slate-200 dark:bg-[#2a2a2d] dark:text-slate-100 dark:border-slate-700"
        onClick={(e) => e.stopPropagation()}
      >
        {/* Top Tabs: 日期 | 时间 */}
        <div className="grid grid-cols-2 border-b border-slate-200 dark:border-slate-700 bg-slate-50 dark:bg-[#323236]">
          <button
            type="button"
            onClick={() => setTab('date')}
            className={`py-3 text-sm font-semibold transition border-b-2 ${
              tab === 'date'
                ? 'border-indigo-600 text-indigo-600 dark:border-white dark:text-white'
                : 'border-transparent text-slate-500 dark:text-slate-400 hover:text-slate-700 dark:hover:text-slate-200'
            }`}
          >
            日期
          </button>
          <button
            type="button"
            onClick={() => {
              setTab('time');
              setTimeEnabled(true);
            }}
            className={`py-3 text-sm font-semibold transition border-b-2 ${
              tab === 'time'
                ? 'border-indigo-600 text-indigo-600 dark:border-white dark:text-white'
                : 'border-transparent text-slate-500 dark:text-slate-400 hover:text-slate-700 dark:hover:text-slate-200'
            }`}
          >
            时间{timeEnabled ? ` (${formattedTime})` : ''}
          </button>
        </div>

        {/* Summary Header */}
        <div className="px-5 py-3.5 bg-indigo-600 text-white dark:bg-[#3b3b40]">
          <div className="text-xs opacity-80">{selectedObj.getFullYear()}年</div>
          <div className="mt-0.5 flex items-baseline justify-between gap-2">
            <div className="text-2xl font-bold tracking-tight">
              {selectedObj.getMonth() + 1}月{selectedObj.getDate()}日{WEEKDAY_CN[selectedObj.getDay()]}
            </div>
            {timeEnabled && <div className="text-base font-semibold opacity-95">{formattedTime}</div>}
          </div>
        </div>

        {tab === 'date' ? (
          <div className="p-4">
            <div className="mb-3 flex items-center justify-between">
              <button
                type="button"
                onClick={() => shiftMonth(-1)}
                className="rounded-lg p-1.5 hover:bg-slate-100 dark:hover:bg-slate-700"
                aria-label="上个月"
              >
                <ChevronLeft className="h-4 w-4" />
              </button>
              <div className="text-sm font-semibold">
                {viewYear}年{viewMonth}月
              </div>
              <button
                type="button"
                onClick={() => shiftMonth(1)}
                className="rounded-lg p-1.5 hover:bg-slate-100 dark:hover:bg-slate-700"
                aria-label="下个月"
              >
                <ChevronRight className="h-4 w-4" />
              </button>
            </div>

            <div className="grid grid-cols-7 gap-1 text-center text-xs text-slate-400 mb-1.5">
              {weekdayHeaders.map((w) => (
                <div key={w} className="py-1 font-medium">
                  {w}
                </div>
              ))}
            </div>

            <div className="grid grid-cols-7 gap-1 text-center">
              {cells.map((day, idx) => {
                if (day === null) return <div key={idx} className="h-9" />;
                const iso = toIsoDate(viewYear, viewMonth, day);
                const isSelected = iso === selectedDate;
                const isToday = iso === localTodayString();
                return (
                  <button
                    key={iso}
                    type="button"
                    onClick={() => setSelectedDate(iso)}
                    className={`mx-auto flex h-9 w-9 items-center justify-center rounded-full text-sm font-medium transition ${
                      isSelected
                        ? 'bg-indigo-600 text-white dark:bg-slate-100 dark:text-slate-900 font-bold shadow-sm'
                        : isToday
                          ? 'text-indigo-600 dark:text-indigo-300 font-bold ring-1 ring-indigo-400/60'
                          : 'hover:bg-slate-100 dark:hover:bg-slate-700'
                    }`}
                  >
                    {day}
                  </button>
                );
              })}
            </div>
          </div>
        ) : (
          <div className="p-4 space-y-4">
            <div className="flex items-center justify-center gap-3">
              <div className="flex flex-col items-center">
                <label className="text-[11px] text-slate-400 mb-1">小时</label>
                <select
                  value={hour}
                  onChange={(e) => {
                    setHour(Number(e.target.value));
                    setTimeEnabled(true);
                  }}
                  className="rounded-xl border border-slate-200 dark:border-slate-600 bg-slate-50 dark:bg-[#35353a] px-4 py-2.5 text-xl font-bold outline-none focus:border-indigo-500"
                >
                  {Array.from({ length: 24 }, (_, h) => (
                    <option key={h} value={h}>
                      {String(h).padStart(2, '0')}
                    </option>
                  ))}
                </select>
              </div>
              <span className="mt-5 text-2xl font-bold text-slate-400">:</span>
              <div className="flex flex-col items-center">
                <label className="text-[11px] text-slate-400 mb-1">分钟</label>
                <select
                  value={minute}
                  onChange={(e) => {
                    setMinute(Number(e.target.value));
                    setTimeEnabled(true);
                  }}
                  className="rounded-xl border border-slate-200 dark:border-slate-600 bg-slate-50 dark:bg-[#35353a] px-4 py-2.5 text-xl font-bold outline-none focus:border-indigo-500"
                >
                  {Array.from({ length: 60 }, (_, m) => (
                    <option key={m} value={m}>
                      {String(m).padStart(2, '0')}
                    </option>
                  ))}
                </select>
              </div>
            </div>

            <div className="flex flex-wrap justify-center gap-1.5">
              {[
                ['09:00', 9, 0],
                ['12:00', 12, 0],
                ['15:00', 15, 0],
                ['18:00', 18, 0],
                ['21:00', 21, 0],
              ].map(([label, h, m]) => (
                <button
                  key={label as string}
                  type="button"
                  onClick={() => {
                    setHour(h as number);
                    setMinute(m as number);
                    setTimeEnabled(true);
                  }}
                  className={`rounded-full px-2.5 py-1 text-xs font-medium border transition ${
                    timeEnabled && hour === h && minute === m
                      ? 'bg-indigo-600 text-white border-indigo-600'
                      : 'border-slate-200 dark:border-slate-600 hover:bg-slate-100 dark:hover:bg-slate-700'
                  }`}
                >
                  {label as string}
                </button>
              ))}
            </div>

            {timeEnabled && (
              <div className="text-center">
                <button
                  type="button"
                  onClick={() => setTimeEnabled(false)}
                  className="text-xs text-slate-400 hover:text-rose-500 underline"
                >
                  清除时间（仅保留日期）
                </button>
              </div>
            )}
          </div>
        )}

        {/* Footer */}
        <div className="flex items-center justify-end gap-2 px-4 py-3 border-t border-slate-100 dark:border-slate-700/80">
          <button
            type="button"
            onClick={onClose}
            className="rounded-lg px-4 py-1.5 text-sm font-medium text-slate-600 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-700"
          >
            取消
          </button>
          <button
            type="button"
            onClick={() => onSave(selectedDate, timeEnabled ? formattedTime : null)}
            className="rounded-lg bg-indigo-600 px-4 py-1.5 text-sm font-semibold text-white hover:bg-indigo-700"
          >
            保存
          </button>
        </div>
      </div>
    </div>
  );
}
