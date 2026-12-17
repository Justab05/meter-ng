# Meter NG — Android field build

**APK:** see the GitHub Releases page for the signed APK and its SHA-256.
**Package:** `com.meter.ng`  
**Version:** `0.1.0-field`  
**Min Android:** 8.0 (API 26)  
**Target Android:** 14 (API 34)  

This is a sideloaded field-test build signed with a throwaway field key. It is not a Play Store build. Uninstall any older Meter NG build signed with a different key before installing this one. Keep the signing key if you plan to install updates over this build.

## What changed in this build

- **Focus and saver now capture everything else.** The VPN captures every app except the focus app or the saver-lane apps, over both IPv4 and IPv6, and discards the packets. Meter NG itself is captured too, so nothing bypasses by default.
- **VPN lockdown settings button.** It opens the system VPN settings. Turn on **Always-on VPN** and **Block connections without VPN** for a total cutoff even if Meter NG stops or is killed.
- **System update guard removed.** The main screen no longer has the update guard or device-owner setup. Blocking selected apps (or using saver/focus) already blocks updater traffic that goes through the VPN. A privileged OEM OTA can still bypass a third-party VPN.
- **Show system apps is a clear toggle.** It is grey when system apps are hidden and turns green when they are shown.
- **Lane activation confirms.** Starting focus, saver, block, or seal shows a confirmation message, and Restore normal confirms when data is restored.
- **App detail answers no longer show hourly windows or a foreground/background split.** Android's network buckets are wide and data arrives in bursts, so those numbers were vague and could contradict the app total. The assistant now reports the tracker's app total and points to the day-by-day top-app share.
- **The assistant chat scrolls.** You can drag up and down inside the chat to read older messages. New replies no longer force you to the bottom if you are reading history.
- Data-tracker day windows are anchored to midnight in **Africa/Lagos (WAT, UTC+1)** instead of the device timezone. "Today" no longer starts around 11pm or 1am.
- A new **Yesterday** window (00:00 to 24:00 Lagos) sits between Today and 7 days.
- SMS messages are classified as **purchase**, **balance**, or **promo**. Only purchase messages count toward "data bought". Balance messages are a snapshot and are never added. Promo messages are ignored in totals.
- The report now includes a **day-by-day top-app share** so you can see how concentrated one day was compared with another.
- **Purchase check (new).** Ask the assistant to track a purchase. It finds the matching purchase SMS, reads the phone counters from the purchase time into the next morning, lists the top apps and day-by-day share, and says whether the phone's own numbers add up. It handles Airtel price-only messages (for example N2,499) where the SMS does not state the bundle size.
- **Custom date range (new).** A **Custom** button after 90 days opens start and end calendar pickers. Pick any past date or a range. If you pick a future date, the report says no data was used during that period.
- SMS parsing now reads the **naira price**. A purchase that gives only a price is shown but is not added to the "data bought" total, because the phone cannot turn a price into a plan size.

## Install

```bash
adb install -r MeterNG-field.apk
```

Or copy the APK to the device and allow installs from the file manager.

## First run

0. Choose your phone brand when Meter NG asks. This picks the right permission fix.
1. Tap **Grant VPN permission** and accept the Android VPN prompt.
2. Tap **Grant usage access** and enable Meter NG under **Settings → Special app access → Usage access**.
3. Tap **Grant SMS access** and allow Meter NG to read messages.
4. On Android 13+, allow notifications.
5. Tap **Rescan**.

Meter NG shows a setup dialog on first launch. It lists each permission, explains why it is needed, and gives you a Grant button. You can reopen it with **Review all permissions**.

If a permission is blocked, Meter NG shows short steps for your chosen phone brand and an **Open app info** button. After 3 failed tries it offers a WhatsApp support link.

Usage access is required for automatic foreground detection and per-app mobile counters. SMS access is optional but needed for data-purchase evidence. The VPN itself can still block apps without SMS access.

## If Usage access is greyed out (Android 13+, Tecno/HiOS)

On Android 13 and newer, a sideloaded app can be blocked by "Restricted settings". The Usage access toggle shows "Controlled by Restricted Setting" and will not move.

