'use strict';

const fs = require('node:fs');
const path = require('node:path');

const SCHEMA = `
CREATE TABLE IF NOT EXISTS users (
  user_id             TEXT PRIMARY KEY,
  device_hash         TEXT NOT NULL UNIQUE,
  referral_code       TEXT NOT NULL UNIQUE,
  referred_by         TEXT,
  referral_status     TEXT NOT NULL DEFAULT 'none',
  referral_applied_at INTEGER,
  trial_start         INTEGER NOT NULL,
  trial_bonus_days    INTEGER NOT NULL DEFAULT 0,
  trial_end           INTEGER NOT NULL,
  premium_until       INTEGER NOT NULL DEFAULT 0,
  last_plan           TEXT,
  app_version         TEXT,
  created_at          INTEGER NOT NULL,
  last_seen_at        INTEGER,
  last_recovery_at    INTEGER NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS idx_users_referred_by ON users(referred_by);
CREATE INDEX IF NOT EXISTS idx_users_referral_code ON users(referral_code);

CREATE TABLE IF NOT EXISTS codes (
  code       TEXT PRIMARY KEY,
  plan       TEXT NOT NULL,
  days       INTEGER NOT NULL,
  created_at INTEGER NOT NULL,
  used_by    TEXT,
  used_at    INTEGER
);
CREATE INDEX IF NOT EXISTS idx_codes_used_by ON codes(used_by);

CREATE TABLE IF NOT EXISTS referral_rewards (
  id          INTEGER PRIMARY KEY AUTOINCREMENT,
  referrer_id TEXT NOT NULL,
  referred_id TEXT NOT NULL UNIQUE,
  days        INTEGER NOT NULL,
  month_key   TEXT NOT NULL,
  created_at  INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_rewards_referrer_month ON referral_rewards(referrer_id, month_key);

CREATE TABLE IF NOT EXISTS recovery_codes (
  code_hash  TEXT PRIMARY KEY,
  user_id    TEXT NOT NULL,
  created_at INTEGER NOT NULL,
  used_at    INTEGER
);
CREATE INDEX IF NOT EXISTS idx_recovery_user ON recovery_codes(user_id);

CREATE TABLE IF NOT EXISTS attempts (
  scope TEXT NOT NULL,
  day   TEXT NOT NULL,
  count INTEGER NOT NULL DEFAULT 0,
  PRIMARY KEY (scope, day)
);

CREATE TABLE IF NOT EXISTS events (
  id         INTEGER PRIMARY KEY AUTOINCREMENT,
  user_id    TEXT,
  type       TEXT NOT NULL,
  created_at INTEGER NOT NULL,
  detail     TEXT
);
CREATE INDEX IF NOT EXISTS idx_events_user ON events(user_id);

CREATE TABLE IF NOT EXISTS meta (
  key   TEXT PRIMARY KEY,
  value TEXT
);
`;

const DRIVERS = ['auto', 'node:sqlite', 'better-sqlite3'];

function openNodeSqlite(file) {
  const { DatabaseSync } = require('node:sqlite');
  return { raw: new DatabaseSync(file), name: 'node:sqlite' };
}

function openBetterSqlite3(file) {
  const BetterSqlite3 = require('better-sqlite3');
  return { raw: new BetterSqlite3(file), name: 'better-sqlite3' };
}

/**
 * Node's built-in node:sqlite needs 22.13 or newer. When it is missing, the
 * prebuilt better-sqlite3 binary is used instead. SQLITE_DRIVER forces one
 * driver, which is how the fallback is tested.
 */
function loadDriver(preferred = 'auto') {
  if (!DRIVERS.includes(preferred)) {
    const error = new Error(`SQLITE_DRIVER must be one of: ${DRIVERS.join(', ')}`);
    error.code = 'BAD_SQLITE_DRIVER';
    throw error;
  }

  const attempts =
    preferred === 'better-sqlite3'
      ? [['better-sqlite3', openBetterSqlite3]]
      : preferred === 'node:sqlite'
        ? [['node:sqlite', openNodeSqlite]]
        : [
            ['node:sqlite', openNodeSqlite],
            ['better-sqlite3', openBetterSqlite3]
          ];

  const errors = [];
  for (const [name, open] of attempts) {
    try {
      const opened = open(':memory:');
      opened.raw.close();
      return { name, open: (file) => open(file).raw };
    } catch (err) {
      errors.push(`${name}: ${err.message.split('\n')[0]}`);
    }
  }

  const error = new Error(
    'No SQLite driver available. Use Node 22.13 or newer (built-in node:sqlite), ' +
      'or install the optional better-sqlite3 package so its prebuilt binary is present. ' +
      `Tried: ${errors.join(' | ')}`
  );
  error.code = 'NO_SQLITE_DRIVER';
  throw error;
}

function quotePath(file) {
  return `'${String(file).replace(/'/g, "''")}'`;
}

/**
 * Thin wrapper so every caller uses one API regardless of the driver.
 * Both drivers expose prepare().get/all/run with positional parameters.
 */
function wrap(raw, driverName) {
  return {
    driver: driverName,
    raw,
    exec(sql) {
      raw.exec(sql);
    },
    prepare(sql) {
      return raw.prepare(sql);
    },
    get(sql, ...params) {
      return raw.prepare(sql).get(...params);
    },
    all(sql, ...params) {
      return raw.prepare(sql).all(...params);
    },
    run(sql, ...params) {
      return raw.prepare(sql).run(...params);
    },
    transaction(fn) {
      raw.exec('BEGIN IMMEDIATE');
      try {
        const result = fn();
        raw.exec('COMMIT');
        return result;
      } catch (err) {
        try {
          raw.exec('ROLLBACK');
        } catch {
          /* already rolled back */
        }
        throw err;
      }
    },
    /** Consistent on-disk snapshot using SQLite's own VACUUM INTO. */
    snapshotTo(file) {
      fs.rmSync(file, { force: true });
      raw.exec(`VACUUM INTO ${quotePath(file)}`);
    },
    close() {
      raw.close();
    }
  };
}

function openDatabase(dbPath, options = {}) {
  const dir = path.dirname(dbPath);
  fs.mkdirSync(dir, { recursive: true });
  const driver = loadDriver(options.driver || 'auto');
  const db = wrap(driver.open(dbPath), driver.name);
  db.exec('PRAGMA journal_mode = WAL;');
  db.exec('PRAGMA foreign_keys = ON;');
  db.exec('PRAGMA busy_timeout = 5000;');
  db.exec(SCHEMA);
  return db;
}

function metaGet(db, key) {
  const row = db.get('SELECT value FROM meta WHERE key = ?', key);
  return row ? row.value : null;
}

function metaSet(db, key, value) {
  db.run(
    'INSERT INTO meta (key, value) VALUES (?, ?) ON CONFLICT(key) DO UPDATE SET value = excluded.value',
    key,
    String(value)
  );
}

function isNodeSqliteAvailable() {
  try {
    require('node:sqlite');
    return true;
  } catch {
    return false;
  }
}

module.exports = {
  openDatabase,
  metaGet,
  metaSet,
  SCHEMA,
  loadDriver,
  isNodeSqliteAvailable,
  DRIVERS
};
