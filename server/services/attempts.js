'use strict';

const { lagosDayKey } = require('../time');
const { fail } = require('../errors');

function bump(db, scope, day) {
  db.run(
    `INSERT INTO attempts (scope, day, count) VALUES (?, ?, 1)
     ON CONFLICT(scope, day) DO UPDATE SET count = count + 1`,
    scope,
    day
  );
  const row = db.get('SELECT count FROM attempts WHERE scope = ? AND day = ?', scope, day);
  return row ? row.count : 1;
}

function count(db, scope, day) {
  const row = db.get('SELECT count FROM attempts WHERE scope = ? AND day = ?', scope, day);
  return row ? row.count : 0;
}

function limitKey(kind, id) {
  return `${kind}:${id}`;
}

/**
 * Referral guessing is limited per user and per IP, counted on the Lagos day.
 * Checked before the code is looked up so a wrong guess never leaks existence.
 */
function assertReferralGuessAllowed(db, { userId, ip, now, config }) {
  const day = lagosDayKey(now);
  const userCount = count(db, limitKey('referral-user', userId), day);
  const ipCount = count(db, limitKey('referral-ip', ip), day);
  if (userCount >= config.referralMaxGuessesPerDay) {
    fail(429, 'referral_guess_limit', 'Too many wrong referral codes today. Try again tomorrow.');
  }
  if (ipCount >= config.referralMaxGuessesPerIpPerDay) {
    fail(429, 'referral_guess_limit', 'Too many wrong referral codes from this network today.');
  }
}

function recordReferralGuess(db, { userId, ip, now }) {
  const day = lagosDayKey(now);
  bump(db, limitKey('referral-user', userId), day);
  bump(db, limitKey('referral-ip', ip), day);
}

/** Recovery claims are counted on every attempt, right or wrong, to stop brute force. */
function recordRecoveryAttempt(db, { ip, now, config }) {
  const day = lagosDayKey(now);
  const scope = limitKey('recovery-ip', ip);
  const total = bump(db, scope, day);
  if (total > config.recoveryMaxAttemptsPerIpPerDay) {
    fail(429, 'recovery_attempt_limit', 'Too many recovery attempts from this network today.');
  }
}

module.exports = {
  bump,
  count,
  assertReferralGuessAllowed,
  recordReferralGuess,
  recordRecoveryAttempt
};
