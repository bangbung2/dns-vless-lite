# Android 0.1.17 — IPv6 DNS resolver support

## Behavior
- DNS resolver now accepts **IPv6** addresses end to end: detection, manual entry, check, and the live VPN relay.
- Canonical form for IPv6 is `[IPv6]:port` (e.g. `[2001:4860:4860::8888]:53`); IPv4/domain form (`1.1.1.1:53`) is unchanged.
- **Cek DNS bawaan operator** lists IPv6 DNS servers reported by the active network and checks them over IPv6 with the same TXT google.com probe.
- Manual resolver field accepts IPv6 input; validation uses literal parsing only (no DNS lookups for validation).
- The one-shot DNS check (`Cek DNS resolver`) and the operator DNS check open an IPv6 socket when the resolver is IPv6.
- The VPN DNS relay parses `[IPv6]:port` and forwards queries over IPv6.
- Version bumped to versionCode 18 / versionName 0.1.17.

## Packages
Three independently installable APKs: ARMv7a, ARM64-v8a, Universal. Package `id.dns.vlesslite`, versionCode 18/versionName 0.1.17, Android 8+ (target API35). Same signing certificate as previous releases (update in place is supported).
