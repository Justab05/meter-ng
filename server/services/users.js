'use strict';

const crypto = require('node:crypto');
const { DAY_MS } = require('../time');
const { generateReferralCode, formatReferralCode } = require('../codes');
const { fail } = require('../errors');
const { isHex64, isAppVersion, shortHash } = require('../validate');

const STATUS = { TRIAL: 'trial', PREMIUM: 'premium', FREE: 'free' };

function entitlement(user, now) {
  if (user.premium_until > now) return STATUS.PREMIUM;
  if (now < user.trial_end) return STATUS.TRIAL;
  return STATUS.FREE;
}

function findByDevice(db, deviceHash) {
  return db.get('SELECT * FROM users WHERE device_hash = ?', deviceHash) || null;
}

function findById(db, userId) {
  return db.get('SELECT * FROM users WHERE user_id = ?', userId) || null;
}

function mustFindById(db, userId) {
  const user = findById(db, userId);
  if (!user) fail(404, 'user_not_found', 'No such user.');
  return user;
}

function logEvent(db, userId, type, detail, now) {
  db.run(
    'INSERT INTO events (user_id, type, created_at, detail) VALUES (?, ?, ?, ?)',
    userId || null,
    type,
    now,
    detail === undefined || detail === null ? null : String(detail)
  );
}

function allocateReferralCode(db) {
  for (let attempt = 0; attempt < 25; attempt += 1) {
    const code = generateReferralCode();
    if (!db.get('SELECT 1 AS hit FROM users WHERE referral_code = ?', code)) return code;
  }
  throw new Error('Could not allocate a unique referral code');
}

function publicStatus(user, now) {
  const status = entitlement(user, now);
  return {
    user_id: user.user_id,
    status,
    plan: status,
    referral_code: formatReferralCode(user.referral_code),
    trial_start: user.trial_start,
    trial_end: user.trial_end,
    trial_bonus_days: user.trial_bonus_days,
    premium_until: user.premium_until,
    premium_plan: user.last_plan || null,
    server_time: now
  };
}

/**
 * Idempotent per device hash: a reinstall on the same device returns the same
 * account, so only a factory reset (new device hash) creates a new user.
 */
function register(db, clock, config, input) {
  const now = clock.now();
  const deviceHash = typeof input.device_hash === 'string' ? input.device_hash.toLowerCase() : '';
  if (!isHex64(deviceHash)) {
    fail(400, 'invalid_device_hash', 'device_hash must be a 64 character lowercase hex SHA-256.');
  }
  if (input.consent !== true) {
    fail(400, 'consent_required', 'consent:true is required before any data is stored.');
  }
  const appVersion = input.app_version === undefined ? null : input.app_version;
  if (appVersion !== null && !isAppVersion(appVersion)) {
    fail(400, 'invalid_app_version', 'app_version must be 1 to 32 characters: letters, digits, dot, dash.');
  }

  const existing = findByDevice(db, deviceHash);
  if (existing) {
    db.run(
      'UPDATE users SET app_version = COALESCE(?, app_version), last_seen_at = ? WHERE user_id = ?',
      appVersion,
      now,
      existing.user_id
    );
    return { user: findById(db, existing.user_id), created: false };
  }

  const userId = crypto.randomUUID();
  const referralCode = allocateReferralCode(db);
  const trialEnd = now + config.trialDays * DAY_MS;
  db.transaction(() => {
    db.run(
      `INSERT INTO users
        (user_id, device_hash, referral_code, referred_by, referral_status, trial_start,
         trial_bonus_days, trial_end, premium_until, last_plan, app_version, created_at, last_seen_at)
       VALUES (?, ?, ?, NULL, 'none', ?, 0, ?, 0, NULL, ?, ?, ?)`,
      userId,
      deviceHash,
      referralCode,
      now,
      trialEnd,
      appVersion,
      now,
      now
    );
    logEvent(db, userId, 'signup', `device=${shortHash(deviceHash)} v=${appVersion || 'unknown'}`, now);
  });
  return { user: findById(db, userId), created: true };
}

function touch(db, userId, now) {
  db.run('UPDATE users SET last_seen_at = ? WHERE user_id = ?', now, userId);
}

module.exports = {
  STATUS,
  entitlement,
  findByDevice,
  findById,
  mustFindById,
  logEvent,
  publicStatus,
  register,
  touch
};
