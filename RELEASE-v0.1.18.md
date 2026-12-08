# Android 0.1.18 — in-app APK update

## Behavior
- New **Cek update apk** button in the Log & diagnostik tab. It asks the GitHub release API for the latest version and compares it with the installed version.
- If a newer release exists, an **Update tersedia** dialog offers **Unduh & pasang**: the APK is downloaded straight from the GitHub release and installed with the system package installer — no sideloading, no browser needed.
- If the installed APK is already the latest, the button confirms "Apk sudah versi terbaru (x.y.z)".
- Download progress is shown in a non-cancelable dialog. If the install permission is not yet granted, it is requested first; if denied, a clear message points to the app settings.
- Added `REQUEST_INSTALL_PACKAGES` permission and a minimal `UpdateProvider` so the downloaded APK can be handed to the system installer (no external dependency added, build stays self-contained).
- Version bumped to versionCode 19 / versionName 0.1.18.

## Stability
- Update check runs on a background thread with 8-second timeouts; network errors are surfaced as toasts, never crash the app.
- Version comparison is numeric per segment (e.g. 0.1.18 > 0.1.17).
- The updater only downloads the universal APK asset from the release.

## Packages
Three independently installable APKs: ARMv7a, ARM64-v8a, Universal. Package `id.dns.vlesslite`, versionCode 19/versionName 0.1.18, Android 8+ (target API35). Same signing certificate as previous releases (update in place is supported).
