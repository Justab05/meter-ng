# Signup notifications

Meter NG sends a new-user notification when a user accepts the terms.

- Service: ntfy.sh
- Topic: `meterng-signups-7c1f4a9e2b6d8f30`
- Subscribe: install the ntfy app (Android, iOS, or web) and subscribe to that topic, or open:
  https://ntfy.sh/meterng-signups-7c1f4a9e2b6d8f30

Each notification contains:

- Stable user ID (derived from a hashed device identifier)
- Signup time
- Optional referral code (the referrer's user ID)
- Phone brand and device model
- App version

No SMS, contacts, or personal data are sent. The notification is best-effort: if the phone is offline at signup, it is not retried yet.

To use a different topic, change `SignupNotifier.TOPIC` in
`android/app/src/main/java/com/meter/ng/SignupNotifier.java` and rebuild. The repo is public, so use a long random topic and treat it as semi-public.