1. Open Settings > Apps > Meter NG (or long-press the Meter NG icon > App info).
2. Tap the three-dot menu (top right).
3. Tap "Allow restricted settings" and confirm with your PIN, pattern, or fingerprint.
4. Go back to Settings > Apps > Special app access > Usage access > Meter NG and turn on "Permit usage access".
5. In Meter NG, tap "Grant usage access" again. The in-app guide has an "Open app info" button that takes you to step 1.

If "Allow restricted settings" is missing, uninstall and reinstall Meter NG, open it once, then check the three-dot menu again.

### Tecno "Risks May Exist" screen

Tecno/HiOS shows a security scan when a sideloaded app opens. Tap "More" and allow or ignore the warning (or allow Meter NG in Phone Master / App security). This does not replace the Restricted settings step above.

### Keep the VPN alive on HiOS

- Settings > Apps > Meter NG > Battery > Unrestricted / Don't optimize.
- Enable Auto-start and Background activity for Meter NG in HiOS.
- Optional: tap "VPN lockdown settings" in Meter NG and enable Always-on VPN + Block connections without VPN.

### PC fallback (USB debugging)

```bash
adb shell appops set com.meter.ng GET_USAGE_STATS allow
adb shell pm grant com.meter.ng android.permission.READ_SMS
```

## Control modes

### Focus one app

1. Tap an app row to set the focus target.
2. Tap **Enter focus lane**.
3. Meter NG starts the VPN and opens that app.

Only the focus app bypasses the VPN. Every other app, including system apps and Meter NG, is captured and dropped over IPv4 and IPv6. If you open another app, open Meter NG, or lock the screen, Meter NG switches to **SEALED** and all app data is blocked. A 6.5-second grace period covers the initial app launch.

For a cutoff that survives Meter NG being stopped, tap **VPN lockdown settings** and enable **Always-on VPN** and **Block connections without VPN**.

### Saver lane

1. Switch the mode to **Saver lane · allow selected**.
2. Tick the apps that should keep data.
3. Tap **Activate saver lane**.

Ticked apps bypass the VPN. Every other app, including system apps and Meter NG, is captured and dropped over IPv4 and IPv6. This reduces background data. It is not a compression proxy, so it does not guarantee a faster radio link.

For a cutoff that survives Meter NG being stopped, tap **VPN lockdown settings** and enable **Always-on VPN** and **Block connections without VPN**.

### Block selected apps

1. Switch the mode to **Block selected apps**.
2. Tick the apps that should lose data.
3. Tap **Block selected apps**.

Selected apps are captured and dropped. Every other app works normally.

Blocking an app also blocks its updater traffic if that traffic goes through the VPN. There is no separate update guard. A privileged OEM OTA can still bypass a third-party VPN.

### Seal all / restore

- **Seal all** blocks every app.
- **Restore normal** stops the VPN and returns all apps to normal connectivity.

## If another VPN is active

Android allows one VPN at a time. Meter NG yields to the other VPN.

- If another VPN is already active, Meter NG will not start a lane. It shows a message.
- If another VPN starts while a Meter NG lane is active, Meter NG closes its lane, releases the VPN, and posts a notification. The other VPN can then run.
- Turn the other VPN off before starting a Meter NG lane again.

## Wi-Fi and mobile data

Meter NG detects the current connection and shows it in **Live device state** and in the Data tracker (**Connection now**).

- Focus, saver, and block apply on both Wi-Fi and mobile data.
- **Block on Wi-Fi too** is on by default. Turn it off to pause the lane when Wi-Fi is active.
- If Wi-Fi is active and the toggle is off, starting a lane is refused and an active lane stops with a notification.
- The per-app tracker numbers are mobile data. Wi-Fi blocking is handled by the VPN.

PC: the APK is Android-only. See `PC-SUPPORT.md`.

## Google-dependent apps

Gmail, Gemini, Pinterest and similar apps need Play services. **Keep Google services online** (default on) allows Play services, Play Store and the Google app in focus and saver lanes. Turn it off for strict blocking, but those apps may fail.

## Signup, referrals, and trial

