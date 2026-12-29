# Deploy the Meter NG server on InstaPods

The server keeps one account per phone, runs the 7 day trial and the premium clock, runs referrals, sells premium with single-use activation codes, moves an account to a new phone, and sends you encrypted backups on Telegram. It stores no usage data, no SMS and no reports.

The live pod is called `meterng`. Its address is https://meterng.instapods.app.

## Before you start

1. Install the InstaPods CLI, if you have not already:

```bash
curl -fsSL https://instapods.com/install.sh | sh
```

If the installer cannot write to a system folder, send it to your home folder:

```bash
INSTAPODS_INSTALL="$HOME/.local/bin" curl -fsSL https://instapods.com/install.sh | sh
export PATH="$HOME/.local/bin:$PATH"
```

2. Sign in. The token comes from the InstaPods dashboard:

```bash
instapods login --token YOUR_TOKEN
```

3. Have these four values ready. They go in the pod dashboard, never in the code:

- an admin key, 32 or more random characters,
- a backup encryption key, 32 or more random characters and different from the admin key,
- a Telegram bot token from @BotFather,
- your Telegram chat ID.

To generate a key:

```bash
openssl rand -hex 32
```

## 1. Set the environment variables

Open the pod dashboard on InstaPods, open the Env tab, and add these:

| Variable | Required | Purpose |
|---|---|---|
| `ADMIN_KEY` | always | Password for the admin endpoints and the panel. The server refuses to start without it. |
| `BACKUP_ENCRYPTION_KEY` | always | Encrypts every backup. The server refuses to start without it. |
| `TELEGRAM_BOT_TOKEN` | always in production | Sends alerts and backup files. Refused at startup without it when `NODE_ENV=production`. |
| `TELEGRAM_CHAT_ID` | always in production | Where the bot sends alerts and backups. Same rule. |
| `NODE_ENV` | recommended | Set to `production` on the pod. |
| `SQLITE_DRIVER` | no | `auto` by default. Set to `better-sqlite3` to force the fallback driver. |
| `DB_PATH` | no | Database file. Default `/home/instapod/data/meter-ng.db`. |
| `BACKUP_DIR` | no | Backup folder. Default `/home/instapod/backups`. |
| `PORT` | no | The pod sets this. The local default is 3000. |
| `BACKUP_KEEP` | no | How many backups to keep. Default 7. |
| `DAILY_PASS_ENABLED` | no | Turns on 100 naira daily passes. Default false. |
| `TRIAL_DAYS` | no | Trial length. Default 7. |
| `REFERRAL_BONUS_DAYS` | no | Trial days for a friend's code. Default 3. |
| `REFERRAL_MAX_GUESSES_PER_DAY` | no | Wrong codes per user per day. Default 5. This is the main protection. |
| `REFERRAL_MAX_GUESSES_PER_IP_PER_DAY` | no | Wrong codes per IP per day. Default 200. Generous, because many users share one carrier address. |
| `RECOVERY_MAX_ATTEMPTS_PER_IP_PER_DAY` | no | Recovery attempts per IP per day. Default 60. |
| `RATE_LIMIT_MAX` | no | Requests per minute per IP. Default 600. |
| `REFERRAL_REWARD_DAYS` | no | Premium days for the referrer. Default 7. |
| `REFERRAL_REWARD_MONTHLY_CAP_DAYS` | no | Monthly reward cap. Default 30. |
| `RECOVERY_COOLDOWN_DAYS` | no | Days between phone moves. Default 30. |
| `TRUST_PROXY` | no | Proxy hops in front of the app. Default 1. |

The server refuses to start if a required variable is missing, and the log names the one it wants.

## 2. Deploy

From the `server` folder:

```bash
cd server
instapods deploy meterng
```

The CLI uploads the folder and restarts the pod. There is no disk step: the pod has its own disk, so the database and backups survive redeploys.

Check what happened:

```bash
instapods logs meterng
```

A healthy start looks like this:

```text
[start] Meter NG server 1.0.0
[start] node 24.x.x
[start] sqlite driver: node:sqlite
[start] database: /home/instapod/data/meter-ng.db
[start] backups: /home/instapod/backups (keep 7)
[start] telegram: configured
[start] trust proxy: 1
[start] env: production
[start] listening on port 3000
```

You should also get a Telegram message saying `Meter NG server started`.

Then:

```bash
curl https://meterng.instapods.app/health
```

You should get `{"ok":true,...}`.

If the log says `Refusing to start: missing required environment variable(s)`, add the missing key in the Env tab and deploy again.

If it says `[warn] Node ... is older than 22.13.0`, set the pod to Node 24 or Node 22.13 or newer.

If it says `[warn] node:sqlite is not available in this Node build`, the server is already using the fallback `better-sqlite3` driver, which is installed as a prebuilt binary. Nothing is broken. To install that binary, the pod runs the package install step with scripts allowed; if your npm blocks install scripts, set `SQLITE_DRIVER=better-sqlite3` and allow the `better-sqlite3` install script, or move the pod to Node 24.

