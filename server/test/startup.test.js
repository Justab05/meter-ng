'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');

const { isNodeTooOld, describeStartup, MIN_NODE_VERSION } = require('../startup');

const CONFIG = {
  dbPath: '/home/instapod/data/meter-ng.db',
  backupDir: '/home/instapod/backups',
  backupKeep: 7,
  telegramBotToken: '123456:token',
  telegramChatId: '123456',
  trustProxy: '1',
  isProduction: true
};

test('Node older than 22.13 is flagged', () => {
  assert.equal(MIN_NODE_VERSION, '22.13.0');
  assert.equal(isNodeTooOld('20.11.1'), true);
  assert.equal(isNodeTooOld('22.12.9'), true);
  assert.equal(isNodeTooOld('22.13.0'), false);
  assert.equal(isNodeTooOld('23.4.0'), false);
  assert.equal(isNodeTooOld('24.22.3'), false);
});

test('startup lines report node, paths, Telegram and trust proxy', () => {
  const info = describeStartup({ config: CONFIG, nodeVersion: '24.22.3', driver: 'node:sqlite' });
  const text = info.lines.join('\n');

  assert.match(text, /Meter NG server 1\.0\.0/);
  assert.match(text, /node 24\.22\.3/);
  assert.match(text, /sqlite driver: node:sqlite/);
  assert.match(text, /database: \/home\/instapod\/data\/meter-ng\.db/);
  assert.match(text, /backups: \/home\/instapod\/backups \(keep 7\)/);
  assert.match(text, /telegram: configured/);
  assert.match(text, /trust proxy: 1/);
  assert.match(text, /env: production/);
  assert.deepEqual(info.warnings, []);
});

test('a missing Telegram configuration is called out and an old Node warns', () => {
  const info = describeStartup({
    config: { ...CONFIG, telegramBotToken: '', telegramChatId: '' },
    nodeVersion: '22.12.0'
  });
  const text = info.lines.join('\n');

  assert.match(text, /telegram: NOT configured/);
  assert.equal(info.telegramConfigured, false);
  assert.equal(info.nodeTooOld, true);
  assert.equal(info.warnings.length, 1);
  assert.match(info.warnings[0], /older than 22\.13\.0/);
});
