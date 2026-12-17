const express = require('express');
const Database = require('better-sqlite3');
const path = require('path');

const app = express();
app.use(express.json({ limit: '32kb' }));

const db = new Database(process.env.DB_PATH || path.join(__dirname, 'meter-ng.db'));
db.pragma('journal_mode = WAL');
db.exec(`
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
`);

const adminKey = process.env.ADMIN_KEY || 'change-me';
const now = () => Date.now();

function requireAdmin(req, res, next) {
  if (req.get('x-meter-key') !== adminKey) {
    return res.status(401).json({ error: 'unauthorized' });
  }
  next();
}

function publicUser(row) {
  return {
    userId: row.user_id,
    createdAt: row.created_at,
    trialStart: row.trial_start,
    premiumUntil: row.premium_until,
    brand: row.brand,
    referralCode: row.referral_code,
    referredBy: row.referred_by
  };
}

app.get('/health', (req, res) => res.json({ ok: true }));

// Called when the user accepts the terms. On reinstall the same device hash returns the same user.
app.post('/register', (req, res) => {
  const { userId, deviceHash, brand, referralCode, appVersion } = req.body || {};
  if (!userId || !deviceHash) {
    return res.status(400).json({ error: 'userId and deviceHash required' });
  }
  const existing = db.prepare('SELECT * FROM users WHERE device_hash = ?').get(deviceHash);
  if (existing) {
    db.prepare('UPDATE users SET brand = ?, app_version = ? WHERE user_id = ?')
      .run(brand || existing.brand, appVersion || existing.app_version, existing.user_id);
    return res.json(publicUser(existing));
  }
  const trialStart = now();
  const referredBy = referralCode && referralCode !== userId ? referralCode : null;
  db.prepare(`INSERT INTO users
      (user_id, device_hash, created_at, brand, referral_code, referred_by, trial_start, premium_until, app_version)
      VALUES (?, ?, ?, ?, ?, ?, ?, 0, ?)`)
    .run(userId, deviceHash, now(), brand || null, userId, referredBy, trialStart, appVersion || null);
  db.prepare('INSERT INTO events (user_id, type, created_at, detail) VALUES (?, ?, ?, ?)')
    .run(userId, 'signup', now(), referredBy || '');
  res.json(publicUser(db.prepare('SELECT * FROM users WHERE user_id = ?').get(userId)));
});

app.get('/user/:userId', (req, res) => {
  const row = db.prepare('SELECT * FROM users WHERE user_id = ?').get(req.params.userId);
  if (!row) return res.status(404).json({ error: 'not found' });
  res.json(publicUser(row));
});

// Admin-only: set premium until a timestamp (ms). Use this from your payment webhook.
app.post('/admin/premium', requireAdmin, (req, res) => {
  const { userId, premiumUntil } = req.body || {};
  if (!userId || !premiumUntil) {
    return res.status(400).json({ error: 'userId and premiumUntil required' });
  }
  const info = db.prepare('UPDATE users SET premium_until = ? WHERE user_id = ?')
    .run(premiumUntil, userId);
  if (info.changes === 0) return res.status(404).json({ error: 'not found' });
  db.prepare('INSERT INTO events (user_id, type, created_at, detail) VALUES (?, ?, ?, ?)')
    .run(userId, 'premium', now(), String(premiumUntil));
  res.json({ ok: true });
});

// Admin-only: list referral counts.
app.get('/admin/referrals', requireAdmin, (req, res) => {
  const rows = db.prepare(`SELECT referred_by, COUNT(*) AS count FROM users
      WHERE referred_by IS NOT NULL GROUP BY referred_by ORDER BY count DESC`).all();
  res.json(rows);
});

const port = process.env.PORT || 8080;
app.listen(port, () => console.log('Meter NG server on ' + port));
