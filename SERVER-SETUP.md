# Small server for Meter NG

## Why

Meter NG is offline-first. The phone stores usage, SMS evidence, reports, and the VPN state. The server only stores:

- user identity, so a reinstall on the same device gets the same user ID,
- trial start and premium expiry,
- referral code and referrer,
- signup events.

It does not need SMS, contacts, or per-app usage.

## How the reinstall check works

- The app derives a stable user ID from a hashed Android device identifier plus the package name.
- It also sends a device hash: SHA-256 of the same device identifier plus the package name.
- On first signup, the server stores `device_hash -> user_id`.
- On reinstall, the app sends the same `device_hash`; the server returns the existing `user_id` and trial/premium record.
- If the phone is offline, the app uses its local cache; the server syncs when the phone is online.
- A factory reset or a new device changes the device hash. The user gets a new ID unless you add a login or a recovery code.

## What you need

- Node 20 + SQLite (the example is in `server/`).
- A domain with HTTPS (Render, Fly.io, Railway, or a small VPS).
- An admin key for the premium and referral endpoints.

## Run locally

```bash
cd server
npm install
node index.js
```

The server listens on port 8080 and writes `meter-ng.db` in the `server/` folder.

```bash
curl http://localhost:8080/health
```

## Test the reinstall behaviour

```bash
curl -X POST http://localhost:8080/register \
  -H 'Content-Type: application/json' \
  -d '{"userId":"u1","deviceHash":"dev1","brand":"Tecno","referralCode":"","appVersion":"0.1.0-field"}'
```

Call it again with the same `deviceHash` and a different `userId`. The server returns the original `u1`, so a reinstall does not create a new user.

Premium:

```bash
curl -X POST http://localhost:8080/admin/premium \
  -H 'Content-Type: application/json' \
  -H 'x-meter-key: change-me' \
  -d '{"userId":"u1","premiumUntil":1893456000000}'
```

Referral counts:

```bash
curl -H 'x-meter-key: change-me' http://localhost:8080/admin/referrals
```

## Deploy

- Render, Fly.io, or Railway: create a Node service, set `ADMIN_KEY` to a long random string, attach a persistent disk for `meter-ng.db`, and enable HTTPS.
- Or a small VPS: run behind Caddy or Nginx with HTTPS, and keep it alive with systemd or pm2.
- Back up `meter-ng.db` regularly.

## App integration (next step)

1. Add `SERVER_URL` to the app.
2. On terms accept, compute `userId` and `deviceHash`, then POST `/register` with brand, referral code, and app version.
3. Store `trialStart` and `premiumUntil` from the response in local preferences.
4. On launch, if online, GET `/user/:userId` to refresh; if offline, use the cached values.
5. Trial and premium checks use the cached values. The phone remains the main server for usage and SMS.

## Security and privacy

- Send a hashed device identifier, never the raw ANDROID_ID.
- Use HTTPS.
- Keep `ADMIN_KEY` on the server only.
- Rate-limit `/register`.
- Store the minimum data and comply with NDPR.
- A determined user can still use a new device or factory reset. The server is the enforcement point for premium and trial.
