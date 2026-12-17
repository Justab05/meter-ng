# Meter NG PC Companion (beta)

Requirements: Java 17 or newer.

Run:

- Windows, no Java install: download `MeterNgPC-Windows.zip` from the PC release, unzip it, open the `Start Meter NG` folder, and double-click `Start Meter NG.bat`. The Windows Java runtime is included.
- Windows, with Java 17+ installed: double-click `Start Meter NG.bat` or `run-windows.bat`.
- Linux: `./run-linux.sh`
- macOS: `./run-mac.command`
- Or: `java -jar MeterNgPC.jar`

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
