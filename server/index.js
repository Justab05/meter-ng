'use strict';

const { loadConfig } = require('./config');
const { openDatabase } = require('./db');
const { liveClock } = require('./clock');
const { createNotifier } = require('./notify');
const { createBackupManager } = require('./backup');
const { createApp } = require('./app');

function main() {
  let config;
  try {
    config = loadConfig(process.env);
  } catch (err) {
    console.error(`[fatal] ${err.message}`);
    process.exit(1);
  }

  const clock = liveClock();
  const db = openDatabase(config.dbPath);
  const notifier = createNotifier({ config, clock });
  const backups = createBackupManager({ db, config, clock, notifier });
  const app = createApp({ config, db, clock, notifier, backups });

  console.log(`[start] sqlite driver: ${db.driver}`);
  console.log(`[start] database: ${config.dbPath}`);
  console.log(`[start] backups: ${config.backupDir} (keep ${config.backupKeep})`);

  const server = app.listen(config.port, () => {
    console.log(`[start] Meter NG server listening on ${config.port}`);
  });

  backups.startDaily();
  // Do not block startup on a backup; the first request should be served fast.
  setTimeout(() => {
    backups
      .runOnStartupIfStale()
      .then((result) => {
        if (result.ran) console.log('[backup] startup backup ran (last one was stale)');
      })
      .catch((err) => console.error(`[backup] startup backup failed: ${err.message}`));
  }, 5000).unref();

  let closing = false;
  function shutdown(signal) {
    if (closing) return;
    closing = true;
    console.log(`[stop] ${signal} received, shutting down`);
    backups.stop();
    server.close(() => {
      try {
        db.close();
      } catch (err) {
        console.error(`[stop] db close failed: ${err.message}`);
      }
      process.exit(0);
    });
    setTimeout(() => process.exit(0), 8000).unref();
  }

  process.on('SIGTERM', () => shutdown('SIGTERM'));
  process.on('SIGINT', () => shutdown('SIGINT'));
  process.on('unhandledRejection', (reason) => {
    console.error('[fatal] unhandled rejection:', reason);
    notifier.alert(`Meter NG server unhandled rejection: ${String(reason)}`.slice(0, 300)).catch(() => {});
  });
}

main();
