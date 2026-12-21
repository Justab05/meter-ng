# Restore a Meter NG backup

Backups arrive on your Telegram as `meter-ng-YYYYMMDD-HHmmss-reason.db.gz.enc`.
Each one is a SQLite snapshot, gzipped, then encrypted with AES-256-GCM.

To open one you need the same `BACKUP_ENCRYPTION_KEY` the server used. Without that key the file cannot be opened. Nobody can help you recover it.

## What you need

- The `.db.gz.enc` file from Telegram.
- `BACKUP_ENCRYPTION_KEY` from your password manager.
- The server code, so you can run `server/restore.js`. Node 22.13 or newer is enough; no packages are needed for the decrypt step.

## 1. Download the file

In Telegram, tap the backup document and choose save or download. Put it somewhere safe on your computer.

## 2. Check the file

```bash
ls -l meter-ng-*.db.gz.enc
```

A real backup starts with the bytes `MNGBAK01`. Check it:

```bash
head -c 8 meter-ng-*.db.gz.enc
```

If you see something else, you downloaded the wrong file or it is damaged.

## 3. Decrypt and unpack

Run this from the `server` folder:

```bash
cd server
BACKUP_ENCRYPTION_KEY='your key' node restore.js ~/Downloads/meter-ng-20261221-020000-daily.db.gz.enc ./restored.db
```

The script:

1. checks the `MNGBAK01` header,
2. decrypts with AES-256-GCM and rejects a wrong key or a tampered file,
3. gunzips the SQLite file,
4. writes `restored.db` with owner-only permissions,
5. opens the file read only and prints how many users and codes it holds.

If the key is wrong you get `Unsupported state or unable to authenticate data`. The file is fine; the key is not.

## 4. Put it back on the server

You need the app stopped, because SQLite must not be written while you swap the file.

1. Stop the app in the InstaPods panel.
2. Note the current database path. It is `DB_PATH`, by default `/home/instapod/data/meter-ng.db`.
3. Keep the old file as a fallback: rename `meter-ng.db` to `meter-ng.db.broken`.
4. Upload `restored.db` to the data folder and rename it to `meter-ng.db`.
5. Remove any leftover `meter-ng.db-wal` and `meter-ng.db-shm` files next to it.
6. Start the app.
7. Open `/health`, then run the smoke test.

```bash
ADMIN_KEY='your admin key' ./scripts/smoke-test.sh https://your-app.instapods.app
```

## 5. Check the accounts

```bash
curl -s https://your-app.instapods.app/admin/stats -H "x-admin-key: $ADMIN_KEY"
```

Compare `users.total` and `codes.unused` with what the restore step printed. If they match, the restore worked.

## Common problems

| Problem | Cause | Fix |
|---|---|---|
| `BACKUP_ENCRYPTION_KEY is not set` | The key is missing from the command | Add it in front of the command, as shown above. |
| `Unsupported state or unable to authenticate data` | Wrong key, or the file was changed in transit | Try the other key you used, and download the file again from Telegram. |
| `Backup file does not start with the Meter NG magic bytes` | Wrong file, or a file that is not a backup | Download the `.db.gz.enc` file again. |
| App starts but every user is gone | `DB_PATH` points somewhere else | Check `DB_PATH` in the panel. The log prints the path at startup. |
| `database is locked` after restore | The old `-wal` file is still there | Stop the app, delete `meter-ng.db-wal` and `meter-ng.db-shm`, start again. |

## If you lose the encryption key

The backups cannot be recovered. This is the point of encrypting them.

Keep two copies of `BACKUP_ENCRYPTION_KEY` in two places, for example a password manager and a printed copy in a safe. Never keep it in the repository, in a screenshot, or in a chat with yourself.
