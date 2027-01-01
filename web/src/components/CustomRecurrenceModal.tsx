import { useMemo, useState } from 'react';
import type { RecurrenceRule } from '../types.ts';
import { usePrefs, weekStartDay } from '../utils/prefs.ts';
import {
  buildCustomRecurrenceRule,
  parseCustomRecurrence,
  type CustomRecurrenceUnit,
} from '../utils/recurrence.ts';

interface Props {
  initialRule: RecurrenceRule;
  baseDate?: string | null;
  onClose: () => void;
  onConfirm: (rule: RecurrenceRule) => void;
}

const ISO_DAY_LABELS: Array<{ iso: number; label: string }> = [
  { iso: 1, label: '周一' },
  { iso: 2, label: '周二' },
  { iso: 3, label: '周三' },
  { iso: 4, label: '周四' },
  { iso: 5, label: '周五' },
  { iso: 6, label: '周六' },
  { iso: 7, label: '周日' },
];

function defaultIsoDay(baseDate?: string | null): number {
  const dt = baseDate && /^\d{4}-\d{2}-\d{2}$/.test(baseDate) ? new Date(`${baseDate}T12:00:00Z`) : new Date();
  const jsDay = Number.isNaN(dt.getTime()) ? new Date().getDay() : dt.getUTCDay();
  return jsDay === 0 ? 7 : jsDay;
}

export function CustomRecurrenceModal({ initialRule, baseDate, onClose, onConfirm }: Props) {
  const prefs = usePrefs();
  const parsed = useMemo(() => parseCustomRecurrence(initialRule), [initialRule]);

  const initialUnit: CustomRecurrenceUnit = parsed
    ? parsed.unit
    : initialRule === 'daily'
      ? 'days'
      : initialRule === 'monthly'
        ? 'months'
        : initialRule === 'yearly'
          ? 'years'
          : 'weeks';

  const [intervalText, setIntervalText] = useState<string>(String(parsed?.interval ?? 1));
  const [unit, setUnit] = useState<CustomRecurrenceUnit>(initialUnit);
  const [selectedDays, setSelectedDays] = useState<number[]>(
    parsed && parsed.unit === 'weeks' && parsed.days.length > 0 ? parsed.days : [defaultIsoDay(baseDate)]
  );

  const orderedDays = useMemo(() => {
    const jsStart = weekStartDay(prefs.startOfWeek);
    const isoStart = jsStart === 0 ? 7 : jsStart;
    return [...ISO_DAY_LABELS].sort(
      (a, b) => ((a.iso - isoStart + 7) % 7) - ((b.iso - isoStart + 7) % 7)
    );
  }, [prefs.startOfWeek]);

  const toggleDay = (iso: number) => {
    setSelectedDays((prev) => {
      if (prev.includes(iso)) {
        return prev.length > 1 ? prev.filter((d) => d !== iso) : prev;
      }
      return [...prev, iso].sort((a, b) => a - b);
    });
  };

  const handleConfirm = () => {
    const num = Math.max(1, Math.min(999, parseInt(intervalText, 10) || 1));
    onConfirm(buildCustomRecurrenceRule(num, unit, unit === 'weeks' ? selectedDays : []));
  };

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4 backdrop-blur-[2px]"
      onClick={onClose}
    >
      <div
        className="w-full max-w-[320px] rounded-2xl bg-white dark:bg-[#2a2a2d] text-slate-900 dark:text-slate-100 shadow-2xl border border-slate-200 dark:border-slate-700 p-5 space-y-5"
        onClick={(e) => e.stopPropagation()}
      >
        <div className="text-lg font-bold">重复周期...</div>

        <div className="flex items-center gap-3">
          <input
            type="number"
            min={1}
            max={999}
            value={intervalText}
            onChange={(e) => setIntervalText(e.target.value.replace(/[^\d]/g, '').slice(0, 3))}
            className="w-16 border-b-2 border-indigo-500 bg-transparent pb-1 text-center text-lg font-semibold outline-none"
          />
          <select
            value={unit}
            onChange={(e) => setUnit(e.target.value as CustomRecurrenceUnit)}
            className="rounded-lg border border-slate-200 dark:border-slate-600 bg-slate-50 dark:bg-[#38383d] px-3 py-2 text-sm font-medium outline-none focus:border-indigo-500"
          >
            <option value="days">天</option>
            <option value="weeks">周</option>
            <option value="months">月</option>
            <option value="years">年</option>
          </select>
        </div>

        {unit === 'weeks' && (
          <div className="grid grid-cols-4 gap-2.5 pt-1">
            {orderedDays.map(({ iso, label }) => {
              const active = selectedDays.includes(iso);
              return (
                <button
                  key={iso}
                  type="button"
                  onClick={() => toggleDay(iso)}
                  className={`flex h-11 w-11 items-center justify-center rounded-full text-xs font-semibold border transition ${
                    active
                      ? 'bg-indigo-600 text-white border-indigo-600 dark:bg-slate-100 dark:text-slate-900 dark:border-slate-100'
                      : 'border-slate-300 dark:border-slate-500 text-slate-600 dark:text-slate-300 hover:border-indigo-400'
                  }`}
                >
                  {label}
                </button>
              );
            })}
          </div>
        )}

        <div className="flex items-center justify-end gap-2 pt-2">
          <button
            type="button"
            onClick={onClose}
            className="rounded-lg px-4 py-1.5 text-sm font-medium text-slate-600 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-700"
          >
            取消
          </button>
          <button
            type="button"
            onClick={handleConfirm}
            className="rounded-lg bg-indigo-600 px-4 py-1.5 text-sm font-semibold text-white hover:bg-indigo-700"
          >
            完成
          </button>
        </div>
      </div>
    </div>
  );
}
