'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');

const { createHarness, deviceHash } = require('./helpers');

async function pair(h) {
  const referrer = await h.register(deviceHash('a'));
  const friend = await h.register(deviceHash('b'));
  return { referrer, friend };
}

function apply(h, userId, code) {
  return h.request('POST', '/referral/apply', { body: { user_id: userId, code } });
}

test('a friend code adds 3 trial days and is counted as joined', async (t) => {
  const h = await createHarness();
  t.after(() => h.close());
  const { referrer, friend } = await pair(h);

  const res = await apply(h, friend.user_id, referrer.referral_code);

  assert.equal(res.status, 200);
  assert.equal(res.body.bonus_days, 3);
  assert.equal(res.body.trial_bonus_days, 3);
  assert.equal(res.body.trial_end - friend.trial_end, 3 * h.DAY_MS);

  const status = await h.request('GET', `/referral/status/${referrer.user_id}`);
  assert.equal(status.body.joined, 1);
  assert.equal(status.body.paid, 0);
  assert.equal(status.body.days_earned_this_month, 0);
});

test('a referral code can only be applied once per user', async (t) => {
  const h = await createHarness();
  t.after(() => h.close());
  const { referrer, friend } = await pair(h);
  const third = await h.register(deviceHash('c'));

  assert.equal((await apply(h, friend.user_id, referrer.referral_code)).status, 200);
  const second = await apply(h, friend.user_id, third.referral_code);

  assert.equal(second.status, 409);
  assert.equal(second.body.code, 'referral_already_applied');
  const row = h.db.get('SELECT trial_bonus_days FROM users WHERE user_id = ?', friend.user_id);
  assert.equal(row.trial_bonus_days, 3);
});

test('your own code is refused', async (t) => {
  const h = await createHarness();
  t.after(() => h.close());
  const me = await h.register(deviceHash('a'));

  const res = await apply(h, me.user_id, me.referral_code);

  assert.equal(res.status, 400);
  assert.equal(res.body.code, 'referral_self');
});

test('codes cannot be applied after the 7 day registration window', async (t) => {
  const h = await createHarness();
  t.after(() => h.close());
  const { referrer, friend } = await pair(h);

  h.clock.advance(7 * h.DAY_MS + 1000);
  const res = await apply(h, friend.user_id, referrer.referral_code);

  assert.equal(res.status, 409);
  assert.equal(res.body.code, 'referral_window_closed');
});

test('codes cannot be applied after a payment', async (t) => {
  const h = await createHarness();
  t.after(() => h.close());
  const { referrer, friend } = await pair(h);

  await h.admin('POST', '/premium', { user_id: friend.user_id, days: 7 });
  const res = await apply(h, friend.user_id, referrer.referral_code);

  assert.equal(res.status, 409);
  assert.equal(res.body.code, 'referral_after_payment');
});

test('wrong codes are limited to 5 a day per user', async (t) => {
  const h = await createHarness();
  t.after(() => h.close());
  const me = await h.register(deviceHash('a'));

  for (let i = 0; i < 5; i += 1) {
    const res = await apply(h, me.user_id, 'ZZZZZZZ');
    assert.equal(res.status, 404, `guess ${i + 1} should be a 404`);
    assert.equal(res.body.code, 'referral_code_not_found');
  }

  const blocked = await apply(h, me.user_id, 'ZZZZZZZ');
  assert.equal(blocked.status, 429);
  assert.equal(blocked.body.code, 'referral_guess_limit');
});

test('wrong codes are also limited per IP address', async (t) => {
  const h = await createHarness({ env: { REFERRAL_MAX_GUESSES_PER_IP_PER_DAY: '3' } });
  t.after(() => h.close());
  const first = await h.register(deviceHash('a'));
  const second = await h.register(deviceHash('b'));

  for (let i = 0; i < 3; i += 1) {
    assert.equal((await apply(h, first.user_id, 'ZZZZZZZ')).status, 404);
  }
  const blocked = await apply(h, second.user_id, 'ZZZZZZZ');

  assert.equal(blocked.status, 429);
  assert.equal(blocked.body.code, 'referral_guess_limit');
});

test('an unknown code returns 404 without leaking details', async (t) => {
  const h = await createHarness();
  t.after(() => h.close());
  const me = await h.register(deviceHash('a'));

  const res = await apply(h, me.user_id, 'ZZZZZZZ');

  assert.equal(res.status, 404);
  assert.equal(res.body.code, 'referral_code_not_found');
});

test('dismiss removes an unpaid referral link', async (t) => {
  const h = await createHarness();
  t.after(() => h.close());
  const { referrer, friend } = await pair(h);
  await apply(h, friend.user_id, referrer.referral_code);

  const res = await h.request('POST', '/referral/dismiss', {
    body: { user_id: referrer.user_id, referred_user_id: friend.user_id }
  });

  assert.equal(res.status, 200);
  const row = h.db.get('SELECT referred_by, referral_status FROM users WHERE user_id = ?', friend.user_id);
  assert.equal(row.referred_by, null);
  assert.equal(row.referral_status, 'dismissed');
  const status = await h.request('GET', `/referral/status/${referrer.user_id}`);
  assert.equal(status.body.joined, 0);
});

test('dismiss refuses a referral that already paid a reward', async (t) => {
  const h = await createHarness();
  t.after(() => h.close());
  const { referrer, friend } = await pair(h);
  await apply(h, friend.user_id, referrer.referral_code);
  const codes = await h.admin('POST', '/codes', { plan: 'weekly', count: 1 });
  await h.request('POST', '/redeem', { body: { user_id: friend.user_id, code: codes.body.codes[0] } });

  const res = await h.request('POST', '/referral/dismiss', {
    body: { user_id: referrer.user_id, referred_user_id: friend.user_id }
  });

  assert.equal(res.status, 409);
  assert.equal(res.body.code, 'referral_already_paid');
});

test('a different user cannot dismiss someone else referral', async (t) => {
  const h = await createHarness();
  t.after(() => h.close());
  const { referrer, friend } = await pair(h);
  const outsider = await h.register(deviceHash('c'));
  await apply(h, friend.user_id, referrer.referral_code);

  const res = await h.request('POST', '/referral/dismiss', {
    body: { user_id: outsider.user_id, referred_user_id: friend.user_id }
  });

  assert.equal(res.status, 403);
  assert.equal(res.body.code, 'not_your_referral');
});
