# Android 0.1.13 — on-demand ping, resolver TXT check, and bundled Slow DNS Checker v3

## Behavior
- HTTPS keepalive/ping now runs **only when there is no traffic**. TUN receive (RX) byte counts are sampled every 2 seconds; while RX is still changing, the probe is skipped and the status shows it was skipped. This removes the observed 1–3 Mbps throughput cost of the periodic probe during active downloads/streaming.
- When RX has been quiet for about 10 seconds (idle or dead connection), probes resume on the same cadence as before: first check shortly after quiet begins, then about every 30 seconds while still quiet. Latency still covers DNS+TLS+HTTP through the tunnel, not ICMP. One failure never disconnects the VPN.
- New **Cek DNS resolver (TXT google.com)** button on the home connection settings, directly under the resolver/port fields. It sends one TXT query for google.com to the chosen resolver and port (3-second timeout, single attempt, equivalent to `dig @resolver google.com TXT +time=3 +tries=1`) and shows: latency plus TXT payload when present, `AKTIF · … resolver merespons (NODATA)` when the resolver answers with no TXT records, or the failure reason with likely causes (resolver down, port 53 blocked, slow network).
- The DNS check leaves the device directly toward the resolver even while the VPN is active (socket is protected), so the result reflects the real network path rather than the tunnel. The check never changes settings and never disconnects the VPN.
- Notification text no longer claims a fixed ~30-second keepalive.
- Bundles `assets/scripts/slowdns-checker-v3.sh` inside the APK: an upgraded Slow DNS tunnel checker with two new features.
- PINGBINTAR (smart ping keepalive): background monitor that pings continuously; when the network drops it sends fresh ping bursts to keep the connection alive and stabilize the network, with backoff and automatic recovery reporting.
- DNS PUSH menu: pick a resolver with a number key, push it to the chosen resolver location, optionally apply it to local DNS (`/etc/resolv.conf`, with backup), and check DNSTT support with latency right away.
- Auto mode: keepalive plus periodic DNS checks, run only while the network is UP.
- Script is extracted from assets and run with `sh`; it requires `dnsutils` (dig) and `iputils-ping` on the device.
- Native `libdnsvless.so` rebuilt for arm64-v8a and armeabi-v7a from unchanged core source.

## Important limits
- Traffic gating is based on TUN RX byte changes only. A stalled download that produces no RX for 10 seconds will be treated as quiet and a probe may run; conversely, background RX traffic can delay probes indefinitely. This is a throughput optimization, not a connectivity oracle.
- The DNS check uses UDP port 53 only (no TCP fallback, no DNS-over-TLS), one attempt, 3 seconds. NODATA counts as reachable. It tests the resolver as entered, not the tunnel path; use the Log's path checks for tunnel diagnostics.
- Wake lock, foreground service, keepalive labels, and failure counters behave as in 0.1.12 otherwise. No auto-reconnect or boot start was added.

## Packages
Three independently installable APKs: ARMv7a, ARM64-v8a, Universal. Package `id.dns.vlesslite`, versionCode 14/versionName 0.1.13, Android 8+ (target SDK 35), same signing certificate. Choose one APK matching the OS ABI.

## Validation performed
Full JVM suite passed: prior keepalive tests (recurring execution, duplicate-start prevention, timeout continuation, HTTP status/latency labels, safe error text, close idempotence, no callbacks after close, close-before-start), diagnostic tone/grouping, byte units, account fields, profile store, plus new traffic-gate tests (probes skipped while RX changes, probes resume after stall, free-run with no traffic ever seen, close idempotence) and DnsCheck tests (query wire layout, TXT response parsing, ID/QR/RCODE rejection, tone mapping). Live checks from the build environment against 1.1.1.1, 8.8.8.8 and 9.9.9.9:53 returned `AKTIF` (NODATA on this path for google.com TXT), and a real TXT response parsed correctly. Full `javac` against Android API 35 stubs compiled cleanly. Not device-tested: Android VPN routing of the protected DNS-check socket, wake lock behavior, and screen-off probing.
