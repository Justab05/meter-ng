CREATE TABLE IF NOT EXISTS users (
  user_id TEXT PRIMARY KEY,
  device_hash TEXT UNIQUE,
  created_at INTEGER NOT NULL,
  brand TEXT,
  referral_code TEXT,
  referred_by TEXT,
  trial_start INTEGER NOT NULL,
  premium_until INTEGER NOT NULL DEFAULT 0,
  app_version TEXT
);

CREATE TABLE IF NOT EXISTS events (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  user_id TEXT,
  type TEXT,
  created_at INTEGER,
  detail TEXT
);
