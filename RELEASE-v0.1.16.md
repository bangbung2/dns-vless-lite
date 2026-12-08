# Android 0.1.16 — operator DNS check and pick

## Behavior
- New **Cek DNS bawaan operator** button in the Home connection settings, next to the manual resolver check.
- Detects the DNS servers of the **active network** (operator/carrier DNS) via the active network's link properties, falling back to `/system/etc/resolv.conf` when nothing is reported.
- Shows each detected server in a dialog and **checks it automatically** with the same TXT google.com probe used elsewhere (latency + TXT response or failure reason).
- **Tap a server to select** the one you want to use, then press **Terapkan ke profil**: the chosen DNS (port 53) is written into the resolver fields, ready to be saved with the existing **Simpan pengaturan** button.
- If no DNS is detected on the current network, a clear message is shown instead of an empty dialog.
- Version bumped to versionCode 17 / versionName 0.1.16.

## Packages
Three independently installable APKs: ARMv7a, ARM64-v8a, Universal. Package `id.dns.vlesslite`, versionCode 17/versionName 0.1.16, Android 8+ (target API35). Same signing certificate as previous releases (update in place is supported).
