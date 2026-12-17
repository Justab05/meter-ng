# Meter NG PC Companion (beta)

Requirements: Java 17 or newer.

Run:

- Windows, no Java install: download `MeterNgPC-Windows.zip` from the PC release, unzip it, open the `Start Meter NG` folder, and double-click `MeterNG.exe`. The Windows Java runtime is included, and no console window opens.
- To block apps, right-click `MeterNG.exe` and choose **Run as administrator**.
- If SmartScreen warns, click **More info → Run anyway**.
- Fallback if the exe is blocked: double-click `Start Meter NG.bat` (also uses the bundled runtime).
- Linux: `./run-linux.sh`
- macOS: `./run-mac.command`
- Or with Java 17+: `java -jar MeterNgPC.jar`

What it does:

- Detects Wi-Fi, Ethernet, or another active connection.
- Shows interface data totals since boot.
- Lists running processes.
- On Windows, blocks selected programs with Windows Firewall. Run it as administrator.

What it does not do yet:

- Per-app byte counts on Windows need native ETW code. This beta shows interface totals only.
- No SMS evidence.
- Blocking on macOS and Linux is not implemented.

Notes:

- Windows Firewall rules are named `Meter NG block <hash>`. Unblock from the app.
- Do not block system processes.
- Built by JustAb. Do not copy or rebrand this app.
