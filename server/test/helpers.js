'use strict';

const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');

const { loadConfig } = require('../config');
const { openDatabase } = require('../db');
const { createClock } = require('../clock');
const { createBackupManager } = require('../backup');
const { createApp } = require('../app');
const { DAY_MS } = require('../time');

// 15 January 2026, 10:00 in Lagos.
const START = Date.UTC(2026, 0, 15, 9, 0, 0);

const silent = { log() {}, warn() {}, error() {} };

function deviceHash(char) {
  return char.repeat(64);
}

async function createHarness(options = {}) {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'mng-test-'));
  const env = {
    ADMIN_KEY: 'test-admin-key-0123456789',
    BACKUP_ENCRYPTION_KEY: 'test-backup-key-0123456789abcdef',
    DB_PATH: path.join(dir, 'data', 'meter-ng.db'),
    BACKUP_DIR: path.join(dir, 'backups'),
    TELEGRAM_BOT_TOKEN: 'test-bot-token',
    TELEGRAM_CHAT_ID: 'test-chat-id',
    ...(options.env || {})
  };
  const config = loadConfig(env);
  const db = openDatabase(config.dbPath, { driver: config.sqliteDriver });
  const clock = createClock({ startAt: options.startAt || START });
  const alerts = [];
  const documents = [];
  const notifier = {
    enabled: false,
    alert: async (text) => {
      alerts.push(text);
      return { skipped: true };
    },
    sendDocument: async (file, caption, name) => {
      documents.push({ file, caption, name });
      return { skipped: true };
    }
  };
  const backups = createBackupManager({ db, config, clock, notifier, logger: silent });
  const app = createApp({ config, db, clock, notifier, backups, logger: silent });

  let server = null;
  await new Promise((resolve) => {
    server = app.listen(0, '127.0.0.1', resolve);
  });
  const baseUrl = `http://127.0.0.1:${server.address().port}`;

  async function request(method, urlPath, { body, headers } = {}) {
    const response = await fetch(baseUrl + urlPath, {
      method,
      headers: { 'content-type': 'application/json', ...(headers || {}) },
      body: body === undefined ? undefined : JSON.stringify(body)
    });
    const text = await response.text();
    let json = null;
    try {
      json = text ? JSON.parse(text) : null;
    } catch {
      json = null;
    }
    return { status: response.status, body: json, text };
  }

  async function register(hash = deviceHash('a'), extra = {}) {
    const result = await request('POST', '/register', {
      body: { device_hash: hash, app_version: '0.1.0-field', consent: true, ...extra }
    });
    if (result.status !== 200) {
      throw new Error(`register failed: ${result.status} ${result.text}`);
    }
    return result.body;
  }

  async function admin(method, urlPath, body) {
    return request(method, `/admin${urlPath}`, {
      body,
      headers: { 'x-admin-key': config.adminKey }
    });
  }

  async function close() {
    backups.stop();
    await new Promise((resolve) => server.close(resolve));
    try {
      db.close();
    } catch {
      /* already closed */
    }
    fs.rmSync(dir, { recursive: true, force: true });
  }

  return {
    dir,
    config,
    db,
    clock,
    alerts,
    documents,
    notifier,
    backups,
    app,
    request,
    register,
    admin,
    close,
    baseUrl,
    DAY_MS
  };
}

module.exports = { createHarness, deviceHash, START, silent };
