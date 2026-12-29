'use strict';

const express = require('express');

const users = require('../services/users');
const referral = require('../services/referral');
const { redeem } = require('../services/redeem');
const recovery = require('../services/recovery');
const { clientIp, shortHash } = require('../validate');
const { AppError } = require('../errors');

function asyncHandler(fn) {
  return (req, res, next) => Promise.resolve(fn(req, res, next)).catch(next);
}

function createPublicRoutes({ config, db, clock, notifier, backups, logger = console }) {
  const router = express.Router();
  const body = (req) => (req.body && typeof req.body === 'object' ? req.body : {});

  // A pod health check usually probes /. Give it a 200 pointer instead of a 404.
  router.get('/', (req, res) => {
    res.json({
      ok: true,
      service: 'Meter NG server',
      health: '/health',
      panel: '/admin/panel',
      server_time: clock.now()
    });
  });

  router.get('/health', (req, res) => {
    res.json({ ok: true, server_time: clock.now(), uptime_s: Math.round(process.uptime()) });
  });

  router.post('/register', (req, res) => {
    const input = body(req);
    const { user, created } = users.register(db, clock, config, input);
    const now = clock.now();
    const payload = users.publicStatus(user, now);
    if (created) {
      logger.log(
        `[register] new user ${user.user_id} code=${payload.referral_code} ` +
          `device=${shortHash(user.device_hash)} v=${user.app_version || 'unknown'}`
      );
      notifier.alert(
        `Meter NG signup: ${payload.referral_code} (${user.app_version || 'unknown version'})`
      );
    }
    res.json({ ...payload, created });
  });

  router.get('/user/:user_id', (req, res) => {
    const user = users.mustFindById(db, req.params.user_id);
    const now = clock.now();
    users.touch(db, user.user_id, now);
    res.json(users.publicStatus(user, now));
  });

  router.post('/referral/apply', (req, res) => {
    const input = body(req);
    if (!input.user_id) throw new AppError(400, 'user_id_required', 'user_id is required.');
    const result = referral.apply(db, clock, config, {
      userId: input.user_id,
      code: input.code,
      ip: clientIp(req)
    });
    notifier.alert(`Meter NG referral used: +${result.bonus_days} trial days for ${input.user_id}`);
    res.json(result);
  });

  router.get('/referral/status/:user_id', (req, res) => {
    res.json(referral.status(db, clock, config, { userId: req.params.user_id }));
  });

  router.post('/referral/dismiss', (req, res) => {
    const input = body(req);
    if (!input.user_id || !input.referred_user_id) {
      throw new AppError(400, 'missing_fields', 'user_id and referred_user_id are required.');
    }
    res.json(
      referral.dismiss(db, clock, {
        userId: input.user_id,
        referredUserId: input.referred_user_id
      })
    );
  });

  router.post('/redeem', (req, res) => {
    const input = body(req);
    if (!input.user_id) throw new AppError(400, 'user_id_required', 'user_id is required.');
    const result = redeem(db, clock, config, {
      userId: input.user_id,
      code: input.code,
      onPremiumChange: () => backups.requestDebounced('premium-change')
    });
    notifier.alert(
      `Meter NG redemption: ${result.plan} +${result.days_added} days for ${input.user_id}`
    );
    res.json(result);
  });

  router.post('/recovery/create', (req, res) => {
    const input = body(req);
    if (!input.user_id) throw new AppError(400, 'user_id_required', 'user_id is required.');
    res.json(recovery.create(db, clock, { userId: input.user_id }));
  });

  router.post('/recovery/claim', (req, res) => {
    const input = body(req);
    const result = recovery.claim(db, clock, config, {
      recoveryCode: input.recovery_code,
      newDeviceHash:
        typeof input.new_device_hash === 'string' ? input.new_device_hash.toLowerCase() : '',
      ip: clientIp(req)
    });
    notifier.alert(`Meter NG account moved to a new phone: ${result.status.user_id}`);
    res.json(result);
  });

  return router;
}

module.exports = { createPublicRoutes, asyncHandler };
