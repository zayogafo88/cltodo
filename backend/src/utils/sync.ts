import type { RecurrenceRule } from '../types.ts';

const STANDARD_RECURRENCE = new Set<string>(['none', 'daily', 'weekdays', 'weekly', 'monthly', 'yearly']);
const CUSTOM_RECURRENCE_RE = /^custom:(\d{1,3}):(days|weeks|months|years)(?::([1-7](?:,[1-7])*))?$/;

export function normalizeRecurrenceRule(rule: unknown): RecurrenceRule {
  if (typeof rule !== 'string') return 'none';
  const trimmed = rule.trim();
  if (STANDARD_RECURRENCE.has(trimmed)) {
    return trimmed as RecurrenceRule;
  }
  const m = CUSTOM_RECURRENCE_RE.exec(trimmed);
  if (m) {
    const interval = Math.max(1, Math.min(999, Number(m[1])));
    const unit = m[2];
    const daysRaw = m[3];
    if (unit === 'weeks' && daysRaw) {
      const uniqueDays = Array.from(new Set(daysRaw.split(',').map(Number).filter((d) => d >= 1 && d <= 7))).sort(
        (a, b) => a - b
      );
      if (uniqueDays.length > 0) {
        return `custom:${interval}:weeks:${uniqueDays.join(',')}` as RecurrenceRule;
      }
    }
    return `custom:${interval}:${unit}` as RecurrenceRule;
  }
  return 'none';
}

export function clampDurationMinutes(value: unknown, fallback = 60): number {
  const num = Number(value);
  if (!Number.isFinite(num)) return fallback;
  return Math.max(15, Math.min(480, Math.round(num)));
}

/**
 * Clock-skew-safe Last-Write-Wins decision.
 * - If the row does not exist yet on the server, always apply.
 * - If the client reports base_updated_at >= server's updated_at, no concurrent edit happened -> apply.
 * - Otherwise fall back to comparing incoming updated_at against server updated_at.
 */
export function shouldApplyLww(
  existingUpdatedAt: number | undefined,
  incomingUpdatedAt: number | undefined,
  baseUpdatedAt: number | undefined,
  now: number
): boolean {
  if (existingUpdatedAt === undefined) return true;
  if (baseUpdatedAt !== undefined && Number.isFinite(baseUpdatedAt) && existingUpdatedAt <= baseUpdatedAt) {
    return true;
  }
  const incoming = incomingUpdatedAt !== undefined && Number.isFinite(incomingUpdatedAt) ? incomingUpdatedAt : now;
  return incoming >= existingUpdatedAt;
}
