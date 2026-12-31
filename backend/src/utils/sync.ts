import type { RecurrenceRule } from '../types.ts';

const VALID_RECURRENCE = new Set<RecurrenceRule>(['none', 'daily', 'weekdays', 'weekly', 'monthly']);

export function normalizeRecurrenceRule(rule: unknown): RecurrenceRule {
  if (typeof rule === 'string' && VALID_RECURRENCE.has(rule as RecurrenceRule)) {
    return rule as RecurrenceRule;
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
