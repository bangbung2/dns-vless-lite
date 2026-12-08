# Android 0.1.15 — profile import (paste backup block or link)

## Behavior
- New **Impor profil** button in the Profiles tab, next to "Tambah profil DNSTT".
- Opens a paste field that accepts either:
  1. The full text block produced by the 0.1.14 **Export** feature (lines: `Profil`, `Tautan`, `QTYPE`, `Resolver`, `Mode sesi`, `Buffer throughput`), or
  2. A raw `dnstt://...` account link.
- The imported link is parsed and validated with the same rules as manual entry (UUID, host, port, qtype, resolver, transport). Name, QTYPE, resolver, session mode, and buffer flag are taken from the block when present; sensible defaults are used for a raw link.
- The imported profile is saved encrypted (Android Keystore AES-GCM) and selected automatically. Invalid input shows an inline error and keeps the dialog open.
- Export/import round-trip: Export from one device, paste the block into Import on another device to restore the account.
- Version bumped to versionCode 16 / versionName 0.1.15.

## Packages
Three independently installable APKs: ARMv7a, ARM64-v8a, Universal. Package `id.dns.vlesslite`, versionCode 16/versionName 0.1.15, Android 8+ (target API35). Same signing certificate as 0.1.13/0.1.14 (users can update in place without uninstalling).