- On first accept of the terms, Meter NG sends a random user ID, signup time, brand and optional referral code to the developer ntfy topic. See `SIGNUP-SETUP.md`.
- Each user ID is their referral code.
- First 7 days unlimited; days 7-13 five hours per day; day 14+ two hours per day plus an ad placeholder. Usage resets at Lagos midnight; when the daily limit is reached the app locks until the next day and stops the lane. A notification warns at 80%.
- See `SERVER-SETUP.md` for the backend that keeps the same user ID across a reinstall.
- Premium is 500 naira/month. Payment is not built yet; the lock screen opens WhatsApp.

## Data tracker

Open **Data tracker** from the main screen. It reads Android’s mobile counters for the selected period and ranks every app and system service with any mobile data use.

- **Today**, **Yesterday**, **7 days**, **30 days**, and **90 days** are available.
- **Custom** sits right after 90 days. Tap it, pick a start date, then an end date. You can choose any past date or a range of dates. For a single day, pick the same start and end date.
- If the chosen range is in the future, the report says **no data has been used during this period**. A range that includes today stops at today; future days are not counted.
- Every window is anchored to midnight in Lagos time (WAT, UTC+1), so a day always starts at 00:00 and Yesterday covers 00:00 to 24:00 Lagos.
- System apps are included.
- A hotspot or tethering row appears when the device exposes that bucket.
- Unattributed traffic is shown separately when the phone total is higher than the sum of app and hotspot buckets.
- SMS evidence shows recent carrier messages classified as purchase, balance, or promo. Only purchases count as data bought.
- Enter the carrier dashboard total in the **Compare with your carrier** field. Choose MB or GB, then generate the report.

### What the report answers

The report starts with the short answer, then lists the top apps, system usage, hotspot usage, and unattributed traffic.

It also includes a **day-by-day top-app share**: for each Lagos day it shows the busiest app and what share of that day's mobile data it used. This makes a real day-to-day difference visible. For example, a day where one app explains 98% of the data (a long video stream) looks different from a day where the top app explains 60% and usage is spread across apps. The day-by-day section covers the most recent 31 days.

It then answers two questions:

1. Did your own app use explain the data?
2. Is there a gap between the phone total and the carrier total?

A gap of more than 5% is flagged as worth checking. The report does not accuse the carrier of theft. It says the gap needs an itemized carrier record. A phone cannot prove carrier overbilling because the carrier can see network overhead, billing rules, and plan rounding that the phone cannot.

### SMS evidence limits

SMS parsing runs on the device. Meter NG uses only the parsed amount, date, carrier, and a short snippet. It does not upload messages, send messages, or store full message bodies.

Carrier messages vary, so Meter NG sorts each one into three classes:

- **Purchase** — a confirmation that data was bought or activated, such as "Activation of 2.5GB Daily Plan at N750 was successful and expires on...". Only purchases are added to the "data bought" total.
- **Balance** — a snapshot of what is left, such as "Your data balances: Daily: 478.05MB...". A balance is shown on its own and is never added to purchases. A balance message that ends with a "dial *312#" promo line is still treated as a balance.
- **Promo** — marketing, offers, or a call to action, such as "Enjoy 1GB at N300 by dialing *406*4#". Promos are ignored in totals.

The SMS total is evidence, not a billing record. Some devices restrict SMS access to the default messaging app. If the tracker finds no messages, check the SMS permission and the device’s messaging restrictions.

The SMS list starts with 8 messages. The first **Show more SMS** tap doubles the list to 16. The second tap shows 40, which is five times the original 8. Later taps keep expanding until every parsed message is shown. **Hide extra** appears only after the first expansion. When all messages are visible, it changes to **Hide all**. Either hide action returns the list to 8 messages.

## Data assistant

The bottom of the Data tracker has a local message box. It answers from the current report and Android counters. It is a rules-based assistant, not a general cloud AI. It cannot see your carrier bill.

It can help with:

- Carrier data-balance access for MTN, Airtel, Glo, and 9mobile.
- The NCC unified data balance code, *323#.
- How to copy the carrier figure and paste it into **Compare with your carrier**.
- Top apps and their share of mobile data.
- The total the tracker recorded for a named app, and why hourly windows and a foreground/background split are not shown.
- Hotspot and tethering.
- Unattributed traffic.
- SMS evidence.
- Accuracy and carrier-gap questions.
- Blocking and reducing data.

