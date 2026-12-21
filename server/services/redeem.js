'use strict';

const { DAY_MS, lagosMonthKey } = require('../time');
const { normalizeCode } = require('../codes');
const { fail } = require('../errors');
const { findById, mustFindById, logEvent, publicStatus } = require('./users');

const PLAN_DAYS = { weekly: 7, monthly: 30, daily: 1 };

function rewardReferrer(db, now, config, user) {
  if (!user.referred_by || user.referral_status !== 'pending') return 0;
  const referrer = findById(db, user.referred_by);
  if (!referrer) return 0;

  const earnedRow = db.get(
    'SELECT COALESCE(SUM(days), 0) AS d FROM referral_rewards WHERE referrer_id = ? AND month_key = ?',
    referrer.user_id,
    lagosMonthKey(now)
  );
  const earned = Number(earnedRow ? earnedRow.d : 0);
  const days = Math.min(
    config.referralRewardDays,
    Math.max(0, config.referralRewardMonthlyCapDays - earned)
  );

  if (days > 0) {
    const base = Math.max(now, referrer.premium_until);
    db.run(
      'UPDATE users SET premium_until = ? WHERE user_id = ?',
      base + days * DAY_MS,
      referrer.user_id
    );
  }
  // A zero-day row still records "this device already paid its reward".
  db.run(
    `INSERT OR IGNORE INTO referral_rewards (referrer_id, referred_id, days, month_key, created_at)
     VALUES (?, ?, ?, ?, ?)`,
    referrer.user_id,
    user.user_id,
    days,
    lagosMonthKey(now),
    now
  );
  db.run("UPDATE users SET referral_status = 'paid' WHERE user_id = ?", user.user_id);
  logEvent(db, referrer.user_id, 'referral_reward', `user=${user.user_id} days=${days}`, now);
  return days;
}

/** Single-use activation code. Days stack on top of any remaining premium. */
function redeem(db, clock, config, { userId, code, onPremiumChange }) {
  const now = clock.now();
  const user = mustFindById(db, userId);
  const normalized = normalizeCode(code);
  if (normalized.length < 8) fail(400, 'invalid_code', 'That does not look like an activation code.');

  const row = db.get('SELECT * FROM codes WHERE code = ?', normalized);
  if (!row) fail(404, 'invalid_code', 'Activation code not found.');
  if (row.used_at) fail(409, 'code_used', 'That activation code has already been used.');
  if (row.plan === 'daily' && !config.dailyPassEnabled) {
    fail(400, 'plan_disabled', 'Daily passes are not on sale.');
  }

  const result = db.transaction(() => {
    const claimed = db.run(
      'UPDATE codes SET used_by = ?, used_at = ? WHERE code = ? AND used_at IS NULL',
      user.user_id,
      now,
      normalized
    );
    if (!claimed || claimed.changes === 0) {
      fail(409, 'code_used', 'That activation code has already been used.');
    }
    const base = Math.max(now, user.premium_until);
    const premiumUntil = base + row.days * DAY_MS;
    db.run(
      'UPDATE users SET premium_until = ?, last_plan = ? WHERE user_id = ?',
      premiumUntil,
      row.plan,
      user.user_id
    );
    logEvent(db, user.user_id, 'redeem', `${row.plan} +${row.days}d code=${normalized.slice(0, 6)}...`, now);
    const rewardDays = rewardReferrer(db, now, config, user);
    return { premiumUntil, rewardDays };
  });

  if (typeof onPremiumChange === 'function') onPremiumChange(user.user_id, result.premiumUntil);

  const updated = findById(db, user.user_id);
  return {
    ok: true,
    plan: row.plan,
    days_added: row.days,
    premium_until: result.premiumUntil,
    status: publicStatus(updated, now),
    referral_reward_days: result.rewardDays
  };
}

module.exports = { redeem, PLAN_DAYS, rewardReferrer };
