# Android 0.1.9 — contrasting diagnostic colors

## Changes
- Log tab separates VPN status, color legend, path checks, traffic overview, and collapsible technical details.
- Every diagnostic row has a textual severity label as well as a color: green OK, amber TUNGGU/PERINGATAN, pink-red GAGAL, blue INFO, gray NONAKTIF.
- HTTP 2xx/3xx with valid TLS and successful DNS/handshake checks are green. HTTP 4xx/5xx are warnings rather than an unconditional network-success result.
- Pending tests are amber. Failed tests/nonzero RCODE are red. Zero error counters are informational; nonzero historical fail/timeout/drop counters are warnings, not proof that the connection is currently down.
- Expected IPv6 rejection and offload OFF stay informational, not falsely marked as fatal errors.
- Active VPN/core probe alone is not colored as proof of whole-phone connectivity. A disconnected-session notice clarifies when retained diagnostic results belong to the previous session.
- Copy diagnostics still copies the full plain text. This update does not add permanent history or native error instrumentation.

## Compatibility and privacy
Install over 0.1.8 without uninstalling or clearing data. Same application id, signing certificate, encrypted profile format, screenshot allowance, and UDP connection behavior. All four native libraries and TunnelService.java are byte-identical to 0.1.8. No VPS changes.

## Checks performed
Release build passed. Lint: 0 errors, 3 localization warnings. New JVM severity/grouping tests passed, as did prior account fields, profile model, tunnel configuration, and diagnostic parser tests. Real Android Keystore and UI rendering were not device/emulator tested.

APK v2/v3 signatures and 16KiB zip alignment verified. No literal account UUIDs in production DEX. Severity colors against card background have calculated WCAG contrast ratios above 4.5:1 (green 11.82, amber 11.15, red 8.25, blue 9.29, muted gray 7.07). Actual device font, display, and accessibility behavior still require testing.
