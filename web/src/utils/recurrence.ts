import { localTodayString, type RecurrenceRule, type TaskItem } from '../types.ts';
import type { StartOfWeek } from './prefs.ts';
import { weekStartDay } from './prefs.ts';

function formatUtcDate(d: Date): string {
  const y = d.getUTCFullYear();
  const m = String(d.getUTCMonth() + 1).padStart(2, '0');
  const day = String(d.getUTCDate()).padStart(2, '0');
  return `${y}-${m}-${day}`;
}

export type CustomRecurrenceUnit = 'days' | 'weeks' | 'months' | 'years';

export interface ParsedCustomRecurrence {
  interval: number;
  unit: CustomRecurrenceUnit;
  /** ISO weekdays 1=Mon .. 7=Sun */
  days: number[];
}

const CUSTOM_RULE_RE = /^custom:(\d{1,3}):(days|weeks|months|years)(?::([1-7](?:,[1-7])*))?$/;

export function parseCustomRecurrence(rule: string): ParsedCustomRecurrence | null {
  const m = CUSTOM_RULE_RE.exec(rule);
  if (!m) return null;
  const interval = Math.max(1, Math.min(999, Number(m[1])));
  const unit = m[2] as CustomRecurrenceUnit;
  const days =
    unit === 'weeks' && m[3]
      ? Array.from(new Set(m[3].split(',').map(Number).filter((d) => d >= 1 && d <= 7))).sort((a, b) => a - b)
      : [];
  return { interval, unit, days };
}

export function buildCustomRecurrenceRule(
  interval: number,
  unit: CustomRecurrenceUnit,
  days: number[] = []
): RecurrenceRule {
  const clamped = Math.max(1, Math.min(999, Math.round(interval) || 1));
  if (unit === 'weeks') {
    const cleanDays = Array.from(new Set(days.filter((d) => d >= 1 && d <= 7))).sort((a, b) => a - b);
    if (cleanDays.length > 0) {
      return `custom:${clamped}:weeks:${cleanDays.join(',')}`;
    }
  }
  return `custom:${clamped}:${unit}`;
}

const ISO_WEEKDAY_FULL: Record<number, string> = {
  1: '星期一',
  2: '星期二',
  3: '星期三',
  4: '星期四',
  5: '星期五',
  6: '星期六',
  7: '星期日',
};

const ISO_WEEKDAY_SHORT: Record<number, string> = {
  1: '周一',
  2: '周二',
  3: '周三',
  4: '周四',
  5: '周五',
  6: '周六',
  7: '周日',
};

export function orderIsoDaysByWeekStart(isoDays: number[], startOfWeek: StartOfWeek = 'system'): number[] {
  const jsStart = weekStartDay(startOfWeek); // 0=Sun..6=Sat
  const isoStart = jsStart === 0 ? 7 : jsStart; // 1=Mon..7=Sun
  return [...isoDays].sort((a, b) => ((a - isoStart + 7) % 7) - ((b - isoStart + 7) % 7));
}

export function formatRecurrenceParts(
  rule: RecurrenceRule | string,
  startOfWeek: StartOfWeek = 'system'
): { title: string; subtitle: string | null } {
  switch (rule) {
    case 'none':
    case '':
      return { title: '不重复', subtitle: null };
    case 'daily':
      return { title: '每 1 天', subtitle: null };
    case 'weekdays':
      return { title: '工作日', subtitle: null };
    case 'weekly':
      return { title: '每 1 周', subtitle: null };
    case 'monthly':
      return { title: '每 1 个月', subtitle: null };
    case 'yearly':
      return { title: '每 1 年', subtitle: null };
  }
  const parsed = parseCustomRecurrence(rule);
  if (!parsed) return { title: '不重复', subtitle: null };
  const unitLabel =
    parsed.unit === 'days'
      ? '天'
      : parsed.unit === 'weeks'
        ? '周'
        : parsed.unit === 'months'
          ? '个月'
          : '年';
  const title = `每 ${parsed.interval} ${unitLabel}`;
  if (parsed.unit === 'weeks' && parsed.days.length > 0) {
    const ordered = orderIsoDaysByWeekStart(parsed.days, startOfWeek);
    return { title, subtitle: ordered.map((d) => ISO_WEEKDAY_FULL[d]).join(', ') };
  }
  return { title, subtitle: null };
}

