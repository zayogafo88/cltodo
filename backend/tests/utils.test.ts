import test from 'node:test';
import assert from 'node:assert/strict';
import { hashPassword, verifyPassword, createBearerToken, sha256Hex } from '../src/utils/crypto.ts';
import { computeNextDueDate, computeReminderAt } from '../src/utils/recurrence.ts';
import { generateShareCode, generateInviteCode, normalizeCode } from '../src/utils/shareCode.ts';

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
