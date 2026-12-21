# Deploy the Meter NG server on InstaPods

This guide uses the InstaPods Node.js preset. There is no Docker step and no build step.

The server keeps one account per phone, runs the 7 day trial and the premium clock, runs referrals, sells premium with single-use activation codes, moves an account to a new phone, and sends you encrypted backups on Telegram. It stores no usage data, no SMS and no reports.

## Before you start

Collect these four values first:

1. An admin key: 32 or more random characters. This is the only way into the admin endpoints. Keep it in a password manager.
2. A backup encryption key: 32 or more random characters, different from the admin key. If you lose it, you cannot open your own backups.
3. A Telegram bot token, from @BotFather.
4. Your Telegram chat ID. Send your new bot a message, then open `https://api.telegram.org/bot<TOKEN>/getUpdates` and read `chat.id`.

To generate a key:

```bash
openssl rand -hex 32
```

## 1. Build the upload file

The repository does not store the ZIP. Build it when you need it:

```bash
cd server
npm run zip
```

That writes `meter-ng-server.zip` in the repository root. `package.json` sits at the ZIP root, so the pod runs the app without an app folder setting.

## 2. Create the pod

1. Sign in to InstaPods and create a new pod.
2. Choose the Node.js preset. Do not choose Docker.
3. Choose Node 24, or Node 22.13 or newer. Older versions have no built-in SQLite module and the server refuses to start.
4. Upload `meter-ng-server.zip`.
5. Leave the start command as `npm start`. If the preset asks for one, set it to `npm start`.
6. Do not set an app folder. `package.json` is at the ZIP root.

## 3. Set the environment variables

Open the pod dashboard, find the environment variables section, and add these.

| Variable | Required | Purpose |
|---|---|---|
| `ADMIN_KEY` | always | Password for the `/admin` endpoints. The server refuses to start without it. |
| `BACKUP_ENCRYPTION_KEY` | always | Encrypts every backup. The server refuses to start without it. |
| `TELEGRAM_BOT_TOKEN` | always in production | Sends alerts and backup files. The server refuses to start without it when `NODE_ENV=production`. |
| `TELEGRAM_CHAT_ID` | always in production | Where the bot sends alerts and backups. Same rule. |
| `NODE_ENV` | recommended | Set to `production` on the pod. |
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

Never put these values in the repository. `server/.env.example` lists the names only.

The pod has its own disk, so the database and the backups survive restarts and code redeploys. Keep `DB_PATH` outside the unpacked code folder, as the default already does, so a new upload cannot overwrite the database.

## 4. Start the pod

Open the pod log. You should see:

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

Then open `https://your-pod.instapods.app/health`. You should see `{"ok":true,...}`.

If the log says `Refusing to start: missing required environment variable(s)`, add the missing key in the pod dashboard and restart.

If it says `[warn] Node ... is older than 22.13.0`, change the pod to Node 24 or 22.13 or newer.

## 5. Check the client IP and the proxy setting

InstaPods puts a proxy in front of your pod. This endpoint shows what the server sees:

```bash
curl -s https://your-pod.instapods.app/admin/whoami -H "x-admin-key: $ADMIN_KEY"
```

Read `ip`, `remote_address` and `forwarded_for`.

- If `ip` is a real client address and `forwarded_for` has a value, `TRUST_PROXY` is right.
- If `ip` equals `remote_address` and `forwarded_for` has a value, the server is ignoring the header. Raise `TRUST_PROXY` to 2 and check again.
- If `forwarded_for` is null, the proxy is not sending the header. Leave `TRUST_PROXY` at 1.

Run this from your phone on mobile data once, because that is where the carrier NAT matters.

## 6. Check it works

From your computer, in the repository root:

```bash
ADMIN_KEY='your admin key' ./scripts/smoke-test.sh https://your-pod.instapods.app
```

The script registers two throwaway accounts, applies a referral code, reads the status, then deletes both accounts with the admin key. It prints `PASS` for each step.

## 7. Sell premium

Activation codes are single use. Weekly adds 7 days, monthly adds 30 days, and both stack on any time left.

Create 10 weekly codes:

```bash
curl -s -X POST https://your-pod.instapods.app/admin/codes \
  -H "x-admin-key: $ADMIN_KEY" \
  -H 'content-type: application/json' \
  -d '{"plan":"weekly","count":10}'
```

Give one code to the buyer after the bank transfer. The buyer types it in the app, and the app posts it to `/redeem`.

Grant premium days without a code:

```bash
curl -s -X POST https://your-pod.instapods.app/admin/premium \
  -H "x-admin-key: $ADMIN_KEY" \
  -H 'content-type: application/json' \
  -d '{"user_id":"THE-USER-ID","days":30}'
```

Read the numbers:

```bash
curl -s https://your-pod.instapods.app/admin/stats -H "x-admin-key: $ADMIN_KEY"
curl -s https://your-pod.instapods.app/admin/referrals -H "x-admin-key: $ADMIN_KEY"
```

Delete a test user:

```bash
curl -s -X DELETE https://your-pod.instapods.app/admin/user/THE-USER-ID -H "x-admin-key: $ADMIN_KEY"
```

## 8. Backups

- A backup runs every day at 02:00 Lagos time.
- A backup also runs after a premium change, at most once an hour.
- On startup, if the last backup is older than 26 hours, one runs straight away.
- Each backup is a SQLite snapshot, gzipped, then encrypted with AES-256-GCM.
- The last 7 files stay in `/home/instapod/backups`, and each one is sent to your Telegram as a document.
- If a backup fails, you get a Telegram alert.

Test the backup path now:

```bash
curl -s -X POST https://your-pod.instapods.app/admin/backup-now -H "x-admin-key: $ADMIN_KEY"
```

You should get a file in Telegram within a few seconds. Keep those files. They are the only copy you control. [RESTORE.md](RESTORE.md) explains how to open one.

## 9. Update the server later

1. Run `npm run zip` in `server/`.
2. Upload the new ZIP to the pod.
3. Keep the same environment variables and the same `BACKUP_ENCRYPTION_KEY`.
4. Check the log, then run the smoke test again.

## Troubleshooting

| Symptom | Cause | Fix |
|---|---|---|
| Server exits at once | A required key is missing | Add it in the pod dashboard. |
| `Refusing to start: ... TELEGRAM_BOT_TOKEN` | `NODE_ENV=production` without Telegram | Add the bot token and chat ID. |
| `No SQLite driver available` | Node is older than 22.13 and the optional `better-sqlite3` build failed | Use Node 24, or Node 22.13 or newer. |
| Accounts vanish after an upload | The database sits inside the code folder | Set `DB_PATH` to `/home/instapod/data/meter-ng.db`. |
| Every client shows the same IP | `TRUST_PROXY` does not match the proxy | Check `/admin/whoami`, then raise or lower `TRUST_PROXY`. |
| No Telegram messages | Wrong token or chat ID | Send the bot a message first, then check `getUpdates` for the chat ID. |
| `429` on referral apply | Five wrong codes in one Lagos day for that user, or the network hit 200 | Wait for the next Lagos day. |
| Backup alert says `failed` | Disk full, or the encryption key is empty | Check disk space and the key. |
