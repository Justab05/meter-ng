'use strict';

const MIN_NODE_VERSION = '22.13.0';
const VERSION = require('./package.json').version;

function versionParts(value) {
  return String(value)
    .split('.')
    .map((part) => Number.parseInt(part, 10) || 0);
}

/** True when the running Node is older than 22.13.0, the first version with node:sqlite. */
function isNodeTooOld(version = process.versions.node) {
  const [major, minor, patch] = versionParts(version);
  const [minMajor, minMinor, minPatch] = versionParts(MIN_NODE_VERSION);
  if (major !== minMajor) return major < minMajor;
  if (minor !== minMinor) return minor < minMinor;
  return patch < minPatch;
}

/**
 * Startup lines and warnings. Kept separate from index.js so a test can check
 * the exact text without starting a server.
 */
function describeStartup({
  config,
  nodeVersion = process.versions.node,
  driver = null,
  nodeSqliteAvailable = true
}) {
  const telegramConfigured = Boolean(config.telegramBotToken && config.telegramChatId);
  const nodeTooOld = isNodeTooOld(nodeVersion);

  const lines = [`[start] Meter NG server ${VERSION}`];
  lines.push(`[start] node ${nodeVersion}`);
  if (driver) lines.push(`[start] sqlite driver: ${driver}`);
  lines.push(`[start] database: ${config.dbPath}`);
  lines.push(`[start] backups: ${config.backupDir} (keep ${config.backupKeep})`);
  lines.push(
    `[start] telegram: ${telegramConfigured ? 'configured' : 'NOT configured (backups stay on disk only)'}`
  );
  lines.push(`[start] trust proxy: ${config.trustProxy}`);
  lines.push(`[start] env: ${config.isProduction ? 'production' : 'development'}`);

  const warnings = [];
  if (nodeTooOld) {
    warnings.push(
      `[warn] Node ${nodeVersion} is older than ${MIN_NODE_VERSION}. ` +
        'The built-in SQLite module needs Node 22.13 or newer. Use Node 24 if you can.'
    );
  }
  if (!nodeSqliteAvailable) {
    warnings.push(
      '[warn] node:sqlite is not available in this Node build. ' +
        `Using the fallback driver: ${driver || 'better-sqlite3'}.`
    );
  }
  return { lines, warnings, telegramConfigured, nodeTooOld, nodeSqliteAvailable };
}

module.exports = { MIN_NODE_VERSION, VERSION, isNodeTooOld, describeStartup, versionParts };
