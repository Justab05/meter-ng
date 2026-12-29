'use strict';

const { loadConfig } = require('./config');
const { openDatabase, isNodeSqliteAvailable } = require('./db');
const { liveClock } = require('./clock');
const { createNotifier } = require('./notify');
const { createBackupManager } = require('./backup');
const { createApp } = require('./app');
const { describeStartup } = require('./startup');

function main() {
  let config;
  try {
    config = loadConfig(process.env);
  } catch (err) {
    console.error(`[fatal] ${err.message}`);
    process.exit(1);
  }

  const clock = liveClock();
  const db = openDatabase(config.dbPath, { driver: config.sqliteDriver });
  const notifier = createNotifier({ config, clock });
  const backups = createBackupManager({ db, config, clock, notifier });
  const app = createApp({ config, db, clock, notifier, backups });

  const startup = describeStartup({
    config,
    driver: db.driver,
    nodeSqliteAvailable: isNodeSqliteAvailable()
  });
  for (const line of startup.lines) console.log(line);
  for (const warning of startup.warnings) console.warn(warning);

  const server = app.listen(config.port, () => {
    console.log(`[start] listening on port ${config.port}`);
    notifier.alert('Meter NG server started').catch(() => {});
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