export function formatRecurrenceCompact(rule: RecurrenceRule | string, startOfWeek: StartOfWeek = 'system'): string {
  if (!rule || rule === 'none') return '不重复';
  const parsed = parseCustomRecurrence(rule);
  if (parsed && parsed.unit === 'weeks' && parsed.days.length > 0) {
    const ordered = orderIsoDaysByWeekStart(parsed.days, startOfWeek);
    const daysText = ordered.map((d) => ISO_WEEKDAY_SHORT[d]).join('、');
    return `每${parsed.interval}周 (${daysText})`;
  }
  return formatRecurrenceParts(rule, startOfWeek).title;
}

function addMonthsClamped(date: Date, months: number): void {
  const originalDay = date.getUTCDate();
  date.setUTCDate(1);
  date.setUTCMonth(date.getUTCMonth() + months);
  const lastDayOfMonth = new Date(Date.UTC(date.getUTCFullYear(), date.getUTCMonth() + 1, 0)).getUTCDate();
  date.setUTCDate(Math.min(originalDay, lastDayOfMonth));
}

export function computeNextDueDate(currentDateStr: string | null, rule: RecurrenceRule | string): string | null {
  if (!rule || rule === 'none') return null;

  const baseStr = currentDateStr && /^\d{4}-\d{2}-\d{2}$/.test(currentDateStr) ? currentDateStr : localTodayString();
  const base = new Date(`${baseStr}T12:00:00Z`);
  if (Number.isNaN(base.getTime())) {
    return computeNextDueDate(localTodayString(), rule);
  }

  const next = new Date(base.getTime());
  switch (rule) {
    case 'daily':
      next.setUTCDate(next.getUTCDate() + 1);
      return formatUtcDate(next);
    case 'weekdays': {
      do {
        next.setUTCDate(next.getUTCDate() + 1);
      } while (next.getUTCDay() === 0 || next.getUTCDay() === 6);
      return formatUtcDate(next);
    }
    case 'weekly':
      next.setUTCDate(next.getUTCDate() + 7);
      return formatUtcDate(next);
    case 'monthly':
      addMonthsClamped(next, 1);
      return formatUtcDate(next);
    case 'yearly':
      addMonthsClamped(next, 12);
      return formatUtcDate(next);
  }

  const parsed = parseCustomRecurrence(rule);
  if (!parsed) return null;

  if (parsed.unit === 'days') {
    next.setUTCDate(next.getUTCDate() + parsed.interval);
    return formatUtcDate(next);
  }
  if (parsed.unit === 'months') {
    addMonthsClamped(next, parsed.interval);
    return formatUtcDate(next);
  }
  if (parsed.unit === 'years') {
    addMonthsClamped(next, parsed.interval * 12);
    return formatUtcDate(next);
  }
  if (parsed.unit === 'weeks') {
    if (parsed.days.length === 0) {
      next.setUTCDate(next.getUTCDate() + parsed.interval * 7);
      return formatUtcDate(next);
    }
    const jsDay = next.getUTCDay();
    const baseIso = jsDay === 0 ? 7 : jsDay;
    const laterInSameWeek = parsed.days.find((d) => d > baseIso);
    if (laterInSameWeek !== undefined) {
      next.setUTCDate(next.getUTCDate() + (laterInSameWeek - baseIso));
    } else {
      const mondayOffset = baseIso - 1;
      next.setUTCDate(next.getUTCDate() - mondayOffset + parsed.interval * 7 + (parsed.days[0] - 1));
    }
    return formatUtcDate(next);
  }

  return null;
}

/**
 * Only the latest occurrence in a recurring series may spawn the next occurrence.
 * If an older occurrence is unchecked and re-completed (while a later date or the
 * nextDueDate occurrence already exists), do NOT spawn a duplicate.
 */
export function shouldSpawnNextRecurrence(
  task: Pick<TaskItem, 'id' | 'list_id' | 'title' | 'recurrence_rule' | 'due_date'>,
  allTasks: ReadonlyArray<Pick<TaskItem, 'id' | 'list_id' | 'title' | 'recurrence_rule' | 'due_date' | 'is_completed'>>,
  nextDueDate: string | null
): boolean {
  if (!nextDueDate || !task.recurrence_rule || task.recurrence_rule === 'none') return false;
  const hasLaterSibling = allTasks.some((other) => {
    if (other.id === task.id) return false;
    if (other.list_id !== task.list_id) return false;
    if (other.title !== task.title) return false;
    if (other.recurrence_rule !== task.recurrence_rule) return false;
    if (other.due_date === nextDueDate) return true;
    if (task.due_date && other.due_date && other.due_date > task.due_date) return true;
    if (!task.due_date && !other.is_completed && Boolean(other.due_date)) return true;
    return false;
  });
  return !hasLaterSibling;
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
