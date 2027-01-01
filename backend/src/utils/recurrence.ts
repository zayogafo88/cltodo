import type { RecurrenceRule } from '../types.ts';

export function todayDateString(now = new Date()): string {
  const y = now.getUTCFullYear();
  const m = String(now.getUTCMonth() + 1).padStart(2, '0');
  const d = String(now.getUTCDate()).padStart(2, '0');
  return `${y}-${m}-${d}`;
}

const CUSTOM_RULE_RE = /^custom:(\d{1,3}):(days|weeks|months|years)(?::([1-7](?:,[1-7])*))?$/;

function addMonthsClamped(date: Date, months: number): void {
  const originalDay = date.getUTCDate();
  date.setUTCDate(1);
  date.setUTCMonth(date.getUTCMonth() + months);
  const lastDayOfMonth = new Date(Date.UTC(date.getUTCFullYear(), date.getUTCMonth() + 1, 0)).getUTCDate();
  date.setUTCDate(Math.min(originalDay, lastDayOfMonth));
}

export function computeNextDueDate(currentDateStr: string | null, rule: RecurrenceRule | string): string | null {
  if (!rule || rule === 'none') return null;

  const base = currentDateStr ? new Date(`${currentDateStr}T12:00:00Z`) : new Date();
  if (Number.isNaN(base.getTime())) {
    return computeNextDueDate(todayDateString(), rule);
  }

  const next = new Date(base.getTime());
  switch (rule) {
    case 'daily':
      next.setUTCDate(next.getUTCDate() + 1);
      return todayDateString(next);
    case 'weekdays': {
      do {
        next.setUTCDate(next.getUTCDate() + 1);
      } while (next.getUTCDay() === 0 || next.getUTCDay() === 6);
      return todayDateString(next);
    }
    case 'weekly':
      next.setUTCDate(next.getUTCDate() + 7);
      return todayDateString(next);
    case 'monthly':
      addMonthsClamped(next, 1);
      return todayDateString(next);
    case 'yearly':
      addMonthsClamped(next, 12);
      return todayDateString(next);
  }

  const m = CUSTOM_RULE_RE.exec(rule);
  if (!m) return null;
  const interval = Math.max(1, Math.min(999, Number(m[1])));
  const unit = m[2];
  const daysRaw = m[3];

  if (unit === 'days') {
    next.setUTCDate(next.getUTCDate() + interval);
    return todayDateString(next);
  }
  if (unit === 'months') {
    addMonthsClamped(next, interval);
    return todayDateString(next);
  }
  if (unit === 'years') {
    addMonthsClamped(next, interval * 12);
    return todayDateString(next);
  }
  if (unit === 'weeks') {
    if (!daysRaw) {
      next.setUTCDate(next.getUTCDate() + interval * 7);
      return todayDateString(next);
    }
    const days = Array.from(new Set(daysRaw.split(',').map(Number).filter((d) => d >= 1 && d <= 7))).sort(
      (a, b) => a - b
    );
    if (days.length === 0) {
      next.setUTCDate(next.getUTCDate() + interval * 7);
      return todayDateString(next);
    }
    // ISO weekday: Mon=1 .. Sun=7
    const jsDay = next.getUTCDay();
    const baseIso = jsDay === 0 ? 7 : jsDay;
    const laterInSameWeek = days.find((d) => d > baseIso);
    if (laterInSameWeek !== undefined) {
      next.setUTCDate(next.getUTCDate() + (laterInSameWeek - baseIso));
    } else {
      // Jump to Monday of base week, add interval weeks, then offset to first selected weekday
      const mondayOffset = baseIso - 1;
      next.setUTCDate(next.getUTCDate() - mondayOffset + interval * 7 + (days[0] - 1));
    }
    return todayDateString(next);
  }

  return null;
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
