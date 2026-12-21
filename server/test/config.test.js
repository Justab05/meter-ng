'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const path = require('node:path');

const { loadConfig } = require('../config');

const BASE = {
  ADMIN_KEY: 'test-admin-key-0123456789abcdef',
  BACKUP_ENCRYPTION_KEY: 'test-backup-key-0123456789abcdef',
  DB_PATH: '/tmp/mng-config-test/db.sqlite',
  BACKUP_DIR: '/tmp/mng-config-test/backups'
};

function load(overrides) {
  return loadConfig({ ...BASE, ...overrides });
}

test('config refuses to start without the admin key or the backup key', () => {
  assert.throws(() => loadConfig({}), /ADMIN_KEY, BACKUP_ENCRYPTION_KEY/);
  assert.throws(() => load({ ADMIN_KEY: undefined }), /ADMIN_KEY/);
  assert.throws(() => load({ BACKUP_ENCRYPTION_KEY: '' }), /BACKUP_ENCRYPTION_KEY/);
});

test('config refuses production without Telegram', () => {
  assert.throws(
    () => load({ NODE_ENV: 'production' }),
    /TELEGRAM_BOT_TOKEN, TELEGRAM_CHAT_ID/
  );
  assert.throws(
    () => load({ NODE_ENV: 'production', TELEGRAM_BOT_TOKEN: 'token' }),
    /TELEGRAM_CHAT_ID/
  );
  assert.throws(
    () => load({ NODE_ENV: 'production', TELEGRAM_CHAT_ID: 'chat' }),
    /TELEGRAM_BOT_TOKEN/
  );
});

test('config accepts production with Telegram set', () => {
  const config = load({
    NODE_ENV: 'production',
    TELEGRAM_BOT_TOKEN: '123456:test-token',
    TELEGRAM_CHAT_ID: '123456'
  });

  assert.equal(config.isProduction, true);
  assert.equal(config.telegramBotToken, '123456:test-token');
  assert.equal(config.telegramChatId, '123456');
});

test('config allows development without Telegram', () => {
  const config = load({ NODE_ENV: 'development' });

  assert.equal(config.isProduction, false);
  assert.equal(config.telegramBotToken, '');
});

test('per-IP limits are generous by default and per-user limits stay tight', () => {
  const config = load({});

  assert.equal(config.rateLimitMax, 600);
  assert.equal(config.referralMaxGuessesPerIpPerDay, 200);
  assert.equal(config.recoveryMaxAttemptsPerIpPerDay, 60);
  assert.equal(config.referralMaxGuessesPerDay, 5);
});

test('every limit can be overridden from the environment', () => {
  const config = load({
    RATE_LIMIT_MAX: '900',
    REFERRAL_MAX_GUESSES_PER_IP_PER_DAY: '150',
    RECOVERY_MAX_ATTEMPTS_PER_IP_PER_DAY: '40',
    REFERRAL_MAX_GUESSES_PER_DAY: '7'
  });

  assert.equal(config.rateLimitMax, 900);
  assert.equal(config.referralMaxGuessesPerIpPerDay, 150);
  assert.equal(config.recoveryMaxAttemptsPerIpPerDay, 40);
  assert.equal(config.referralMaxGuessesPerDay, 7);
});

test('the database and backup paths resolve outside the code folder by default', () => {
  const config = loadConfig({ ...BASE, DB_PATH: undefined, BACKUP_DIR: undefined });

  assert.equal(config.dbPath, path.resolve('/home/instapod/data/meter-ng.db'));
  assert.equal(config.backupDir, path.resolve('/home/instapod/backups'));
  assert.equal(config.dbPath.startsWith(path.resolve(__dirname, '..')), false);
});
