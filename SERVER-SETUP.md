# Meter NG server

The server keeps the account, the trial clock, premium, referrals, recovery and backups. It does not store usage data, SMS or reports.

Hosting steps are in [DEPLOY.md](DEPLOY.md). Restoring a backup is in [RESTORE.md](RESTORE.md).

## Rules the server enforces

- One account per phone. The account is locked to a SHA-256 hash of the device identifier, so a reinstall on the same phone returns the same account. Only a factory reset makes a new account.
- 7 day trial from registration. A friend's code adds 3 days.
- Premium plans: weekly adds 7 days, monthly adds 30 days. Days stack on any time left. Codes are single use.
- The server clock is the source of truth. Every response includes `server_time` in epoch milliseconds.
- Referral codes are 7 characters, shown as `ABC-7K2`. The alphabet has no `0`, `O`, `1`, `I` or `L`.
- A referral code can be applied once per account, in the first 7 days, before any payment, and never your own code.
- The referrer gets 7 premium days on the referred account's first redemption, capped at 30 days per Lagos calendar month, once per referred device.
- A recovery code moves the account to a new phone once every 30 days.
- All day and month boundaries use Africa/Lagos (UTC+1).
- In production (`NODE_ENV=production`) the server refuses to start without `TELEGRAM_BOT_TOKEN` and `TELEGRAM_CHAT_ID`, because a silent backup failure is worse than a loud startup failure.

## Rate limits

Per-user limits are the main protection. Per-IP limits are deliberately generous, because many Nigerian users share one carrier NAT address.

| Limit | Default | Scope | Env var |
|---|---|---|---|
| Wrong referral codes | 5 a day | per user | `REFERRAL_MAX_GUESSES_PER_DAY` |
| Wrong referral codes | 200 a day | per IP | `REFERRAL_MAX_GUESSES_PER_IP_PER_DAY` |
| Recovery attempts | 60 a day | per IP | `RECOVERY_MAX_ATTEMPTS_PER_IP_PER_DAY` |
| All requests | 600 a minute | per IP | `RATE_LIMIT_MAX` |

All four are counted on the Lagos day or the current minute, and all four can be changed without touching code.

## Public endpoints

### GET /health

```json
{ "ok": true, "server_time": 1766326800000, "uptime_s": 42 }
```

### POST /register

Body:

```json
{ "device_hash": "<64 lowercase hex chars>", "app_version": "0.1.0-field", "consent": true }
```

`consent` must be `true`. The server stores nothing without it.

Response:

```json
{
  "user_id": "0b0f0a3e-...",
  "status": "trial",
  "plan": "trial",
  "referral_code": "ABC-7K2",
  "trial_start": 1766326800000,
  "trial_end": 1766931600000,
  "trial_bonus_days": 0,
  "premium_until": 0,
  "premium_plan": null,
  "server_time": 1766326800000,
  "created": true
}
```

Calling it again with the same `device_hash` returns the same `user_id` and `"created": false`.

Errors: `400 consent_required`, `400 invalid_device_hash`, `400 invalid_app_version`.

### GET /user/:user_id

Returns the same shape without `created`. `status` is `trial`, `premium` or `free`.

Premium wins over trial. Trial wins over free. `free` means the trial is over and there is no premium time left.

Errors: `404 user_not_found`.

### POST /referral/apply

Body: `{ "user_id": "...", "code": "ABC-7K2" }`

Success:

```json
{ "ok": true, "bonus_days": 3, "trial_end": 1767190800000, "trial_bonus_days": 3, "server_time": 1766326800000 }
```

Errors:

| Code | HTTP | Meaning |
|---|---|---|
| `invalid_code` | 400 | Not 7 characters after cleanup |
| `referral_self` | 400 | This is your own code |
| `referral_already_applied` | 409 | A code was already used on this account |
| `referral_window_closed` | 409 | More than 7 days since registration |
| `referral_after_payment` | 409 | The account already has premium time |
| `referral_code_not_found` | 404 | No such code |
| `referral_guess_limit` | 429 | 5 wrong guesses today, or too many from this network |

### GET /referral/status/:user_id

```json
{
  "referral_code": "ABC-7K2",
  "joined": 5,
  "paid": 2,
  "days_earned_this_month": 14,
  "monthly_cap_days": 30,
  "days_left_this_month": 16,
  "server_time": 1766326800000
}
```

`joined` counts pending and paid referrals. Dismissed ones are not counted.

### POST /referral/dismiss

Body: `{ "user_id": "<referrer>", "referred_user_id": "<joiner>" }`

Removes an unpaid referral link. The joiner keeps the trial days already added, and the referrer gets no reward if the joiner later redeems a code.

Errors: `403 not_your_referral`, `409 referral_already_paid`.

### POST /redeem

Body: `{ "user_id": "...", "code": "MNG-XXXX-XXXX-XXXX" }`

Success:

```json
{
  "ok": true,
  "plan": "monthly",
  "days_added": 30,
  "premium_until": 1768918800000,
  "status": { "...": "same shape as GET /user" },
  "referral_reward_days": 7
}
```

