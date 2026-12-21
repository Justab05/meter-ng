'use strict';

const crypto = require('node:crypto');
const fs = require('node:fs');
const path = require('node:path');
const zlib = require('node:zlib');
const cron = require('node-cron');

const { metaGet, metaSet } = require('./db');
const { formatLagos, lagosStamp } = require('./time');

const MAGIC = Buffer.from('MNGBAK01', 'ascii');
const SALT_BYTES = 16;
const IV_BYTES = 12;
const TAG_BYTES = 16;

function deriveKey(secret, salt) {
  return crypto.scryptSync(secret, salt, 32);
}

/** AES-256-GCM with a per-file random salt and IV. */
function encryptBuffer(plain, secret) {
  if (!secret) throw new Error('BACKUP_ENCRYPTION_KEY is required to encrypt a backup');
  const salt = crypto.randomBytes(SALT_BYTES);
  const iv = crypto.randomBytes(IV_BYTES);
  const cipher = crypto.createCipheriv('aes-256-gcm', deriveKey(secret, salt), iv);
  const ciphertext = Buffer.concat([cipher.update(plain), cipher.final()]);
  const tag = cipher.getAuthTag();
  return Buffer.concat([MAGIC, salt, iv, tag, ciphertext]);
}

function decryptBuffer(payload, secret) {
  if (!secret) throw new Error('BACKUP_ENCRYPTION_KEY is required to decrypt a backup');
  if (payload.length < MAGIC.length + SALT_BYTES + IV_BYTES + TAG_BYTES) {
    throw new Error('Backup file is too short to be a Meter NG backup');
  }
  if (!payload.subarray(0, MAGIC.length).equals(MAGIC)) {
    throw new Error('Backup file does not start with the Meter NG magic bytes');
  }
  let offset = MAGIC.length;
  const salt = payload.subarray(offset, (offset += SALT_BYTES));
  const iv = payload.subarray(offset, (offset += IV_BYTES));
  const tag = payload.subarray(offset, (offset += TAG_BYTES));
  const ciphertext = payload.subarray(offset);
  const decipher = crypto.createDecipheriv('aes-256-gcm', deriveKey(secret, salt), iv);
  decipher.setAuthTag(tag);
  return Buffer.concat([decipher.update(ciphertext), decipher.final()]);
}

function backupFileName(now, reason) {
  return `meter-ng-${lagosStamp(now)}-${reason}.db.gz.enc`;
}

function createBackupManager({ db, config, clock, notifier, logger = console }) {
  let lastRunAt = 0;
  let debounceTimer = null;
  let dailyTask = null;

  function listBackups() {
    if (!fs.existsSync(config.backupDir)) return [];
    return fs
      .readdirSync(config.backupDir)
      .filter((name) => name.startsWith('meter-ng-') && name.endsWith('.db.gz.enc'))
      .map((name) => {
        const file = path.join(config.backupDir, name);
        return { name, file, mtime: fs.statSync(file).mtimeMs };
      })
      .sort((a, b) => b.mtime - a.mtime);
  }

  function rotate() {
    const files = listBackups();
    const extra = files.slice(config.backupKeep);
    for (const entry of extra) {
      try {
        fs.rmSync(entry.file, { force: true });
      } catch (err) {
        logger.warn(`[backup] could not delete old backup ${entry.name}: ${err.message}`);
      }
    }
    return extra.length;
  }

  async function run(reason = 'manual') {
    const now = clock.now();
    lastRunAt = now;
    fs.mkdirSync(config.backupDir, { recursive: true });
    const snapshot = path.join(config.backupDir, `.snapshot-${process.pid}-${now}.db`);
    try {
      db.snapshotTo(snapshot);
      const raw = fs.readFileSync(snapshot);
      const gzipped = zlib.gzipSync(raw, { level: 9 });
      const encrypted = encryptBuffer(gzipped, config.backupEncryptionKey);
      const name = backupFileName(now, reason);
      const file = path.join(config.backupDir, name);
      fs.writeFileSync(file, encrypted, { mode: 0o600 });
      metaSet(db, 'last_backup_at', String(now));
      metaSet(db, 'last_backup_file', name);
      metaSet(db, 'last_backup_reason', reason);
      const removed = rotate();

      let delivered = 'skipped';
      try {
        const result = await notifier.sendDocument(
          file,
          `Meter NG backup (${reason}) ${formatLagos(now)}`,
          name
        );
        delivered = result && result.skipped ? 'skipped' : 'sent';
      } catch (err) {
        logger.warn(`[backup] Telegram delivery failed: ${err.message}`);
        delivered = 'failed';
        await notifier.alert(`Meter NG backup sent to Telegram failed: ${err.message}`.slice(0, 300));
      }

      logger.log(
        `[backup] ${name} ${encrypted.length} bytes (${removed} old removed, telegram ${delivered})`
      );
      return { ok: true, file, bytes: encrypted.length, reason, delivered, removed };
    } catch (err) {
      logger.error(`[backup] failed: ${err.message}`);
      await notifier.alert(`Meter NG backup FAILED (${reason}): ${err.message}`.slice(0, 300));
      throw err;
    } finally {
      fs.rmSync(snapshot, { force: true });
    }
  }

  /** At most one backup per BACKUP_HOUR_MS, no matter how many premium changes arrive. */
  function requestDebounced(reason = 'premium-change') {
    const now = clock.now();
    const since = lastRunAt || Number(metaGet(db, 'last_backup_at') || 0);
    const wait = since ? config.backupMinIntervalMs - (now - since) : 0;
    if (wait <= 0) {
      run(reason).catch(() => {});
      return { started: true };
    }
    if (debounceTimer) return { scheduled: true, already_pending: true };
    debounceTimer = setTimeout(() => {
      debounceTimer = null;
      run(reason).catch(() => {});
    }, wait);
    if (typeof debounceTimer.unref === 'function') debounceTimer.unref();
    return { scheduled: true, in_ms: wait };
  }

  function startDaily() {
    // 02:00 Africa/Lagos every day.
    dailyTask = cron.schedule('0 2 * * *', () => run('daily').catch(() => {}), {
      timezone: 'Africa/Lagos'
    });
    return dailyTask;
  }

  async function runOnStartupIfStale() {
    const last = Number(metaGet(db, 'last_backup_at') || 0);
    const age = last ? clock.now() - last : Infinity;
    if (age > config.backupStaleMs) {
      await run('startup').catch(() => {});
      return { ran: true, last };
    }
    return { ran: false, last };
  }

  function stop() {
    if (dailyTask) dailyTask.stop();
    if (debounceTimer) {
      clearTimeout(debounceTimer);
      debounceTimer = null;
    }
  }

  return {
    run,
    requestDebounced,
    startDaily,
    runOnStartupIfStale,
    listBackups,
    rotate,
    stop,
    lastBackupAt: () => Number(metaGet(db, 'last_backup_at') || 0)
  };
}

/** Used by `npm run backup` for a one-off encrypted backup. */
async function runOnce() {
  const { loadConfig } = require('./config');
  const { openDatabase } = require('./db');
  const { liveClock } = require('./clock');
  const { createNotifier } = require('./notify');
  const config = loadConfig(process.env);
  const db = openDatabase(config.dbPath);
  const clock = liveClock();
  const notifier = createNotifier({ config, clock });
  const manager = createBackupManager({ db, config, clock, notifier });
  try {
    return await manager.run('manual');
  } finally {
    db.close();
  }
}

module.exports = {
  MAGIC,
  encryptBuffer,
  decryptBuffer,
  backupFileName,
  createBackupManager,
  runOnce
};
