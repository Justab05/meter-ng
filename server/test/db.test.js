'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');

const { openDatabase, loadDriver, DRIVERS, isNodeSqliteAvailable } = require('../db');
const { loadConfig } = require('../config');

function betterSqlite3Available() {
  try {
    require('better-sqlite3');
    return true;
  } catch {
    return false;
  }
}

function tempDb(name) {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'mng-driver-'));
  return { dir, file: path.join(dir, `${name}.db`) };
}

test('the default driver is one of the supported names', () => {
  const driver = loadDriver('auto');
  assert.ok(DRIVERS.includes(driver.name));
  assert.equal(typeof driver.open, 'function');
});

test('an unknown driver name is refused', () => {
  assert.throws(() => loadDriver('sqlite3'), (err) => err.code === 'BAD_SQLITE_DRIVER');
});

test('the built-in node:sqlite driver can be forced when it exists', (t) => {
  if (!isNodeSqliteAvailable()) return t.skip('node:sqlite is not available in this Node build');

  const { file } = tempDb('node');
  const db = openDatabase(file, { driver: 'node:sqlite' });
  try {
    assert.equal(db.driver, 'node:sqlite');
    db.exec('CREATE TABLE t (a INTEGER)');
    db.run('INSERT INTO t (a) VALUES (?)', 7);
    assert.equal(db.get('SELECT a FROM t').a, 7);
  } finally {
    db.close();
  }
});

test('the better-sqlite3 fallback runs the same queries when it is installed', (t) => {
  if (!betterSqlite3Available()) return t.skip('better-sqlite3 is not installed');

  const { dir, file } = tempDb('bs3');
  const db = openDatabase(file, { driver: 'better-sqlite3' });
  try {
    assert.equal(db.driver, 'better-sqlite3');
    db.exec('CREATE TABLE t (a INTEGER)');
    db.run('INSERT INTO t (a) VALUES (?)', 42);
    assert.equal(db.get('SELECT a FROM t').a, 42);
    assert.equal(db.get('SELECT COUNT(*) AS c FROM t').c, 1);

    db.snapshotTo(path.join(dir, 'snapshot.db'));
    assert.ok(fs.statSync(path.join(dir, 'snapshot.db')).size > 0);
  } finally {
    db.close();
  }
});

test('SQLITE_DRIVER is read from the environment and validated', () => {
  const base = {
    ADMIN_KEY: 'test-admin-key-0123456789abcdef',
    BACKUP_ENCRYPTION_KEY: 'test-backup-key-0123456789abcdef'
  };
  assert.equal(loadConfig({ ...base }).sqliteDriver, 'auto');
  assert.equal(loadConfig({ ...base, SQLITE_DRIVER: 'better-sqlite3' }).sqliteDriver, 'better-sqlite3');
  assert.throws(() => loadConfig({ ...base, SQLITE_DRIVER: 'mysql' }), /SQLITE_DRIVER/);
});

test('the startup banner warns when node:sqlite is missing', () => {
  const { describeStartup } = require('../startup');
  const info = describeStartup({
    config: {
      dbPath: '/tmp/x.db',
      backupDir: '/tmp/backups',
      backupKeep: 7,
      telegramBotToken: 't',
      telegramChatId: 'c',
      trustProxy: '1',
      isProduction: false
    },
    nodeVersion: '22.13.1',
    driver: 'better-sqlite3',
    nodeSqliteAvailable: false
  });

  assert.match(info.lines.join('\n'), /sqlite driver: better-sqlite3/);
  assert.equal(info.warnings.length, 1);
  assert.match(info.warnings[0], /node:sqlite is not available/);
  assert.match(info.warnings[0], /better-sqlite3/);
});
