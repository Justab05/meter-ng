'use strict';

const { DAY_MS } = require('../time');
const { generateRecoveryCode, normalizeCode, sha256Hex } = require('../codes');
const { fail } = require('../errors');
const { isHex64, shortHash } = require('../validate');
const { findByDevice, findById, mustFindById, logEvent, publicStatus } = require('./users');
const attempts = require('./attempts');

/** Returns the plaintext code once; only its SHA-256 hash is stored. */
function create(db, clock, { userId }) {
  const now = clock.now();
  const user = mustFindById(db, userId);
  const code = generateRecoveryCode();
  const hash = sha256Hex(normalizeCode(code));
  db.transaction(() => {
    db.run('DELETE FROM recovery_codes WHERE user_id = ? AND used_at IS NULL', user.user_id);
    db.run(
      'INSERT INTO recovery_codes (code_hash, user_id, created_at) VALUES (?, ?, ?)',
      hash,
      user.user_id,
      now
    );
    logEvent(db, user.user_id, 'recovery_created', null, now);
  });
  return { recovery_code: code, created_at: now, server_time: now };
}

/** Moves the account to a new device hash, once per cooldown window. */
function claim(db, clock, config, { recoveryCode, newDeviceHash, ip }) {
  const now = clock.now();
  attempts.recordRecoveryAttempt(db, { ip, now, config });

  const hash = normalizeCode(recoveryCode);
  if (hash.length !== 16) fail(400, 'invalid_recovery_code', 'Recovery codes are 16 characters.');
  if (!isHex64(newDeviceHash)) {
    fail(400, 'invalid_device_hash', 'new_device_hash must be a 64 character lowercase hex SHA-256.');
  }

  const row = db.get('SELECT * FROM recovery_codes WHERE code_hash = ?', sha256Hex(hash));
  if (!row) fail(404, 'recovery_code_invalid', 'That recovery code is not valid.');
  if (row.used_at) fail(409, 'recovery_code_used', 'That recovery code has already been used.');

  const user = mustFindById(db, row.user_id);
  if (user.last_recovery_at && now - user.last_recovery_at < config.recoveryCooldownDays * DAY_MS) {
    fail(429, 'recovery_cooldown', 'An account can only move to a new phone once every 30 days.');
  }

  const existing = findByDevice(db, newDeviceHash);
  if (existing && existing.user_id !== user.user_id) {
    fail(409, 'device_in_use', 'That phone already has a Meter NG account.');
  }

  db.transaction(() => {
    db.run(
      'UPDATE users SET device_hash = ?, last_recovery_at = ? WHERE user_id = ?',
      newDeviceHash,
      now,
      user.user_id
    );
    db.run('UPDATE recovery_codes SET used_at = ? WHERE code_hash = ?', now, row.code_hash);
    db.run('DELETE FROM recovery_codes WHERE user_id = ? AND used_at IS NULL', user.user_id);
    logEvent(db, user.user_id, 'recovery_claim', `device=${shortHash(newDeviceHash)}`, now);
  });

  const updated = findById(db, user.user_id);
  return {
    ok: true,
    moved: true,
    status: publicStatus(updated, now),
    server_time: now
  };
}

module.exports = { create, claim };