### Check a data purchase

You can ask the assistant to investigate a purchase instead of just answering a question. For example:

> On the 10th I did 8GB. The purchase SMS says I bought the 2,499 bundle. By the next morning it was 2.5GB. I barely used data, just Telegram and a Chrome page, and it finished in 20 minutes. Help me track this purchase, tell me if it adds up, and give me a report on what consumed my Airtel data from purchase into the next day.

The assistant then:

1. Finds the matching purchase SMS near that date (carrier and price, if you give them).
2. Reads the phone counters from the purchase time into the next morning (12:00 Lagos the next day).
3. Lists the top apps, the day-by-day top-app share, and any balance messages after the purchase.
4. Says whether the phone's own numbers add up to the bundle you gave.

Airtel often confirms a data purchase with only a price and no size. A price cannot be turned into a plan size, so the assistant treats your bundle size as your claim, not a carrier fact. It can still show exactly what the phone recorded. A phone cannot prove carrier overbilling.

You can also tap the **Check a purchase** chip. If the assistant cannot find a matching SMS, it still shows the window and suggests the Custom range.

Tap a quick-question chip or type a question. Use **Copy last answer** to copy the assistant’s latest reply.

Meter NG does not show an hourly spike window or a foreground/background split for an app. Android's network buckets are wide and data arrives in bursts, so those figures are too rough to trust. The app total and the day-by-day top-app share are the reliable views.

### Context and follow-ups

The assistant keeps a small conversation context. It can resolve follow-up words:

- **them**, **they**, **their**, or **the carrier** refers to the last carrier it discussed.
- **it**, **that app**, or **same app** refers to the last app it discussed.
- A bundle amount stays in context, so “why did it finish?” can refer to the previous bundle.

Examples it handles:

- “I bought 8GB and 1GB social but it finished in less than 24 hours.” It explains how to check the 9GB total in the tracker, how social bundles work, and what to compare with the carrier.
- “How can I contact them?” It resolves “them” to the carrier and gives contact steps.
- “How do I use the data tracker?” It gives numbered directions through the tracker.
- “What times did YouTube spike?” or “Did it use data in the background?” It reports the tracker's total for that app and explains that hourly windows and a foreground/background split are too rough to show.

### Carrier contact

Dial 300 from your line. This is the NCC unified customer care code for MTN, Airtel, Glo, and 9mobile. If 300 fails, use the carrier app or the legacy number: MTN 180, Airtel 111, Glo 121, 9mobile 200. Numbers can change.

Ask for an itemized data usage record for the dates. Give your phone number, the bundle amount, and the dates. Ask for a reference number.

### Scenario coverage

The assistant is deterministic, not a neural model trained in the cloud. It uses fixed answers, report data, and an explicit “I’m not sure” fallback. That design prevents invented carrier facts.

A generated test corpus of 22,548 phrasing variants for the existing intents, plus 50,000 purchase-investigation phrasings (date forms, carriers, prices, bundle sizes, and tracking wording), was run against the router with zero routing failures. It also covers custom-range phrases and unrelated questions that must fall back safely.

This is template-based scenario testing, not a trained model and not a guarantee that every possible sentence will be understood. The assistant is deterministic: it uses fixed routing, the current report, and an explicit “I’m not sure” fallback.

## What is accurate

- In focus and saver modes, every app except the focus app or the ticked apps is captured by the VPN and its packets are discarded. This covers IPv4 and IPv6, and includes Meter NG itself.
- Allowed apps bypass the VPN and use the normal network.
- With **Always-on VPN** and **Block connections without VPN** enabled, traffic stays blocked even if Meter NG stops.
- Mobile usage is read from `NetworkStatsManager` when usage access is granted.
- The data tracker ranks every UID with positive mobile traffic, including system apps.
- A hotspot or tethering bucket is shown when the device exposes UID `-5`.
- If mobile counters are unavailable, the app falls back to `TrafficStats` since boot.
- Foreground detection polls `UsageStatsManager` about every 0.9 seconds while focus mode is active.
- Screen-off seals a focus lane immediately.
- SMS parsing runs locally and classifies each message as purchase, balance, or promo. Only purchases are added to "data bought"; balances are a snapshot and promos are ignored in totals.
- Data-tracker windows (Today, Yesterday, 7, 30, and 90 days) are computed in Africa/Lagos time and start at 00:00 Lagos, not the device timezone.
- The report's day-by-day section shows the busiest app and its share for each Lagos day, capped at the most recent 31 days.
- A purchase check reads the phone counters for the window from the purchase SMS into the next Lagos morning and builds the report on the phone.
- A custom range reads the phone counters for the exact start and end dates you pick. A future-only range returns no data.
- The assistant answers from the current report and Android counters. It does not call a cloud AI.
- App detail answers report the tracker's total. Meter NG does not show hourly spike windows or a foreground/background split, because Android's buckets are too coarse for that.

