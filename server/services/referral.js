'use strict';

const { DAY_MS, lagosMonthKey } = require('../time');
const { formatReferralCode, normalizeCode } = require('../codes');
const { fail } = require('../errors');
const { findById, mustFindById, logEvent } = require('./users');
const attempts = require('./attempts');

/**
 * One referral per user, inside the registration window, before any payment,
 * never your own code. The new user gets bonus trial days.
 */
function apply(db, clock, config, { userId, code, ip }) {
  const now = clock.now();
  const user = mustFindById(db, userId);
  const normalized = normalizeCode(code);
  if (normalized.length !== 7) fail(400, 'invalid_code', 'Referral codes are 7 characters.');

  if (user.referral_applied_at || user.referred_by) {
    fail(409, 'referral_already_applied', 'A referral code was already used on this account.');
  }
  if (normalized === user.referral_code) {
    fail(400, 'referral_self', 'You cannot use your own referral code.');
  }
  if (now - user.created_at > config.referralWindowDays * DAY_MS) {
    fail(409, 'referral_window_closed', 'Referral codes can only be added in the first 7 days.');
  }
  if (user.premium_until > 0) {
    fail(409, 'referral_after_payment', 'Referral codes must be added before any payment.');
  }

  attempts.assertReferralGuessAllowed(db, { userId, ip, now, config });

  const referrer = db.get('SELECT * FROM users WHERE referral_code = ?', normalized);
  if (!referrer) {
    attempts.recordReferralGuess(db, { userId, ip, now });
    fail(404, 'referral_code_not_found', 'That referral code does not exist.');
  }
  if (referrer.user_id === user.user_id) {
    fail(400, 'referral_self', 'You cannot use your own referral code.');
  }

  const bonusMs = config.referralBonusDays * DAY_MS;
  db.transaction(() => {
    db.run(
      `UPDATE users
          SET referred_by = ?, referral_status = 'pending', referral_applied_at = ?,
              trial_bonus_days = trial_bonus_days + ?, trial_end = trial_end + ?
        WHERE user_id = ?`,
      referrer.user_id,
      now,
      config.referralBonusDays,
      bonusMs,
      user.user_id
    );
    logEvent(db, user.user_id, 'referral_join', `referrer=${referrer.user_id}`, now);
    logEvent(db, referrer.user_id, 'referral_joined_by', `user=${user.user_id}`, now);
  });

  const updated = findById(db, user.user_id);
  return {
    ok: true,
    bonus_days: config.referralBonusDays,
    trial_end: updated.trial_end,
    trial_bonus_days: updated.trial_bonus_days,
    server_time: now
  };
}

function status(db, clock, config, { userId }) {
  const now = clock.now();
  const user = mustFindById(db, userId);
  const joinedRow = db.get(
    `SELECT COUNT(*) AS c FROM users
      WHERE referred_by = ? AND referral_status IN ('pending', 'paid')`,
    userId
  );
  const paidRow = db.get(
    "SELECT COUNT(*) AS c FROM users WHERE referred_by = ? AND referral_status = 'paid'",
    userId
  );
  const earnedRow = db.get(
    'SELECT COALESCE(SUM(days), 0) AS d FROM referral_rewards WHERE referrer_id = ? AND month_key = ?',
    userId,
    lagosMonthKey(now)
  );
  const earned = Number(earnedRow ? earnedRow.d : 0);
  return {
    referral_code: formatReferralCode(user.referral_code),
    joined: Number(joinedRow ? joinedRow.c : 0),
    paid: Number(paidRow ? paidRow.c : 0),
    days_earned_this_month: earned,
    monthly_cap_days: config.referralRewardMonthlyCapDays,
    days_left_this_month: Math.max(0, config.referralRewardMonthlyCapDays - earned),
    server_time: now
  };
}

/**
 * "Not my friend": the referrer removes an unpaid link. The referred user keeps
 * the bonus trial days already granted, and no reward is paid on their redemption.
 */
function dismiss(db, clock, { userId, referredUserId }) {
  const now = clock.now();
  const referrer = mustFindById(db, userId);
  const referred = mustFindById(db, referredUserId);
  if (referred.referred_by !== referrer.user_id) {
    fail(403, 'not_your_referral', 'That user was not referred by you.');
  }
  if (referred.referral_status === 'paid') {
    fail(409, 'referral_already_paid', 'That referral already paid a reward.');
  }
  db.transaction(() => {
    db.run(
      "UPDATE users SET referred_by = NULL, referral_status = 'dismissed' WHERE user_id = ?",
      referred.user_id
    );
    logEvent(db, referrer.user_id, 'referral_dismiss', `user=${referred.user_id}`, now);
  });
  return { ok: true, server_time: now };
}

module.exports = { apply, status, dismiss };
