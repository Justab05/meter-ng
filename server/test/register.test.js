'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');

const { createHarness, deviceHash } = require('./helpers');

const CODE_SHAPE = /^[2-9A-HJ-KM-NP-Z]{3}-[2-9A-HJ-KM-NP-Z]{4}$/;

test('health returns ok with server time', async (t) => {
  const h = await createHarness();
  t.after(() => h.close());

  const res = await h.request('GET', '/health');
  assert.equal(res.status, 200);
  assert.equal(res.body.ok, true);
  assert.equal(typeof res.body.server_time, 'number');
});

test('register creates a 7 day trial account with a displayable referral code', async (t) => {
  const h = await createHarness();
  t.after(() => h.close());

  const body = await h.register(deviceHash('a'));

  assert.equal(body.status, 'trial');
  assert.equal(body.plan, 'trial');
  assert.equal(body.premium_until, 0);
  assert.equal(body.trial_bonus_days, 0);
  assert.equal(body.trial_end - body.trial_start, 7 * h.DAY_MS);
  assert.match(body.referral_code, CODE_SHAPE);
  assert.equal(body.referral_code.replace('-', '').length, 7);
  assert.doesNotMatch(body.referral_code, /[0O1IL]/);
  assert.match(body.user_id, /^[0-9a-f-]{36}$/);
});

test('register is idempotent per device hash', async (t) => {
  const h = await createHarness();
  t.after(() => h.close());

  const first = await h.register(deviceHash('a'));
  h.clock.advance(60 * 1000);
  const second = await h.register(deviceHash('a'), { app_version: '0.1.1-field' });

  assert.equal(second.user_id, first.user_id);
  assert.equal(second.created, false);
  assert.equal(first.created, true);
  assert.equal(second.trial_start, first.trial_start);
  assert.equal(h.db.get('SELECT COUNT(*) AS c FROM users').c, 1);
});

test('register refuses to store anything without consent', async (t) => {
  const h = await createHarness();
  t.after(() => h.close());

  const res = await h.request('POST', '/register', {
    body: { device_hash: deviceHash('b'), app_version: '0.1.0-field' }
  });

  assert.equal(res.status, 400);
  assert.equal(res.body.code, 'consent_required');
  assert.equal(h.db.get('SELECT COUNT(*) AS c FROM users').c, 0);
});

test('register rejects a device hash that is not 64 hex characters', async (t) => {
  const h = await createHarness();
  t.after(() => h.close());

  const res = await h.request('POST', '/register', {
    body: { device_hash: 'not-a-hash', consent: true }
  });

  assert.equal(res.status, 400);
  assert.equal(res.body.code, 'invalid_device_hash');
});

test('status moves from trial to free when the trial ends', async (t) => {
  const h = await createHarness();
  t.after(() => h.close());

  const account = await h.register(deviceHash('c'));
  const before = await h.request('GET', `/user/${account.user_id}`);
  assert.equal(before.body.status, 'trial');

  h.clock.advance(7 * h.DAY_MS + 1000);
  const after = await h.request('GET', `/user/${account.user_id}`);
  assert.equal(after.body.status, 'free');
  assert.equal(after.body.premium_until, 0);
});

test('premium outranks trial and returns to free when it expires', async (t) => {
  const h = await createHarness();
  t.after(() => h.close());

  const account = await h.register(deviceHash('d'));
  const granted = await h.admin('POST', '/premium', { user_id: account.user_id, days: 10 });
  assert.equal(granted.status, 200);

  const during = await h.request('GET', `/user/${account.user_id}`);
  assert.equal(during.body.status, 'premium');

  h.clock.advance(10 * h.DAY_MS + 1000);
  const after = await h.request('GET', `/user/${account.user_id}`);
  assert.equal(after.body.status, 'free');
});

test('an unknown user id returns 404', async (t) => {
  const h = await createHarness();
  t.after(() => h.close());

  const res = await h.request('GET', '/user/00000000-0000-4000-8000-000000000000');
  assert.equal(res.status, 404);
  assert.equal(res.body.code, 'user_not_found');
});

test('the root path returns a pointer instead of 404', async (t) => {
  const h = await createHarness();
  t.after(() => h.close());

  const res = await h.request('GET', '/');

  assert.equal(res.status, 200);
  assert.equal(res.body.ok, true);
  assert.equal(res.body.health, '/health');
  assert.equal(res.body.panel, '/admin/panel');
});
