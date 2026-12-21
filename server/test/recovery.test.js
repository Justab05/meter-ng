'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const crypto = require('node:crypto');

const { createHarness, deviceHash } = require('./helpers');

function sha256(value) {
  return crypto.createHash('sha256').update(value).digest('hex');
}

async function createCode(h, userId) {
  const res = await h.request('POST', '/recovery/create', { body: { user_id: userId } });
  assert.equal(res.status, 200);
  return res.body.recovery_code;
}

function claim(h, recoveryCode, newDeviceHash) {
  return h.request('POST', '/recovery/claim', {
    body: { recovery_code: recoveryCode, new_device_hash: newDeviceHash }
  });
}

test('a recovery code is shown once and only its hash is stored', async (t) => {
  const h = await createHarness();
  t.after(() => h.close());
  const account = await h.register(deviceHash('a'));

  const code = await createCode(h, account.user_id);

  assert.match(code, /^[2-9A-HJ-KM-NP-Z]{4}(-[2-9A-HJ-KM-NP-Z]{4}){3}$/);
  const rows = h.db.all('SELECT code_hash FROM recovery_codes');
  assert.equal(rows.length, 1);
  assert.equal(rows[0].code_hash, sha256(code.replace(/-/g, '')));
  assert.notEqual(rows[0].code_hash, code);
  const dump = JSON.stringify(rows);
  assert.equal(dump.includes(code.replace(/-/g, '')), false);
});

test('claiming moves the account to a new device hash', async (t) => {
  const h = await createHarness();
  t.after(() => h.close());
  const account = await h.register(deviceHash('a'));
  const code = await createCode(h, account.user_id);

  const res = await claim(h, code, deviceHash('b'));

  assert.equal(res.status, 200);
  assert.equal(res.body.status.user_id, account.user_id);
  assert.equal(res.body.status.status, 'trial');

  const samePhone = await h.register(deviceHash('b'));
  assert.equal(samePhone.user_id, account.user_id);

  const oldPhone = await h.register(deviceHash('a'));
  assert.notEqual(oldPhone.user_id, account.user_id);
  assert.equal(h.db.get('SELECT COUNT(*) AS c FROM users').c, 2);
});

test('a recovery code works only once', async (t) => {
  const h = await createHarness();
  t.after(() => h.close());
  const account = await h.register(deviceHash('a'));
  const code = await createCode(h, account.user_id);

  assert.equal((await claim(h, code, deviceHash('b'))).status, 200);
  const again = await claim(h, code, deviceHash('c'));

  assert.equal(again.status, 409);
  assert.equal(again.body.code, 'recovery_code_used');
});

test('an account can only move once every 30 days', async (t) => {
  const h = await createHarness();
  t.after(() => h.close());
  const account = await h.register(deviceHash('a'));
  const firstCode = await createCode(h, account.user_id);
  assert.equal((await claim(h, firstCode, deviceHash('b'))).status, 200);

  const secondCode = await createCode(h, account.user_id);
  h.clock.advance(29 * h.DAY_MS);
  const tooSoon = await claim(h, secondCode, deviceHash('c'));
  assert.equal(tooSoon.status, 429);
  assert.equal(tooSoon.body.code, 'recovery_cooldown');

  h.clock.advance(2 * h.DAY_MS);
  const allowed = await claim(h, secondCode, deviceHash('c'));
  assert.equal(allowed.status, 200);
});

test('claiming refuses a phone that already has an account', async (t) => {
  const h = await createHarness();
  t.after(() => h.close());
  const account = await h.register(deviceHash('a'));
  await h.register(deviceHash('b'));
  const code = await createCode(h, account.user_id);

  const res = await claim(h, code, deviceHash('b'));

  assert.equal(res.status, 409);
  assert.equal(res.body.code, 'device_in_use');
});

test('creating a new recovery code invalidates the old one', async (t) => {
  const h = await createHarness();
  t.after(() => h.close());
  const account = await h.register(deviceHash('a'));

  const first = await createCode(h, account.user_id);
  const second = await createCode(h, account.user_id);

  const old = await claim(h, first, deviceHash('b'));
  assert.equal(old.status, 404);
  assert.equal(old.body.code, 'recovery_code_invalid');

  const fresh = await claim(h, second, deviceHash('b'));
  assert.equal(fresh.status, 200);
});

test('an unknown recovery code is refused and counted against the IP', async (t) => {
  const h = await createHarness({ env: { RECOVERY_MAX_ATTEMPTS_PER_IP_PER_DAY: '2' } });
  t.after(() => h.close());

  const first = await claim(h, 'ZZZZ-ZZZZ-ZZZZ-ZZZZ', deviceHash('b'));
  assert.equal(first.status, 404);
  const second = await claim(h, 'ZZZZ-ZZZZ-ZZZZ-ZZZZ', deviceHash('b'));
  assert.equal(second.status, 404);
  const blocked = await claim(h, 'ZZZZ-ZZZZ-ZZZZ-ZZZZ', deviceHash('b'));

  assert.equal(blocked.status, 429);
  assert.equal(blocked.body.code, 'recovery_attempt_limit');
});
