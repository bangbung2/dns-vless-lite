# DNS VLESS Lite 0.1.7 — UI & profiles

## User-facing changes
- Native Java UI with navy/mint styling and a new original vector logo.
- Three tabs: Beranda, Profil, Log.
- Large connection/disconnection control and clearer VPN state. No claim that VPN-active means internet works.
- Up to 30 named DNSTT profiles, add/edit/delete/select. Profile names, account URLs, resolver settings, QTYPE, session mode, and buffer selection are stored together in an encrypted Android Keystore-backed vault slot.
- Legacy single account is migrated into `Profil saya` on first successful read. Existing active-profile slot remains compatible with the VPN service.
- Screenshots permitted through ordinary Android screenshot controls. No screenshot/storage permission or screenshot button is added. Account text is masked in the editor by default; a warning accompanies explicit reveal.
- Log tab has readable diagnostics and copy action; it does not add a persistent session history or more detailed native startup errors.
- No bundled accounts, credentials, advertisements, web UI, or external UI dependencies.
- Whole-phone VPN and UDP transport retained. The four native library files are byte-identical to 0.1.6-test. TunnelService changed only for notification icon/title/text, not connection behavior.

## Install
Install `DNS-VLESS-Lite-v0.1.7-universal.apk` over the existing DNS VLESS Lite app; do not uninstall or clear app data first. Package id `id.dns.vlesslite`, version code 8, Android 8+ (API26), target API35. Universal ARM64 + ARM32.

Open Profil to choose or add an account. The old account should appear as `Profil saya`. Connect using the same known-working settings; this is a UI update, NOT a fix for recursive resolver/cellular compatibility.

Profile changes are blocked while VPN is active/starting. Home settings can be saved for the next connection; they do not alter an already-running tunnel. Before sharing screenshots, avoid the editor's account-reveal option. Profile names/domains/resolver addresses can still be visible.

## Validation performed
- Android Gradle release build passed.
- Android lint: 0 errors, 2 localization warnings (Indonesian strings).
- JVM tests: empty store, legacy migration, 30-profile serialization roundtrip, selection, rename, deletion, invalid selection recovery, corrupt-data preservation, six QTYPE setting reconstruction. Android Context and Vault are mocked for these model tests; real Android Keystore was NOT exercised on a device.
- Existing TunnelConfigTest and PathDiagnosticsTest passed.
- Four native libraries verified byte-for-byte identical to 0.1.6-test.
- APK v2/v3 signature verification and 16KiB zip alignment passed. Certificate matches prior release: `99ecb10b1e5c96e4258e912ec10c213150ee79c5d9b3a7b257e8305d36521851`.
- Private known-account UUID scan of APK DEX passed.

Not tested: physical-device UI rendering, screenshot operation on the user's Android build, real Keystore migration, connectivity on phone, throughput changes. No emulator/device UI automation was performed. No VPS changes were made for this release.

## Source
`android/` contains the app and packaged native libraries/licenses. `core/` and build script are retained from the prior independent project for rebuilding the core. `test-support/` contains JVM-only fake Context/Vault and must never be included in the Android app. It is outside Android's app source sets.
