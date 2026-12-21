'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');

const { createHarness, deviceHash } = require('./helpers');

async function makeCodes(h, plan, count) {
  const res = await h.admin('POST', '/codes', { plan, count });
  assert.equal(res.status, 200);
  return res.body.codes;
}

test('a weekly code adds 7 days and stacks on the remaining premium', async (t) => {
  const h = await createHarness();
  t.after(() => h.close());
  const account = await h.register(deviceHash('a'));
  const [weekly, monthly] = await makeCodes(h, 'weekly', 1).then(async (codes) => [
    codes[0],
    (await makeCodes(h, 'monthly', 1))[0]
  ]);

  const first = await h.request('POST', '/redeem', {
    body: { user_id: account.user_id, code: weekly }
  });
  assert.equal(first.status, 200);
  assert.equal(first.body.days_added, 7);
  assert.equal(first.body.premium_until, h.clock.now() + 7 * h.DAY_MS);
  assert.equal(first.body.status.status, 'premium');

  h.clock.advance(2 * h.DAY_MS);
  const second = await h.request('POST', '/redeem', {
    body: { user_id: account.user_id, code: monthly }
  });
  assert.equal(second.body.days_added, 30);
  // 5 days left from the weekly code plus 30 for the monthly code.
  assert.equal(second.body.premium_until, h.clock.now() + 35 * h.DAY_MS);
});

test('a code can only be redeemed once', async (t) => {
  const h = await createHarness();
  t.after(() => h.close());
  const account = await h.register(deviceHash('a'));
  const [code] = await makeCodes(h, 'weekly', 1);

  assert.equal((await h.request('POST', '/redeem', { body: { user_id: account.user_id, code } })).status, 200);
  const again = await h.request('POST', '/redeem', { body: { user_id: account.user_id, code } });

  assert.equal(again.status, 409);
  assert.equal(again.body.code, 'code_used');
});

test('an unknown activation code returns 404', async (t) => {
  const h = await createHarness();
  t.after(() => h.close());
  const account = await h.register(deviceHash('a'));

  const res = await h.request('POST', '/redeem', {
    body: { user_id: account.user_id, code: 'MNG-ZZZZ-ZZZZ-ZZZZ' }
  });

  assert.equal(res.status, 404);
  assert.equal(res.body.code, 'invalid_code');
});

test('the first redemption pays the referrer 7 premium days', async (t) => {
  const h = await createHarness();
  t.after(() => h.close());
  const referrer = await h.register(deviceHash('a'));
  const friend = await h.register(deviceHash('b'));
  await h.request('POST', '/referral/apply', {
    body: { user_id: friend.user_id, code: referrer.referral_code }
  });
  const [code] = await makeCodes(h, 'monthly', 1);

  const res = await h.request('POST', '/redeem', { body: { user_id: friend.user_id, code } });

  assert.equal(res.status, 200);
  assert.equal(res.body.referral_reward_days, 7);
  const row = h.db.get('SELECT premium_until, referral_status FROM users WHERE user_id = ?', friend.user_id);
  assert.equal(row.referral_status, 'paid');
  const referrerRow = h.db.get('SELECT premium_until FROM users WHERE user_id = ?', referrer.user_id);
  assert.equal(referrerRow.premium_until, h.clock.now() + 7 * h.DAY_MS);
  const status = await h.request('GET', `/referral/status/${referrer.user_id}`);
  assert.equal(status.body.paid, 1);
  assert.equal(status.body.days_earned_this_month, 7);
});

test('a referred device is rewarded only once', async (t) => {
  const h = await createHarness();
  t.after(() => h.close());
  const referrer = await h.register(deviceHash('a'));
  const friend = await h.register(deviceHash('b'));
  await h.request('POST', '/referral/apply', {
    body: { user_id: friend.user_id, code: referrer.referral_code }
  });
  const codes = await makeCodes(h, 'weekly', 2);

  const first = await h.request('POST', '/redeem', { body: { user_id: friend.user_id, code: codes[0] } });
  const second = await h.request('POST', '/redeem', { body: { user_id: friend.user_id, code: codes[1] } });

  assert.equal(first.body.referral_reward_days, 7);
  assert.equal(second.body.referral_reward_days, 0);
  const referrerRow = h.db.get('SELECT premium_until FROM users WHERE user_id = ?', referrer.user_id);
  assert.equal(referrerRow.premium_until, h.clock.now() + 7 * h.DAY_MS);
});

test('referral rewards are capped at 30 days per Lagos month', async (t) => {
  const h = await createHarness();
  t.after(() => h.close());
  const referrer = await h.register(deviceHash('a'));
  const friends = [];
  for (const letter of ['b', 'c', 'd', 'e', 'f', '0']) {
    const friend = await h.register(deviceHash(letter));
    const applied = await h.request('POST', '/referral/apply', {
      body: { user_id: friend.user_id, code: referrer.referral_code }
    });
    assert.equal(applied.status, 200);
    friends.push(friend);
  }
  const codes = await makeCodes(h, 'weekly', 6);

  const rewards = [];
  for (let i = 0; i < friends.length; i += 1) {
    const res = await h.request('POST', '/redeem', {
      body: { user_id: friends[i].user_id, code: codes[i] }
    });
    assert.equal(res.status, 200);
    rewards.push(res.body.referral_reward_days);
  }

  assert.deepEqual(rewards, [7, 7, 7, 7, 2, 0]);
  const referrerRow = h.db.get('SELECT premium_until FROM users WHERE user_id = ?', referrer.user_id);
  assert.equal(referrerRow.premium_until, h.clock.now() + 30 * h.DAY_MS);
  const status = await h.request('GET', `/referral/status/${referrer.user_id}`);
  assert.equal(status.body.days_earned_this_month, 30);
  assert.equal(status.body.days_left_this_month, 0);
});

test('the reward cap resets in a new Lagos month', async (t) => {
  const h = await createHarness({ startAt: Date.UTC(2026, 0, 30, 9, 0, 0) });
  t.after(() => h.close());
  const referrer = await h.register(deviceHash('a'));
  const friend = await h.register(deviceHash('b'));
  await h.request('POST', '/referral/apply', {
    body: { user_id: friend.user_id, code: referrer.referral_code }
  });
  const codes = await makeCodes(h, 'weekly', 1);
  const first = await h.request('POST', '/redeem', { body: { user_id: friend.user_id, code: codes[0] } });
  assert.equal(first.body.referral_reward_days, 7);

  h.clock.advance(3 * h.DAY_MS);
  const status = await h.request('GET', `/referral/status/${referrer.user_id}`);
  assert.equal(status.body.days_earned_this_month, 0);
  assert.equal(status.body.days_left_this_month, 30);
});

test('a daily pass cannot be redeemed while the flag is off', async (t) => {
  const h = await createHarness();
  t.after(() => h.close());
  await h.register(deviceHash('a'));

  const created = await h.admin('POST', '/codes', { plan: 'daily', count: 1 });
  assert.equal(created.status, 400);
  assert.equal(created.body.code, 'plan_disabled');
});