## 3. Open the admin panel

The panel is one page and needs no app:

https://meterng.instapods.app/admin/panel

It asks for the admin key and keeps it in the page memory only. Reload the page and the key is gone.

Buttons: Stats, Generate codes, Grant premium, Backup now, Who am I.

- Generate codes: pick weekly or monthly, set the count, and copy each code with its own copy button.
- Grant premium: paste a user id and a number of days.
- Backup now: writes an encrypted backup and sends it to Telegram.
- Who am I: shows the client IP the server sees and the forwarded-for header.

## 4. Check the proxy setting

Open the panel, press Who am I, or call the endpoint:

```bash
curl -s https://meterng.instapods.app/admin/whoami -H "x-admin-key: $ADMIN_KEY"
```

Read `ip`, `remote_address` and `forwarded_for`.

- If `ip` is a client address and `forwarded_for` has a value, `TRUST_PROXY` is right.
- If `ip` equals `remote_address` while `forwarded_for` has a value, the header is ignored. Raise `TRUST_PROXY` to 2.
- If `forwarded_for` is null, the proxy does not send the header. Leave `TRUST_PROXY` at 1.

Run this once from a phone on mobile data, because that is where carrier NAT matters.

## 5. Check it works

From the repository root:

```bash
ADMIN_KEY='your admin key' ./scripts/smoke-test.sh https://meterng.instapods.app
```

The script registers two throwaway accounts, applies a referral code, reads the status, then deletes both accounts. It prints `PASS` for each step.

## 6. Sell premium

Activation codes are single use. Weekly adds 7 days, monthly adds 30 days, and both stack on any time left.

Use the panel, or the API:

```bash
curl -s -X POST https://meterng.instapods.app/admin/codes \
  -H "x-admin-key: $ADMIN_KEY" \
  -H 'content-type: application/json' \
  -d '{"plan":"weekly","count":10}'
```

Give one code to the buyer after the bank transfer. The buyer types it in the app, and the app posts it to `/redeem`.

Grant premium days without a code:

```bash
curl -s -X POST https://meterng.instapods.app/admin/premium \
  -H "x-admin-key: $ADMIN_KEY" \
  -H 'content-type: application/json' \
  -d '{"user_id":"THE-USER-ID","days":30}'
```

Read the numbers:

```bash
curl -s https://meterng.instapods.app/admin/stats -H "x-admin-key: $ADMIN_KEY"
curl -s https://meterng.instapods.app/admin/referrals -H "x-admin-key: $ADMIN_KEY"
```

Delete a test user:

```bash
curl -s -X DELETE https://meterng.instapods.app/admin/user/THE-USER-ID -H "x-admin-key: $ADMIN_KEY"
```

## 7. Backups

- A backup runs every day at 02:00 Lagos time.
- A backup also runs after a premium change, at most once an hour.
- On startup, if the last backup is older than 26 hours, one runs straight away.
- Each backup is a SQLite snapshot, gzipped, then encrypted with AES-256-GCM.
- The last 7 files stay in `/home/instapod/backups`, and each one is sent to your Telegram as a document.
- A failed backup sends a Telegram alert.

Press Backup now in the panel, or:

```bash
curl -s -X POST https://meterng.instapods.app/admin/backup-now -H "x-admin-key: $ADMIN_KEY"
```

Keep the files Telegram sends you. They are the only copy you control. [RESTORE.md](RESTORE.md) explains how to open one.

## 8. Update the server later

1. Change the code.
2. Run `npm test` and `npm run lint` in `server/`.
3. Run `instapods deploy meterng` from `server/`.
4. Keep the same `BACKUP_ENCRYPTION_KEY`. Without it, old backups cannot be opened.
5. Check the log and run the smoke test again.

## Optional: build a ZIP

`npm run zip` in `server/` writes `meter-ng-server.zip` in the repository root, with `package.json` at the archive root. Use it if you ever move off the CLI. The ZIP is not committed.

## Troubleshooting

| Symptom | Cause | Fix |
|---|---|---|
| `Refusing to start` in the log | A required variable is missing | Add it in the Env tab and deploy again. |
| `Refusing to start: ... TELEGRAM_BOT_TOKEN` | `NODE_ENV=production` without Telegram | Add the bot token and chat ID. |
| `No SQLite driver available` | No `node:sqlite` and no `better-sqlite3` binary | Use Node 24, or allow the `better-sqlite3` install script. |
| Accounts vanish after a deploy | `DB_PATH` points inside the uploaded folder | Set `DB_PATH` to `/home/instapod/data/meter-ng.db`. |
| Every client shows the same IP | `TRUST_PROXY` does not match the proxy | Check Who am I, then raise or lower `TRUST_PROXY`. |
| Panel buttons say `unauthorized` | Wrong admin key | Copy the key from your password manager and press Use key again. |
| No Telegram messages | Wrong token or chat ID | Send the bot a message first, then check `getUpdates` for the chat ID. |
| `429` on referral apply | Five wrong codes in one Lagos day for that user, or 200 from one network | Wait for the next Lagos day. |
