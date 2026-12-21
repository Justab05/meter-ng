'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const zlib = require('node:zlib');

const { encryptBuffer, decryptBuffer, MAGIC } = require('../backup');
const { createHarness, deviceHash } = require('./helpers');

const SECRET = 'test-backup-key-0123456789abcdef';

test('encrypt then decrypt returns the original bytes', () => {
  const plain = Buffer.from('meter ng backup payload', 'utf8');
  const encrypted = encryptBuffer(plain, SECRET);

  assert.equal(encrypted.subarray(0, MAGIC.length).toString(), 'MNGBAK01');
  assert.notEqual(encrypted.subarray(MAGIC.length).includes(plain), true);
  assert.deepEqual(decryptBuffer(encrypted, SECRET), plain);
});

test('a wrong key or a tampered file is rejected', () => {
  const encrypted = encryptBuffer(Buffer.from('payload'), SECRET);

  assert.throws(() => decryptBuffer(encrypted, 'another-key-0123456789abcdef'), /authenticate/);

  const tampered = Buffer.from(encrypted);
  tampered[tampered.length - 1] ^= 0xff;
  assert.throws(() => decryptBuffer(tampered, SECRET), /authenticate/);

  assert.throws(() => decryptBuffer(Buffer.alloc(64, 0x41), SECRET), /magic/);
  assert.throws(() => decryptBuffer(Buffer.from('tiny'), SECRET), /too short/);
});

test('a backup file decrypts into a working database', async (t) => {
  const h = await createHarness();
  t.after(() => h.close());
  await h.register(deviceHash('a'));
  await h.register(deviceHash('b'));

  const result = await h.backups.run('test');
  assert.equal(result.ok, true);
  assert.ok(fs.existsSync(result.file));
  assert.equal(h.documents.length, 1);

  const payload = fs.readFileSync(result.file);
  const sqliteBytes = zlib.gunzipSync(decryptBuffer(payload, SECRET));
  const restored = path.join(h.dir, 'restored.db');
  fs.writeFileSync(restored, sqliteBytes);

  const { DatabaseSync } = require('node:sqlite');
  const db = new DatabaseSync(restored, { readOnly: true });
  assert.equal(db.prepare('SELECT COUNT(*) AS c FROM users').get().c, 2);
  const row = db.prepare('SELECT referral_code FROM users LIMIT 1').get();
  assert.equal(row.referral_code.length, 7);
  db.close();
});

test('old backups are rotated so only the newest are kept', async (t) => {
  const h = await createHarness({ env: { BACKUP_KEEP: '3' } });
  t.after(() => h.close());
  await h.register(deviceHash('a'));

  for (let i = 0; i < 5; i += 1) {
    await h.backups.run(`run${i}`);
    h.clock.advance(60 * 60 * 1000);
  }

  const kept = h.backups.listBackups();
  assert.equal(kept.length, 3);
  assert.equal(kept.some((entry) => entry.name.includes('run0')), false);
  assert.equal(kept.some((entry) => entry.name.includes('run4')), true);
});

test('a startup backup runs when the last one is stale', async (t) => {
  const h = await createHarness();
  t.after(() => h.close());
  await h.register(deviceHash('a'));

  const first = await h.backups.runOnStartupIfStale();
  assert.equal(first.ran, true);
  assert.equal(h.backups.listBackups().length, 1);

  h.clock.advance(2 * 60 * 60 * 1000);
  const second = await h.backups.runOnStartupIfStale();
  assert.equal(second.ran, false);

  h.clock.advance(27 * 60 * 60 * 1000);
  const third = await h.backups.runOnStartupIfStale();
  assert.equal(third.ran, true);
});

test('premium changes are debounced to one backup an hour', async (t) => {
  const h = await createHarness();
  t.after(() => h.close());
  await h.register(deviceHash('a'));

  await h.backups.run('manual');
  assert.equal(h.backups.listBackups().length, 1);

  const scheduled = h.backups.requestDebounced('premium-change');
  assert.equal(scheduled.scheduled, true);
  assert.ok(scheduled.in_ms > 0);

  const pending = h.backups.requestDebounced('premium-change');
  assert.equal(pending.already_pending, true);

  h.clock.advance(60 * 60 * 1000 + 1000);
  const started = h.backups.requestDebounced('premium-change');
  assert.equal(started.started, true);
  await new Promise((resolve) => setTimeout(resolve, 150));
  assert.equal(h.backups.listBackups().length, 2);
});
