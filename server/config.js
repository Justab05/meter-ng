'use strict';

const path = require('node:path');

const DAY_MS = 24 * 60 * 60 * 1000;

const DEFAULTS = {
  PORT: '3000',
  DB_PATH: '/home/instapod/data/meter-ng.db',
  BACKUP_DIR: '/home/instapod/backups',
  BACKUP_KEEP: '7',
  BACKUP_HOUR_MS: String(60 * 60 * 1000),
  BACKUP_STALE_MS: String(26 * 60 * 60 * 1000),
  TRIAL_DAYS: '7',
  REFERRAL_BONUS_DAYS: '3',
  REFERRAL_WINDOW_DAYS: '7',
  REFERRAL_MAX_GUESSES_PER_DAY: '5',
  REFERRAL_MAX_GUESSES_PER_IP_PER_DAY: '200',
  REFERRAL_REWARD_DAYS: '7',
  REFERRAL_REWARD_MONTHLY_CAP_DAYS: '30',
  RECOVERY_COOLDOWN_DAYS: '30',
  RECOVERY_MAX_ATTEMPTS_PER_IP_PER_DAY: '60',
  DAILY_PASS_ENABLED: 'false',
  SQLITE_DRIVER: 'auto',
  TRUST_PROXY: '1',
  RATE_LIMIT_WINDOW_MS: String(60 * 1000),
  RATE_LIMIT_MAX: '600'
};

function int(env, name, fallback) {
  const raw = env[name];
  if (raw === undefined || raw === '') return Number(fallback);
  const n = Number.parseInt(raw, 10);
  if (!Number.isFinite(n) || n < 0) {
    throw new Error(`Invalid ${name}: expected a non-negative integer`);
  }
  return n;
}

function loadConfig(env = process.env) {
  const get = (name) => (env[name] === undefined || env[name] === '' ? DEFAULTS[name] : env[name]);

  const isProduction = env.NODE_ENV === 'production';
  const required = ['ADMIN_KEY', 'BACKUP_ENCRYPTION_KEY'];
  if (isProduction) {
    // In production a missing Telegram key would silently disable backups delivery
    // and every alert, so it is treated as a hard configuration error.
    required.push('TELEGRAM_BOT_TOKEN', 'TELEGRAM_CHAT_ID');
  }
  const missing = required.filter((k) => !env[k]);
  if (missing.length > 0) {
    const err = new Error(
      `Refusing to start: missing required environment variable(s): ${missing.join(', ')}. ` +
        'Set them in the pod dashboard (see DEPLOY.md). No defaults are provided on purpose.'
    );
    err.code = 'MISSING_ENV';
    throw err;
  }

  const config = {
    port: int(env, 'PORT', get('PORT')),
    dbPath: path.resolve(get('DB_PATH')),
    backupDir: path.resolve(get('BACKUP_DIR')),
    backupKeep: int(env, 'BACKUP_KEEP', get('BACKUP_KEEP')),
    backupMinIntervalMs: int(env, 'BACKUP_HOUR_MS', get('BACKUP_HOUR_MS')),
    backupStaleMs: int(env, 'BACKUP_STALE_MS', get('BACKUP_STALE_MS')),
    adminKey: env.ADMIN_KEY,
    backupEncryptionKey: env.BACKUP_ENCRYPTION_KEY,
    telegramBotToken: env.TELEGRAM_BOT_TOKEN || '',
    telegramChatId: env.TELEGRAM_CHAT_ID || '',
    trialDays: int(env, 'TRIAL_DAYS', get('TRIAL_DAYS')),
    referralBonusDays: int(env, 'REFERRAL_BONUS_DAYS', get('REFERRAL_BONUS_DAYS')),
    referralWindowDays: int(env, 'REFERRAL_WINDOW_DAYS', get('REFERRAL_WINDOW_DAYS')),
    referralMaxGuessesPerDay: int(
      env,
      'REFERRAL_MAX_GUESSES_PER_DAY',
      get('REFERRAL_MAX_GUESSES_PER_DAY')
    ),
    referralMaxGuessesPerIpPerDay: int(
      env,
      'REFERRAL_MAX_GUESSES_PER_IP_PER_DAY',
      get('REFERRAL_MAX_GUESSES_PER_IP_PER_DAY')
    ),
    referralRewardDays: int(env, 'REFERRAL_REWARD_DAYS', get('REFERRAL_REWARD_DAYS')),
    referralRewardMonthlyCapDays: int(
      env,
      'REFERRAL_REWARD_MONTHLY_CAP_DAYS',
      get('REFERRAL_REWARD_MONTHLY_CAP_DAYS')
    ),
    recoveryCooldownDays: int(env, 'RECOVERY_COOLDOWN_DAYS', get('RECOVERY_COOLDOWN_DAYS')),
    recoveryMaxAttemptsPerIpPerDay: int(
      env,
      'RECOVERY_MAX_ATTEMPTS_PER_IP_PER_DAY',
      get('RECOVERY_MAX_ATTEMPTS_PER_IP_PER_DAY')
    ),
    dailyPassEnabled: String(get('DAILY_PASS_ENABLED')).toLowerCase() === 'true',
    sqliteDriver: String(get('SQLITE_DRIVER')).toLowerCase(),
    trustProxy: get('TRUST_PROXY'),
    rateLimitWindowMs: int(env, 'RATE_LIMIT_WINDOW_MS', get('RATE_LIMIT_WINDOW_MS')),
    rateLimitMax: int(env, 'RATE_LIMIT_MAX', get('RATE_LIMIT_MAX')),
    isProduction,
    isTest: env.NODE_ENV === 'test',
    dayMs: DAY_MS
  };

  if (!['auto', 'node:sqlite', 'better-sqlite3'].includes(config.sqliteDriver)) {
    throw new Error('SQLITE_DRIVER must be auto, node:sqlite or better-sqlite3');
  }

  if (config.adminKey.length < 16) {
    console.warn('[config] ADMIN_KEY is short. Use at least 32 random characters.');
  }
  if (config.backupEncryptionKey.length < 32) {
    console.warn('[config] BACKUP_ENCRYPTION_KEY is short. Use at least 32 random characters.');
  }
  if (!config.telegramBotToken || !config.telegramChatId) {
    console.warn(
      '[config] Telegram is not configured. Backups stay on disk only and alerts are dropped. ' +
        'This is refused when NODE_ENV=production.'
    );
  }
  return config;
}

module.exports = { loadConfig, DEFAULTS, DAY_MS };