## What is not guaranteed

- OEM privileged system updates may bypass third-party VPN rules.
- Apps that share a UID with the focus app or a saver-lane app bypass together. Android cannot split a shared UID without root.
- Tethering and some privileged OEM or system traffic can bypass a third-party VPN.
- If the VPN service is stopped or revoked, traffic resumes unless **Always-on VPN** and **Block connections without VPN** are enabled.
- Android allows one active VPN. Meter NG yields to another VPN: it refuses to start while one is active and closes its lane if one starts. Turn the other VPN off before starting a Meter NG lane; if you use Always-on VPN, choose Meter NG.
- Saver lane reduces data by blocking background apps; it does not compress HTTPS traffic.
- Opening Meter NG during focus counts as leaving the focus app and seals everything.
- The app does not forward or inspect traffic. It only drops captured packets.
- The data tracker cannot prove carrier overbilling. It can only compare the phone total with a carrier total you enter.
- Some devices do not expose a separate hotspot bucket. Tethering may appear under system or unattributed traffic.
- Some OEMs restrict SMS reads to the default messaging app.
- SMS classification is keyword-based. Unusual carrier wording can be misfiled, so treat the purchase total as evidence, not a bill.
- A price in an SMS does not reveal the plan size. The assistant treats your bundle size as your claim and cannot confirm it.
- Purchase matching is heuristic (carrier, price, nearest date). An unusual SMS wording may not match; the assistant then shows the window and suggests Custom.
- The 50,000 purchase-query corpus is template-based routing coverage, not proof that arbitrary phrasing is understood.
- Custom-range counters depend on the OEM's retention; very old ranges may return partial or no data.
- The day-by-day section is capped at the most recent 31 days; a 90-day window shows daily detail only for the latest 31 days.
- Android's per-app network buckets are too coarse to split an app's data into reliable hourly windows or a foreground/background ratio. Meter NG therefore does not present them.
- No root is used.

## Field-test checklist

