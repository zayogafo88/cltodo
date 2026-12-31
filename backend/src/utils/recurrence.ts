import type { RecurrenceRule } from '../types.ts';

export function todayDateString(now = new Date()): string {
  const y = now.getUTCFullYear();
  const m = String(now.getUTCMonth() + 1).padStart(2, '0');
  const d = String(now.getUTCDate()).padStart(2, '0');
  return `${y}-${m}-${d}`;
}

export function computeNextDueDate(currentDateStr: string | null, rule: RecurrenceRule): string | null {
  if (rule === 'none') return null;

  const base = currentDateStr ? new Date(`${currentDateStr}T12:00:00Z`) : new Date();
  if (Number.isNaN(base.getTime())) {
    return computeNextDueDate(todayDateString(), rule);
  }

  const next = new Date(base.getTime());
  switch (rule) {
    case 'daily':
      next.setUTCDate(next.getUTCDate() + 1);
      break;
    case 'weekdays': {
      do {
        next.setUTCDate(next.getUTCDate() + 1);
      } while (next.getUTCDay() === 0 || next.getUTCDay() === 6);
      break;
    }
    case 'weekly':
      next.setUTCDate(next.getUTCDate() + 7);
      break;
    case 'monthly': {
      const originalDay = next.getUTCDate();
      next.setUTCDate(1);
      next.setUTCMonth(next.getUTCMonth() + 1);
      const lastDayOfMonth = new Date(Date.UTC(next.getUTCFullYear(), next.getUTCMonth() + 1, 0)).getUTCDate();
      next.setUTCDate(Math.min(originalDay, lastDayOfMonth));
      break;
    }
  }

  return todayDateString(next);
}

export function computeReminderAt(
  dueDate: string | null,
  dueTime: string | null,
  tzOffsetMinutes?: number
): number | null {
  if (!dueDate || !dueTime) return null;
  if (!/^\d{4}-\d{2}-\d{2}$/.test(dueDate) || !/^\d{2}:\d{2}$/.test(dueTime)) return null;
  const parsedUtc = Date.parse(`${dueDate}T${dueTime}:00Z`);
  if (Number.isNaN(parsedUtc)) return null;
  // JS getTimezoneOffset() returns minutes to add to local time to get UTC (e.g. UTC+8 -> -480)
  return Number.isFinite(tzOffsetMinutes) ? parsedUtc + Number(tzOffsetMinutes) * 60_000 : parsedUtc;
}
