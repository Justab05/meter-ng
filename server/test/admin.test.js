'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');

const { createHarness, deviceHash } = require('./helpers');

test('admin endpoints refuse a missing or wrong key', async (t) => {
  const h = await createHarness();
  t.after(() => h.close());

  const missing = await h.request('GET', '/admin/stats');
  assert.equal(missing.status, 401);
  assert.equal(missing.body.code, 'unauthorized');

  const wrong = await h.request('GET', '/admin/stats', { headers: { 'x-admin-key': 'wrong-key' } });
  assert.equal(wrong.status, 401);
  assert.equal(wrong.body.code, 'unauthorized');
  assert.equal(wrong.body.users, undefined);

  const ok = await h.admin('GET', '/stats');
  assert.equal(ok.status, 200);
});

test('activation codes are generated in the MNG-XXXX-XXXX-XXXX shape', async (t) => {
  const h = await createHarness();
  t.after(() => h.close());

  const res = await h.admin('POST', '/codes', { plan: 'monthly', count: 3 });

  assert.equal(res.status, 200);
  assert.equal(res.body.days, 30);
  assert.equal(res.body.codes.length, 3);
  for (const code of res.body.codes) {
    assert.match(code, /^MNG-[2-9A-HJ-KM-NP-Z]{4}(-[2-9A-HJ-KM-NP-Z]{4}){2}$/);
  }
  assert.equal(h.db.get('SELECT COUNT(*) AS c FROM codes').c, 3);
});

test('codes reject a bad plan or count', async (t) => {
  const h = await createHarness();
  t.after(() => h.close());

  const badPlan = await h.admin('POST', '/codes', { plan: 'yearly', count: 1 });
  assert.equal(badPlan.status, 400);
  assert.equal(badPlan.body.code, 'invalid_plan');

  const badCount = await h.admin('POST', '/codes', { plan: 'weekly', count: 0 });
  assert.equal(badCount.status, 400);
  assert.equal(badCount.body.code, 'invalid_count');
});

test('an admin can grant premium days', async (t) => {
  const h = await createHarness();
  t.after(() => h.close());
  const account = await h.register(deviceHash('a'));

  const res = await h.admin('POST', '/premium', { user_id: account.user_id, days: 5 });

  assert.equal(res.status, 200);
  assert.equal(res.body.premium_until, h.clock.now() + 5 * h.DAY_MS);
  assert.equal(res.body.status.status, 'premium');
});

test('stats reports users, codes and referrals', async (t) => {
  const h = await createHarness();
  t.after(() => h.close());
  const referrer = await h.register(deviceHash('a'));
  const friend = await h.register(deviceHash('b'));
  await h.request('POST', '/referral/apply', {
    body: { user_id: friend.user_id, code: referrer.referral_code }
  });
  await h.admin('POST', '/codes', { plan: 'weekly', count: 2 });
  await h.admin('POST', '/premium', { user_id: friend.user_id, days: 3 });

  const res = await h.admin('GET', '/stats');

  assert.equal(res.status, 200);
  assert.equal(res.body.users.total, 2);
  assert.equal(res.body.users.premium, 1);
  assert.equal(res.body.users.trial, 1);
  assert.equal(res.body.codes.unused, 2);
  assert.equal(res.body.referrals.joined, 1);
  assert.equal(res.body.driver, 'node:sqlite');
});

test('admin referrals lists who referred whom', async (t) => {
  const h = await createHarness();
  t.after(() => h.close());
  const referrer = await h.register(deviceHash('a'));
  const friend = await h.register(deviceHash('b'));
  await h.request('POST', '/referral/apply', {
    body: { user_id: friend.user_id, code: referrer.referral_code }
  });

  const res = await h.admin('GET', '/referrals');

  assert.equal(res.status, 200);
  assert.equal(res.body.referrers.length, 1);
  assert.equal(res.body.referrers[0].user_id, referrer.user_id);
  assert.equal(res.body.referrers[0].joined, 1);
  assert.equal(res.body.referrers[0].paid, 0);
});

test('deleting a test user removes the account', async (t) => {
  const h = await createHarness();
  t.after(() => h.close());
  const account = await h.register(deviceHash('a'));

  const res = await h.admin('DELETE', `/user/${account.user_id}`);
  assert.equal(res.status, 200);
  assert.equal(res.body.deleted, account.user_id);

  const after = await h.request('GET', `/user/${account.user_id}`);
  assert.equal(after.status, 404);
  assert.equal(h.db.get('SELECT COUNT(*) AS c FROM users').c, 0);
});

test('backup-now writes an encrypted file', async (t) => {
  const h = await createHarness();
  t.after(() => h.close());
  await h.register(deviceHash('a'));

  const res = await h.admin('POST', '/backup-now');

  assert.equal(res.status, 200);
  assert.equal(res.body.ok, true);
  assert.equal(res.body.reason, 'admin');
  assert.ok(res.body.bytes > 100);
  assert.equal(h.backups.listBackups().length, 1);
});

test('whoami reports the client IP and the forwarded-for header', async (t) => {
  const h = await createHarness();
  t.after(() => h.close());

  const noHeader = await h.admin('GET', '/whoami');
  assert.equal(noHeader.status, 200);
  assert.equal(noHeader.body.forwarded_for, null);
  assert.equal(noHeader.body.trust_proxy, 1);
  assert.match(noHeader.body.ip, /127\.0\.0\.1|::1/);
  assert.match(noHeader.body.hint, /No x-forwarded-for header/);

  const proxied = await h.request('GET', '/admin/whoami', {
    headers: {
      'x-admin-key': h.config.adminKey,
      'x-forwarded-for': '203.0.113.9, 198.51.100.7'
    }
  });
  assert.equal(proxied.status, 200);
  assert.equal(proxied.body.forwarded_for, '203.0.113.9, 198.51.100.7');
  assert.equal(proxied.body.ip, '198.51.100.7');
  assert.equal(proxied.body.trust_proxy, 1);
  assert.match(proxied.body.hint, /TRUST_PROXY matches/);

  const unauthorised = await h.request('GET', '/admin/whoami');
  assert.equal(unauthorised.status, 401);
});
