# Android 0.1.14 — profile export (copy to clipboard)

## Behavior
- New **Export** button on every saved profile in the Profiles tab, next to Gunakan, Edit, and Hapus.
- Export copies a plain-text backup block of the profile to the clipboard: name, DNSTT link (URI), QTYPE, resolver, session mode, and buffer-throughput flag.
- Copy the block anywhere: notes, chat, file, or another device. Pasting it back is done by adding a new profile and filling the fields (or pasting the link into the editor's link field).
- Export is an explicit user action; the copied block contains the account link, so treat it like a secret. The app itself still stores profiles encrypted on the device (Android Keystore AES-GCM).
- Version bumped to versionCode 15 / versionName 0.1.14.

## Packages
Three independently installable APKs: ARMv7a, ARM64-v8a, Universal. Package `id.dns.vlesslite`, versionCode 15/versionName 0.1.14, Android 8+ (target API35). Same signing certificate as 0.1.13 (users who installed 0.1.13 can update in place without uninstalling).
