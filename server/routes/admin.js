'use strict';

const crypto = require('node:crypto');
const express = require('express');

const { DAY_MS, lagosMonthKey } = require('../time');
const { generateActivationCode, normalizeCode, formatReferralCode } = require('../codes');
const { AppError } = require('../errors');
const { metaGet } = require('../db');
const users = require('../services/users');
const { PLAN_DAYS } = require('../services/redeem');
const { asyncHandler } = require('./public');
const { clientIp } = require('../validate');
const { createPanelHandler } = require('./panel');

function hashKey(value) {
  return crypto.createHash('sha256').update(String(value)).digest();
}

/** Constant-time comparison: hash both sides first so length never leaks. */
function adminAuth(config) {
  const expected = hashKey(config.adminKey);
  return (req, res, next) => {
    const given = req.get('x-admin-key');
    if (!given) return res.status(401).json({ error: 'unauthorized', code: 'unauthorized' });
    const matches = crypto.timingSafeEqual(expected, hashKey(given));
    if (!matches) return res.status(401).json({ error: 'unauthorized', code: 'unauthorized' });
    return next();
  };
}

function createAdminRoutes({ config, db, clock, backups }) {
  const router = express.Router();
  const body = (req) => (req.body && typeof req.body === 'object' ? req.body : {});

  // Public page, no key needed to load it. It holds no data and every button
  // still requires the key. Registered before the auth middleware on purpose.
  router.get('/panel', createPanelHandler());

  router.use(adminAuth(config));

  // Helps you confirm TRUST_PROXY behind the InstaPods proxy: compare the IP the
  // server believes against the address the proxy forwarded.
  router.get('/whoami', (req, res) => {
    const forwardedFor = req.get('x-forwarded-for') || null;
    const remoteAddress = req.socket && req.socket.remoteAddress ? req.socket.remoteAddress : null;
    const ip = clientIp(req);
    let hint;
    if (!forwardedFor) {
      hint =
        'No x-forwarded-for header. Either the client connected directly, or the proxy does not set it.';
    } else if (ip === remoteAddress) {
      hint =
        'The header is present but ignored, so the server reports the proxy address. Raise TRUST_PROXY.';
    } else {
      hint = 'The server used x-forwarded-for. TRUST_PROXY matches the proxy in front of the app.';
    }
    res.json({
      ip,
      remote_address: remoteAddress,
      forwarded_for: forwardedFor,
      trust_proxy: req.app.get('trust proxy'),
      hint,
      server_time: clock.now()
    });
  });

  router.post('/codes', (req, res) => {
    const input = body(req);
    const plan = String(input.plan || '');
    if (!PLAN_DAYS[plan]) {
      throw new AppError(400, 'invalid_plan', 'plan must be weekly, monthly or daily.');
    }
    if (plan === 'daily' && !config.dailyPassEnabled) {
      throw new AppError(400, 'plan_disabled', 'Daily passes are switched off (DAILY_PASS_ENABLED).');
    }
    const count = Number(input.count);
    if (!Number.isInteger(count) || count < 1 || count > 200) {
      throw new AppError(400, 'invalid_count', 'count must be a whole number from 1 to 200.');
    }
    const now = clock.now();
    const created = [];
    db.transaction(() => {
      for (let i = 0; i < count; i += 1) {
        let display = '';
        let canonical = '';
        do {
          display = generateActivationCode();
          canonical = normalizeCode(display);
        } while (db.get('SELECT 1 AS hit FROM codes WHERE code = ?', canonical));
        db.run(
          'INSERT INTO codes (code, plan, days, created_at) VALUES (?, ?, ?, ?)',
          canonical,
          plan,
          PLAN_DAYS[plan],
          now
        );
        created.push(display);
      }
    });
    res.json({ plan, days: PLAN_DAYS[plan], count: created.length, codes: created });
  });

  router.post('/premium', (req, res) => {
    const input = body(req);
    if (!input.user_id) throw new AppError(400, 'user_id_required', 'user_id is required.');
    const days = Number(input.days);
    if (!Number.isInteger(days) || days < 1 || days > 3650) {
      throw new AppError(400, 'invalid_days', 'days must be a whole number from 1 to 3650.');
    }
    const now = clock.now();
    const user = users.mustFindById(db, input.user_id);
    const premiumUntil = Math.max(now, user.premium_until) + days * DAY_MS;
    db.transaction(() => {
      db.run('UPDATE users SET premium_until = ? WHERE user_id = ?', premiumUntil, user.user_id);
      users.logEvent(db, user.user_id, 'admin_premium', `+${days}d`, now);
    });
    backups.requestDebounced('admin-premium');
    res.json({
      ok: true,
      user_id: user.user_id,
      premium_until: premiumUntil,
      status: users.publicStatus(users.findById(db, user.user_id), now)
    });
  });

  router.get('/stats', (req, res) => {
    const now = clock.now();
    const total = db.get('SELECT COUNT(*) AS c FROM users').c;
    const premium = db.get('SELECT COUNT(*) AS c FROM users WHERE premium_until > ?', now).c;
    const trial = db.get(
      'SELECT COUNT(*) AS c FROM users WHERE premium_until <= ? AND trial_end > ?',
      now,
      now
    ).c;
    const codesTotal = db.get('SELECT COUNT(*) AS c FROM codes').c;
    const codesUsed = db.get('SELECT COUNT(*) AS c FROM codes WHERE used_at IS NOT NULL').c;
    const joined = db.get(
      "SELECT COUNT(*) AS c FROM users WHERE referral_status IN ('pending', 'paid')"
    ).c;
    const paid = db.get("SELECT COUNT(*) AS c FROM users WHERE referral_status = 'paid'").c;
    const rewards = db.get(
      'SELECT COALESCE(SUM(days), 0) AS d FROM referral_rewards WHERE month_key = ?',
      lagosMonthKey(now)
    ).d;
    res.json({
      users: { total, premium, trial, free: total - premium - trial },
      codes: { total: codesTotal, used: codesUsed, unused: codesTotal - codesUsed },
      referrals: { joined, paid, reward_days_this_month: Number(rewards) },
      backups: {
        last_backup_at: Number(metaGet(db, 'last_backup_at') || 0) || null,
        last_backup_file: metaGet(db, 'last_backup_file'),
        kept: backups.listBackups().length
      },
      server_time: now,
      driver: db.driver,
      uptime_s: Math.round(process.uptime())
    });
  });

  router.get('/referrals', (req, res) => {
    const rows = db.all(
      `SELECT u.user_id, u.referral_code,
              COUNT(r.user_id) AS joined,
              SUM(CASE WHEN r.referral_status = 'paid' THEN 1 ELSE 0 END) AS paid
         FROM users u
         JOIN users r ON r.referred_by = u.user_id AND r.referral_status IN ('pending', 'paid')
        GROUP BY u.user_id
        ORDER BY joined DESC, paid DESC
        LIMIT 200`
    );
    res.json({
      referrers: rows.map((row) => ({
        user_id: row.user_id,
        referral_code: formatReferralCode(row.referral_code),
        joined: Number(row.joined),
        paid: Number(row.paid)
      })),
      server_time: clock.now()
    });
  });

  router.delete('/user/:id', (req, res) => {
    const user = users.mustFindById(db, req.params.id);
    db.transaction(() => {
      db.run('DELETE FROM recovery_codes WHERE user_id = ?', user.user_id);
      db.run(
        'DELETE FROM referral_rewards WHERE referrer_id = ? OR referred_id = ?',
        user.user_id,
        user.user_id
      );
      db.run(
        `UPDATE users
            SET referred_by = NULL,
                referral_status = CASE WHEN referral_status = 'pending' THEN 'dismissed'
                                       ELSE referral_status END
          WHERE referred_by = ?`,
        user.user_id
      );
      db.run('DELETE FROM attempts WHERE scope = ?', `referral-user:${user.user_id}`);
      db.run('DELETE FROM events WHERE user_id = ?', user.user_id);
      db.run('DELETE FROM users WHERE user_id = ?', user.user_id);
    });
    res.json({ ok: true, deleted: user.user_id });
  });

  router.post(
    '/backup-now',
    asyncHandler(async (req, res) => {
      const result = await backups.run('admin');
      res.json(result);
    })
  );

  return router;
}

module.exports = { createAdminRoutes, adminAuth };
