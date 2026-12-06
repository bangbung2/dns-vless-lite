# Android 0.1.8 — split account editor

## Changes
- Includes the 0.1.7 native UI, new original logo, encrypted multi-profile store (up to 30 entries), screenshot permission, and three tabs.
- Replaces mandatory long-URI editing with individual fields: profile name, UUID (masked by default), server hostname/IP, server port, tunnel domain, DNS resolver hostname/IP, DNS resolver port, QTYPE.
- Optional collapsed `Punya tautan? Impor otomatis` section reads a DNSTT URL and fills the fields. Markdown-style links are normalized. The URL fragment can provide the profile name. Import text is cleared after a successful parse and is never saved as an extra clipboard/import history.
- Home resolver address and port also use separate fields.
- Saving validates port range and UUID/domain syntax, and highlights the affected field. Empty port defaults to 53. Existing resolver/QTYPE/mode/buffer preferences are retained when editing an existing account.
- No built-in accounts or user credentials. All account data remains in the encrypted local vault. Existing profiles stay compatible.
- Same UDP connection engine. All four ARM64/ARM32 native libraries are byte-identical to 0.1.7. No VPS or relay changes are part of this update.

## Installation
Install `DNS-VLESS-Lite-v0.1.8-universal.apk` over the prior application without uninstalling/clearing data. Package `id.dns.vlesslite`, version code 9, min API26, target API35. The signing certificate matches earlier versions.

Add/edit an account from Profil. To avoid typing, use the optional import section once, inspect the separated fields, and save. Changing profiles requires disconnecting the VPN first. Screenshots are allowed; do not expose UUIDs or private profile names in shared screenshots.

## Checks performed
- Android release build passed; lint: 0 errors, 3 localization warnings.
- AccountFields JVM tests: six QTYPEs, all field mappings, normalization, default/custom port, invalid port/UUID/host validation, Markdown URL import, fragment decoding.
- ProfileStore JVM tests: migration and 30-profile storage/selection/edit/deletion roundtrip, corrupt-data preservation. The test Context/Vault are fakes outside app source sets; device Keystore was not exercised.
- Existing TunnelConfigTest and PathDiagnosticsTest passed.
- APK signing v2/v3 and 16KiB zip alignment verified.
- Four native library files verified identical to 0.1.7.
- Production DEX checked: zero literal account UUIDs; the user's supplied hostnames are absent.

Not tested on a physical device/emulator. No claim of new cellular-resolver compatibility or speed improvements.

## GitHub publication status at preparation
The public repository was cloned successfully. Source changes were committed locally, but the push attempt failed because no GitHub authentication was available in this session. No public release URL is asserted for 0.1.8. The source zip and patch are provided independently of GitHub publication. Repository visibility is not changed.
