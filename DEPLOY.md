# Deploy the Meter NG server on InstaPods

This guide takes you from the ZIP to a working server. It assumes the InstaPods Node.js preset and no Docker.

The server does five things:

- keeps one account per phone, locked to a hashed device ID,
- runs the 7 day trial and premium clock,
- runs referral codes and rewards,
- sells premium through single-use activation codes,
- moves an account to a new phone with a recovery code, and sends you encrypted backups on Telegram.

It stores no usage data, no SMS and no reports. Those stay on the phone.

## Before you start

Collect these four values first:

1. An admin key: 32 or more random characters. This is your only way into the admin endpoints. Keep it in a password manager.
2. A backup encryption key: 32 or more random characters. Different from the admin key. If you lose it, you cannot open your own backups.
3. A Telegram bot token, from @BotFather.
4. Your Telegram chat ID. Send your new bot a message, then open `https://api.telegram.org/bot<TOKEN>/getUpdates` and read `chat.id`.

To generate a key on Linux or macOS:

```bash
openssl rand -hex 32
```

## 1. Create the app

1. Sign in to InstaPods and choose to create a new app.
2. Pick the Node.js preset. Do not pick Docker.
3. Choose Node 22 or newer. Node 24 is best, because it includes the built-in SQLite module.
4. Connect the repository, or upload `meter-ng-server.zip` and set the app folder to `server`.
5. Set the start command to `npm start`.

The server has no build step. `npm install` is enough.

## 2. Add a disk for the database

The database must live outside the code folder, because every deploy replaces the code folder.

1. Add a persistent volume.
2. Mount it at `/home/instapod`.
3. Leave `DB_PATH` at its default: `/home/instapod/data/meter-ng.db`. The server creates the folder and the file at startup.
4. Leave `BACKUP_DIR` at its default: `/home/instapod/backups`. The server keeps the last 7 encrypted backups there.

If your plan does not include a disk, set `DB_PATH` to a path inside the mounted volume anyway. Without a disk, a redeploy wipes the accounts.

## 3. Set the environment variables

Paste these into the InstaPods environment panel.

| Variable | Required | Purpose |
|---|---|---|
| `ADMIN_KEY` | yes | Password for the `/admin` endpoints. The server refuses to start without it. |
| `BACKUP_ENCRYPTION_KEY` | yes | Encrypts every backup. The server refuses to start without it. |
| `TELEGRAM_BOT_TOKEN` | recommended | Sends alerts and backup files. |
| `TELEGRAM_CHAT_ID` | recommended | Where the bot sends alerts and backups. |
| `DB_PATH` | no | Database file. Default `/home/instapod/data/meter-ng.db`. |
| `BACKUP_DIR` | no | Backup folder. Default `/home/instapod/backups`. |
| `PORT` | no | InstaPods sets this. The local default is 3000. |
| `BACKUP_KEEP` | no | How many backups to keep. Default 7. |
| `DAILY_PASS_ENABLED` | no | Turns on 100 naira daily passes. Default false. |
| `TRIAL_DAYS` | no | Trial length. Default 7. |
| `REFERRAL_BONUS_DAYS` | no | Trial days for a friend's code. Default 3. |
| `REFERRAL_REWARD_DAYS` | no | Premium days for the referrer. Default 7. |
| `REFERRAL_REWARD_MONTHLY_CAP_DAYS` | no | Monthly reward cap. Default 30. |
| `RECOVERY_COOLDOWN_DAYS` | no | Days between phone moves. Default 30. |
| `RATE_LIMIT_MAX` | no | Requests per minute per IP. Default 120. |
| `TRUST_PROXY` | no | Proxy hops in front of the app. Default 1. Keep it unless your host adds more. |

Never put these values in the repository. `server/.env.example` lists the names only.

## 4. Deploy

1. Press deploy.
2. Open the build log. You should see:

```text
[start] sqlite driver: node:sqlite
[start] database: /home/instapod/data/meter-ng.db
[start] backups: /home/instapod/backups (keep 7)
[start] Meter NG server listening on 3000
```

3. Open `https://your-app.instapods.app/health`. You should see `{"ok":true,...}`.

If the log says `Refusing to start: missing required environment variable(s)`, add the missing key in the panel and redeploy.

If the log says `No SQLite driver available`, set the Node version to 22.13 or newer, or to 24.

## 5. Check it works

From your computer:

```bash
ADMIN_KEY='your admin key' ./scripts/smoke-test.sh https://your-app.instapods.app
```

The script registers two throwaway accounts, applies a referral code, reads the status, then deletes both accounts with the admin key. It prints `PASS` for each step.

## 6. Sell premium

Activation codes are single use. Weekly adds 7 days, monthly adds 30 days, and both stack on any time left.

Create 10 weekly codes:

```bash
curl -s -X POST https://your-app.instapods.app/admin/codes \
  -H "x-admin-key: $ADMIN_KEY" \
  -H 'content-type: application/json' \
  -d '{"plan":"weekly","count":10}'
```

Give one code to the buyer after the bank transfer. The buyer types it in the app, and the app posts it to `/redeem`.

Grant premium days to one user without a code:

```bash
curl -s -X POST https://your-app.instapods.app/admin/premium \
  -H "x-admin-key: $ADMIN_KEY" \
  -H 'content-type: application/json' \
  -d '{"user_id":"THE-USER-ID","days":30}'
```

Read the numbers:

```bash
curl -s https://your-app.instapods.app/admin/stats -H "x-admin-key: $ADMIN_KEY"
curl -s https://your-app.instapods.app/admin/referrals -H "x-admin-key: $ADMIN_KEY"
```

Delete a test user:

```bash
curl -s -X DELETE https://your-app.instapods.app/admin/user/THE-USER-ID -H "x-admin-key: $ADMIN_KEY"
```

## 7. Backups

- A backup runs every day at 02:00 Lagos time.
- A backup also runs after a premium change, at most once an hour.
- On startup, if the last backup is older than 26 hours, one runs straight away.
- Each backup is a SQLite snapshot, gzipped, then encrypted with AES-256-GCM.
- The last 7 files stay in `/home/instapod/backups`, and each one is sent to your Telegram as a document.
- If a backup fails, you get a Telegram alert.

Test the backup path now:

```bash
curl -s -X POST https://your-app.instapods.app/admin/backup-now -H "x-admin-key: $ADMIN_KEY"
```

You should get a file in Telegram within a few seconds. Keep those files. They are the only copy you control.

## 8. Update the server later

1. Deploy the new code.
2. The database and backups stay on the disk, so accounts survive.
3. Run the smoke test again.

## Troubleshooting

| Symptom | Cause | Fix |
|---|---|---|
| Server exits at once | `ADMIN_KEY` or `BACKUP_ENCRYPTION_KEY` is missing | Add both in the panel. |
| `No SQLite driver available` | Node is older than 22.13 and the optional `better-sqlite3` build failed | Use Node 24, or Node 22.13 or newer. |
| Accounts vanish after a deploy | The database is inside the code folder | Mount a disk and set `DB_PATH` to `/home/instapod/data/meter-ng.db`. |
| No Telegram messages | Wrong token or chat ID | Send the bot a message first, then check `getUpdates` for the chat ID. |
| `429` on referral apply | Five wrong codes in one Lagos day, or too many from one network | Wait for the next Lagos day. |
| Backup alert says `failed` | Disk full, or the encryption key is empty | Check disk space and the key. |
