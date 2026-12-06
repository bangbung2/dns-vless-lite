# Android 0.1.11 — ARMv7a, ARM64-v8a, Universal APKs

The Gradle release task now generates three independently installable APKs (not a split-APK bundle requiring a separate installer):

| Asset suffix | Native ABIs | Size |
|---|---|---|
| `armeabi-v7a.apk` | ARM 32-bit only | 3,497,737 bytes |
| `arm64-v8a.apk` | ARM 64-bit only | 3,333,893 bytes |
| `universal.apk` | Both ARM 32-bit and ARM 64-bit | 6,746,022 bytes |

Install only one variant. Choose ARM64-v8a for a 64-bit ARM Android OS, ARMv7a for a 32-bit ARM Android OS, or Universal when unsure. None of these includes x86/x86_64 support. The CPU model alone is not enough for older phones that run a 32-bit OS on a 64-bit CPU.

All three APKs have application id `id.dns.vlesslite`, versionCode 12/versionName 0.1.11, min API26, target API35, and the same existing signing certificate. Install over the existing app without uninstalling/clearing data. Variant switching is supported only when the target APK matches the device OS ABI.

Features and connection behavior are unchanged from 0.1.10: encrypted multi-profiles, split account editor, screenshots, colored diagnostics, automatic byte-size units. Native libraries and TunnelService are unchanged. No VPS changes.

## Validation
Android release build and lint passed (0 errors, 3 localization warnings). All three signed APKs passed signature verification and 16KiB zip alignment. Each APK's native ABI inventory was verified and every packaged native library compared byte-for-byte to 0.1.10. Production DEX scan found no account UUID literals. Physical-device installation/UI/connectivity were not tested in this environment.

## Building
`./gradlew assembleRelease` produces `app-armeabi-v7a-release-unsigned.apk`, `app-arm64-v8a-release-unsigned.apk`, and `app-universal-release-unsigned.apk` under `android/app/build/outputs/apk/release/`. Locally built outputs are unsigned; private release signing keys are never published.
