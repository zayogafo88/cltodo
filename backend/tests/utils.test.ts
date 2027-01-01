import test from 'node:test';
import assert from 'node:assert/strict';
import { hashPassword, verifyPassword, createBearerToken, sha256Hex } from '../src/utils/crypto.ts';
import { computeNextDueDate, computeReminderAt } from '../src/utils/recurrence.ts';
import { generateShareCode, generateInviteCode, normalizeCode } from '../src/utils/shareCode.ts';
import { clampDurationMinutes, normalizeRecurrenceRule, shouldApplyLww } from '../src/utils/sync.ts';

test('PBKDF2 password hashing and verification', async () => {
  const { hash, salt } = await hashPassword('StrongPass!2026');
  assert.ok(hash.length === 64);
  assert.ok(salt.length === 32);
  assert.equal(await verifyPassword('StrongPass!2026', hash, salt), true);
  assert.equal(await verifyPassword('WrongPass', hash, salt), false);
});

test('Bearer token generation and SHA-256 digest', async () => {
  const { token, tokenHash } = await createBearerToken();
  assert.ok(token.startsWith('ctd_'));
  assert.equal(await sha256Hex(token), tokenHash);
});

test('Recurrence next due date calculation', () => {
  assert.equal(computeNextDueDate('2026-12-31', 'daily'), '2027-01-01');
  // 2027-01-01 is Friday -> next weekday is Monday 2027-01-04
  assert.equal(computeNextDueDate('2027-01-01', 'weekdays'), '2027-01-04');
  assert.equal(computeNextDueDate('2026-12-31', 'weekly'), '2027-01-07');
  // Month-end clamping: Jan 31 -> Feb 28 (non-leap 2027)
  assert.equal(computeNextDueDate('2027-01-31', 'monthly'), '2027-02-28');
  assert.equal(computeNextDueDate('2024-02-29', 'yearly'), '2025-02-28');
  assert.equal(computeNextDueDate('2027-01-01', 'custom:3:days'), '2027-01-04');
  assert.equal(computeNextDueDate('2027-01-01', 'custom:2:years'), '2029-01-01');
  assert.equal(computeNextDueDate('2027-01-31', 'custom:2:months'), '2027-03-31');
  // 2027-01-01 is Friday (5). Custom weekly Fri+Sat (5,6) -> Saturday 2027-01-02
  assert.equal(computeNextDueDate('2027-01-01', 'custom:1:weeks:5,6'), '2027-01-02');
  // From Saturday 2027-01-02 with every 2 weeks Fri+Sat -> Friday 2 weeks later (2027-01-15)
  assert.equal(computeNextDueDate('2027-01-02', 'custom:2:weeks:5,6'), '2027-01-15');
  assert.equal(computeNextDueDate('2026-12-31', 'none'), null);
});

test('Reminder timestamp computation', () => {
  const ts = computeReminderAt('2026-12-31', '14:30');
  assert.ok(typeof ts === 'number' && !Number.isNaN(ts));
  assert.equal(computeReminderAt('2026-12-31', null), null);
});

test('Share code and invite code format', () => {
  const sc = generateShareCode();
  assert.match(sc, /^[ABCDEFGHJKLMNPQRSTUVWXYZ23456789]{6}$/);
  const ic = generateInviteCode();
  assert.match(ic, /^CTD-[ABCDEFGHJKLMNPQRSTUVWXYZ23456789]{6}$/);
  assert.equal(normalizeCode('  k7m9p2 '), 'K7M9P2');
});

test('LWW conflict resolution and sync normalization', () => {
  // Missing row on server -> always apply
  assert.equal(shouldApplyLww(undefined, 100, undefined, 200), true);
  // Client edited from latest server snapshot even with slow client clock -> apply
  assert.equal(shouldApplyLww(1000, 500, 1000, 1100), true);
  // Concurrent server edit newer than client base, and client clock older -> skip
  assert.equal(shouldApplyLww(1200, 1100, 1000, 1300), false);
  // Concurrent server edit, client clock newer -> apply
  assert.equal(shouldApplyLww(1200, 1250, 1000, 1300), true);
  // Validation helpers
  assert.equal(normalizeRecurrenceRule('weekly'), 'weekly');
  assert.equal(normalizeRecurrenceRule('yearly'), 'yearly');
  assert.equal(normalizeRecurrenceRule('custom:2:weeks:6,5,5'), 'custom:2:weeks:5,6');
  assert.equal(normalizeRecurrenceRule('custom:3:years'), 'custom:3:years');
  assert.equal(normalizeRecurrenceRule('invalid'), 'none');
  assert.equal(clampDurationMinutes(5), 15);
  assert.equal(clampDurationMinutes(999), 480);
  assert.equal(clampDurationMinutes(undefined, 60), 60);
});
