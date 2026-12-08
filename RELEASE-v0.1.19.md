# Android 0.1.19 — update check crash fix and DNS operator selection highlight

## Behavior
- **Fixed force close in the in-app update check**: the GitHub API callback (`onLatest`, `onSame`, `onError`) and the download callbacks (`done`, `fail`, progress) were fired from a background thread but touched UI directly (`dismiss()`, `toast()`, `show()`, `startActivity`), raising `CalledFromWrongThreadException` and crashing the app the moment the check returned. All callbacks now land on the main thread via `runOnUiThread`, so **Cek update apk** no longer crashes while loading.
- **Visible DNS operator selection**: tapping a DNS server row in the operator DNS dialog now highlights it with a clear blue background (`#2a5d8a`) and turns the IP text mint, so the selected row is obvious. Unselected rows stay on the edge tone.
- Version bumped to versionCode 20 / versionName 0.1.19.

## Stability
- No new dependencies; the build stays self-contained.
- `updateChecking` is reset on every `render()` so the check state cannot get stuck after switching tabs.

## Packages
Three independently installable APKs: ARMv7a, ARM64-v8a, Universal. Package `id.dns.vlesslite`, versionCode 20/versionName 0.1.19, Android 8+ (target API35). Same signing certificate as previous releases (update in place is supported).