- Test on MTN, Airtel, Glo, and 9mobile SIMs.
- Compare Meter NG’s mobile total with the carrier dashboard.
- Open Data tracker and compare the phone total with the carrier total.
- Check that system apps and the hotspot/tethering row appear.
- Check SMS evidence against recent carrier messages.
- On a Tecno/HiOS Android 13+ phone, use the in-app “Grant usage access” guide, enable “Allow restricted settings”, then turn on Usage access. Confirm the tracker reads counters.
- Choose your phone brand on first launch and confirm the permission guide matches it.
- Trigger a blocked permission 3 times and confirm the WhatsApp button appears.
- Confirm the Tecno “Risks May Exist” screen can be allowed or ignored.
- Confirm HiOS battery/auto-start settings keep the VPN running after the screen is off.
- Open **Today** and confirm the window starts at 00:00 Lagos, not around 11pm or 1am (compare against when the first app use of the day appears).
- Open **Yesterday** and confirm it shows one full Lagos day (00:00 to 24:00).
- Check that SMS evidence labels messages as purchase, balance, or promo. Confirm a balance message is not added to the purchase total and a promo is ignored.
- Generate a report and check the **Day by day (top app share)** section. Compare a concentrated day (near 98%) with a spread day (around 60%).
- Tap **Custom** after 90 days, pick a past start and end date, and check the report covers exactly those days.
- Tap **Custom**, pick a future date, generate the report, and confirm it says no data was used during this period.
- Ask the assistant: “on the 10th I bought a 2499 Airtel bundle, track it and tell me if it adds up.” Check that it finds the purchase SMS, shows the window into the next morning, lists top apps, and gives a verdict without accusing the carrier.
- Ask the assistant to check a purchase where the SMS only gives a price. Confirm it says the SMS does not state a bundle size and treats your size as a claim.
- Expand SMS to 16, then 40, then all. Check that Hide extra appears after the first expansion and Hide all appears at the end.
- Ask the assistant about carrier access and copy steps.
- Ask: “I bought 8GB and 1GB social but it finished in less than 24 hours.” Check that it gives tracker directions and explains social bundles.
- Ask: “How can I contact them?” Check that it resolves “them” to the carrier and gives contact steps.
- Ask: “How do I use the data tracker?” Check that it gives numbered directions.
- Ask: “What times did YouTube spike?” and “Did it use data in the background?” Check that it reports the tracker's app total and does not show hourly windows or a background-heavy claim.
- Ask an unrelated question and check that it says it is not sure instead of inventing an answer.
- Ask the assistant about an app's total, spikes, and background use. Confirm it reports the tracker's total and does not show hourly windows or a background-heavy claim.
- After several messages, scroll up and down inside the assistant chat and confirm older messages are reachable.
- Ask the assistant how accurate the report is and whether there is a carrier gap.
- Generate a report with and without a carrier total.
- Time how long focus exit takes to seal.
- Verify the focus app still has data and all other apps do not.
- In saver lane, confirm ticked apps still work and every non-ticked app has no data.
- Open an IPv6-only site or service in a blocked app and confirm it fails too.
- Enable Always-on VPN and Block connections without VPN, stop Meter NG, and confirm no app has data.
- Test saver lane with a browser and a video app.
- Toggle **Show system apps** off and on. Confirm it is grey when off and green when on, and system apps appear only when on.
- Start focus, saver, block, and seal. Confirm each shows a confirmation message; Restore normal confirms too.
- Start another VPN while a Meter NG lane is active. Meter NG should close and the other VPN should connect.
- Try starting a Meter NG lane while another VPN is active. Meter NG should refuse with a message.
- On Wi-Fi, start a lane and confirm blocked apps lose data.
- Turn off Block on Wi-Fi, connect Wi-Fi, and confirm the lane pauses.
- Switch between Wi-Fi and mobile and confirm the Connection row updates.
- Allow Gmail or Gemini in a saver lane and confirm it works with Keep Google services online.
- Accept the terms and confirm the signup notification arrives on the ntfy topic.
- Copy the referral code and confirm a new signup with that code includes it.
- Confirm the header chip shows WI-FI or DATA in bold.
- Test block list with a normal user app and a system app.
- Record whether a blocked system app loses data or bypasses the VPN.
- Run a 30-minute battery check in focus and saver modes.
- Use **Copy diagnostics** after each run.

## Support

- Email: miraclemosesabraham1@gmail.com
- WhatsApp: https://wa.me/2349018484149?text=Hello%2C%20i%20got%20your%20contact%20from%20meter%20ng
- Call: 0708 552 3261, 0704 052 3079

Meter NG is built by JustAb.

## Rebuild

This build uses JDK 21, Android SDK platform 35, build-tools 35.0.0, Gradle 8.11.1, and Android Gradle Plugin 8.7.3. The Gradle wrapper (`gradlew`, `gradle/wrapper/`) was regenerated for this build.

```bash
export JAVA_HOME=/path/to/jdk-21
export ANDROID_HOME=/path/to/android-sdk
cd android
./gradlew --no-daemon assembleRelease lintRelease
```

The unsigned release APK is at:

```text
android/app/build/outputs/apk/release/app-release-unsigned.apk
```

Sign it with `apksigner` and your own keystore. `apksigner` prompts for the passwords. Never commit a keystore or its passwords.

```bash
$ANDROID_HOME/build-tools/35.0.0/apksigner sign \
  --ks /path/to/your.keystore \
  --ks-key-alias your-alias \
  --out MeterNG-field.apk \
  android/app/build/outputs/apk/release/app-release-unsigned.apk
```

Run the unit tests (timezone windows and SMS classification) with `./gradlew testReleaseUnitTest`. Sign with your own release key for production. The supplied APK is signed with the local field key for field testing only.
