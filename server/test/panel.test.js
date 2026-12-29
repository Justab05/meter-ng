'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');

const { createHarness } = require('./helpers');
const { PANEL_CSP } = require('../routes/panel');

test('the panel loads without a key and is plain HTML', async (t) => {
  const h = await createHarness();
  t.after(() => h.close());

  const res = await h.request('GET', '/admin/panel');

  assert.equal(res.status, 200);
  assert.match(res.text, /^<!doctype html>/i);
  assert.match(res.text, /Meter NG admin/);
  assert.ok(res.text.length < 32 * 1024, 'the page should stay small enough to load on a phone');
});

test('the panel has every button the brief asks for', async (t) => {
  const h = await createHarness();
  t.after(() => h.close());

  const { text } = await h.request('GET', '/admin/panel');

  for (const label of ['Stats', 'Generate codes', 'Grant premium', 'Backup now', 'Who am I']) {
    assert.ok(text.includes(label), `missing button: ${label}`);
  }
  for (const id of ['stats', 'codes', 'premium', 'backup', 'whoami', 'unlock', 'forget']) {
    assert.ok(text.includes(`id="${id}"`), `missing element id: ${id}`);
  }
  assert.match(text, /type="password"/, 'the key field must be masked');
  assert.match(text, /autocomplete="off"/);
});

test('the panel keeps the key in memory only and sends it as x-admin-key', async (t) => {
  const h = await createHarness();
  t.after(() => h.close());

  const { text } = await h.request('GET', '/admin/panel');

  assert.match(text, /x-admin-key/);
  assert.doesNotMatch(text, /localStorage/);
  assert.doesNotMatch(text, /sessionStorage/);
  assert.doesNotMatch(text, /document\.cookie/);
  assert.doesNotMatch(text, /indexedDB/);
  assert.match(text, /var adminKey = null/);
});

test('the panel contains no secret and no external resource', async (t) => {
  const h = await createHarness();
  t.after(() => h.close());

  const { text } = await h.request('GET', '/admin/panel');

  assert.equal(text.includes(h.config.adminKey), false, 'the admin key must not be in the page');
  assert.equal(text.includes(h.config.backupEncryptionKey), false);
  assert.equal(/https?:\/\//.test(text), false, 'no external URLs');
  assert.equal(/<link\b/i.test(text), false, 'no external stylesheet');
  assert.equal(/<script[^>]+src=/i.test(text), false, 'no external script');
  assert.equal(/\bsrc=/.test(text), false, 'no src attribute at all');
  assert.equal(/url\(/i.test(text), false, 'no css url()');
  assert.equal(/eval\(/.test(text), false, 'no eval');
});

test('the panel is served with a tight content security policy', async (t) => {
  const h = await createHarness();
  t.after(() => h.close());

  const res = await fetch(`${h.baseUrl}/admin/panel`);
  const csp = res.headers.get('content-security-policy');

  assert.equal(res.status, 200);
  assert.equal(csp, PANEL_CSP);
  assert.match(csp, /default-src 'none'/);
  assert.match(csp, /script-src 'unsafe-inline'/);
  assert.match(csp, /connect-src 'self'/);
  assert.doesNotMatch(csp, /unsafe-eval/);
  assert.equal(res.headers.get('cache-control'), 'no-store');
  assert.match(res.headers.get('content-type'), /text\/html/);
});

test('the panel does nothing without a key: every admin API still refuses', async (t) => {
  const h = await createHarness();
  t.after(() => h.close());

  for (const [method, path] of [
    ['GET', '/admin/stats'],
    ['GET', '/admin/whoami'],
    ['POST', '/admin/codes'],
    ['POST', '/admin/premium'],
    ['POST', '/admin/backup-now']
  ]) {
    const res = await h.request(method, path, { body: method === 'POST' ? {} : undefined });
    assert.equal(res.status, 401, `${method} ${path} should need the key`);
    assert.equal(res.body.code, 'unauthorized');
  }
});

test('the panel buttons call the real endpoints', async (t) => {
  const h = await createHarness();
  t.after(() => h.close());

  const { text } = await h.request('GET', '/admin/panel');

  for (const path of ['/admin/stats', '/admin/codes', '/admin/premium', '/admin/backup-now', '/admin/whoami']) {
    assert.ok(text.includes(path), `the page never calls ${path}`);
  }
});
