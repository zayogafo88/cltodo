import { localTodayString, type RecurrenceRule } from '../types.ts';

function formatUtcDate(d: Date): string {
  const y = d.getUTCFullYear();
  const m = String(d.getUTCMonth() + 1).padStart(2, '0');
  const day = String(d.getUTCDate()).padStart(2, '0');
  return `${y}-${m}-${day}`;
}

export function computeNextDueDate(currentDateStr: string | null, rule: RecurrenceRule): string | null {
  if (rule === 'none') return null;

  const baseStr = currentDateStr && /^\d{4}-\d{2}-\d{2}$/.test(currentDateStr) ? currentDateStr : localTodayString();
  const base = new Date(`${baseStr}T12:00:00Z`);
  if (Number.isNaN(base.getTime())) {
    return computeNextDueDate(localTodayString(), rule);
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

  return formatUtcDate(next);
}

export function generateUuid(): string {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return crypto.randomUUID();
  }
  return 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, (ch) => {
    const r = (Math.random() * 16) | 0;
    const v = ch === 'x' ? r : (r & 0x3) | 0x8;
    return v.toString(16);
  });
}
