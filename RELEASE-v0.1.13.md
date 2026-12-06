# Android 0.1.13 — bundled Slow DNS Checker v3

## Behavior
- Bundles `assets/scripts/slowdns-checker-v3.sh` inside the APK: an upgraded Slow DNS tunnel checker with two new features.
- PINGBINTAR (smart ping keepalive): background monitor that pings continuously; when the network drops it sends fresh ping bursts to keep the connection alive and stabilize the network, with backoff and automatic recovery reporting.
- DNS PUSH menu: pick a resolver with a number key, push it to the chosen resolver location, optionally apply it to local DNS (`/etc/resolv.conf`, with backup), and check DNSTT support with latency right away.
- Auto mode: keepalive plus periodic DNS checks, run only while the network is UP.
- Script is extracted from assets and run with `sh`; it requires `dnsutils` (dig) and `iputils-ping` on the device.
- Native `libdnsvless.so` rebuilt for arm64-v8a and armeabi-v7a from unchanged core source.

## Packages
Three independently installable APKs: ARMv7a, ARM64-v8a, Universal. Package `id.dns.vlesslite`, versionCode 14/versionName 0.1.13, Android 8+ (target API35), same signing certificate. Choose one APK matching the OS ABI.
