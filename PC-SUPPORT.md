# PC support

Meter NG is an Android app. The APK cannot run on Windows, macOS, or Linux, and this repository does not include a PC app yet.

A PC version is a separate application, not a port of the APK. What it would need:

- Connection detection: Wi-Fi, Ethernet, and mobile modem, using each OS's network APIs.
- Per-process network usage: Windows ETW/IP Helper, macOS `nettop`/NetworkExtension, Linux eBPF/`nethogs`. These need admin or root and differ by OS.
- Per-app blocking: Windows Filtering Platform or Windows Firewall rules, macOS NetworkExtension/`pf`, Linux `nftables`/cgroups. All need admin or root and OS-specific code.
- No SMS evidence: PCs do not expose SMS, so the purchase and balance checks cannot work.
- No exact Android per-app byte counters: PC usage numbers come from different sources and will not match the phone.

A realistic PC version could do:

- Windows first: detect Wi-Fi/Ethernet, list active processes and connections, and block selected programs with Windows Firewall rules (admin).
- macOS and Linux later, each with its own firewall and network APIs.

It cannot do without extra privileges:

- Block apps without admin or root.
- Read another device's traffic through a hotspot.
- Prove carrier overbilling.

Status: beta companion built. The `pc/` folder contains a Java Swing app that detects the connection, shows interface totals, lists processes, and blocks selected programs with Windows Firewall (admin). It does not have per-app byte counts on Windows yet, no SMS evidence, and no blocking on macOS/Linux. Download `MeterNgPC.zip` from the PC release.