`referral_reward_days` is the premium time added to the referrer, and it is `0` when there is no referrer, the referral was already paid, or the monthly cap is reached.

Errors: `404 invalid_code`, `409 code_used`, `400 plan_disabled` (daily passes are off).

### POST /recovery/create

Body: `{ "user_id": "..." }`

```json
{ "recovery_code": "ABCD-EFGH-JKMN-PQRS", "created_at": 1766326800000, "server_time": 1766326800000 }
```

The plaintext code is returned once. Only its SHA-256 hash is stored. Creating a new code cancels any earlier unused code.

### POST /recovery/claim

Body: `{ "recovery_code": "ABCD-EFGH-JKMN-PQRS", "new_device_hash": "<64 hex>" }`

Moves the account to the new device hash and invalidates the code and the old hash.

Errors: `404 recovery_code_invalid`, `409 recovery_code_used`, `429 recovery_cooldown`, `409 device_in_use`, `400 invalid_recovery_code`.

## Admin endpoints

Every admin call needs the header `x-admin-key`. The key is compared in constant time.

### GET /admin/panel

One self-contained HTML page, no external scripts or fonts, sized for a phone. It is the only admin route that does not need the key, because the page has to load before you can type the key in. It holds no data and every button needs the key.

The page asks for the key, keeps it in memory only, and sends it as `x-admin-key`. Buttons: Stats, Generate codes (with a copy button per code), Grant premium, Backup now, Who am I. The key is never written to `localStorage`, `sessionStorage` or a cookie, and the page is served with `Cache-Control: no-store` and a policy that allows only inline script and calls back to this origin.

### GET /admin/whoami

Shows the client IP the server sees, the address it actually connected from, and the raw `x-forwarded-for` header. Use it to check `TRUST_PROXY` behind the InstaPods proxy.

```json
{
  "ip": "203.0.113.9",
  "remote_address": "10.0.0.4",
  "forwarded_for": "203.0.113.9",
  "trust_proxy": 1,
  "hint": "The server used x-forwarded-for. TRUST_PROXY matches the proxy in front of the app.",
  "server_time": 1766326800000
}
```

If `ip` equals `remote_address` while `forwarded_for` has a value, the header is being ignored. Raise `TRUST_PROXY`.

### POST /admin/codes

Body: `{ "plan": "weekly", "count": 10 }`

```json
{ "plan": "weekly", "days": 7, "count": 10, "codes": ["MNG-ABCD-EFGH-JKMN"] }
```

`count` is 1 to 200. `plan` is `weekly`, `monthly`, or `daily` when `DAILY_PASS_ENABLED` is on.

### POST /admin/premium

Body: `{ "user_id": "...", "days": 30 }`

Adds days on top of any remaining premium time.

### GET /admin/stats

Counts of users by status, codes, referrals, the last backup, the SQLite driver and uptime.

### GET /admin/referrals

Up to 200 referrers with their `joined` and `paid` counts.

### DELETE /admin/user/:id

Deletes one account and its recovery codes, reward rows and events. Use it for test users.

### POST /admin/backup-now

Runs a backup immediately and returns the file name, size and delivery result.

## Backups

- Daily at 02:00 Africa/Lagos, plus after a premium change (at most one an hour), plus at startup when the last backup is older than 26 hours.
- Each file is a SQLite snapshot, gzipped, then encrypted with AES-256-GCM using a key derived from `BACKUP_ENCRYPTION_KEY` with scrypt.
- File format: `MNGBAK01` (8 bytes), salt (16), IV (12), auth tag (16), ciphertext.
- The last 7 files stay in `BACKUP_DIR` and each one is sent to Telegram.
- A failed backup sends a Telegram alert.

## Data the server stores

| Table | Holds |
|---|---|
| `users` | account, device hash, referral code and link, trial dates, premium dates, app version |
| `codes` | activation codes, plan, days, who used it and when |
| `referral_rewards` | one row per rewarded device, with days and Lagos month |
| `recovery_codes` | SHA-256 hash of each code, owner, used time |
| `attempts` | wrong-guess counters per Lagos day |
| `events` | signup, referral, redeem, premium, recovery events |
| `meta` | last backup time and file name |

No SMS, no app names, no usage numbers, no reports, no contacts, no location.

## Logs

Request logs show method, path, status, duration and IP. Device hashes are cut to the first 8 characters. Full hashes are never logged.

## SQLite drivers

The server uses Node's built-in `node:sqlite` when Node is 22.13 or newer. If that module is missing, it falls back to the prebuilt `better-sqlite3` binary, which is an optional dependency. `SQLITE_DRIVER` forces a choice: `auto` (the default), `node:sqlite`, or `better-sqlite3`. Startup logs which driver is in use, and warns when the fallback is active.

## Build the upload file

```bash
cd server
npm run zip
```

Writes `meter-ng-server.zip` in the repository root, with `package.json` at the ZIP root. The ZIP is not committed; build it when you need to upload.

## Run the tests

```bash
cd server
npm test
npm run lint
```
