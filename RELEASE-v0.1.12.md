# Android 0.1.12 — periodic HTTPS ping and active-session keepalive

## Behavior
- Automatic application-level HTTPS keepalive while VPN is active. First probe starts after about 5 seconds; subsequent probes are scheduled 30 seconds after the previous probe finishes. One worker, no overlapping probes.
- Probe resolves example.com over the normal VPN DNS route, chooses IPv4, performs a certificate-verified HTTPS request, and reads the HTTP response status. The displayed milliseconds include DNS, TCP, TLS and HTTP response latency; this is NOT ICMP ping or a pure network RTT.
- Ordinary application sockets stay inside the VPN. There is no socket protection, underlying-network binding, certificate bypass, or direct-network fallback for the keepalive probe. The outer tunnel remains DNS UDP; HTTPS is carried inside it like other app traffic.
- UI shows the latest ping latency/result and success/failure counts. Failures are reported safely and retried on the normal schedule, without disconnecting or repeatedly reconnecting the VPN. Endpoint success does not establish that every website works.
- Existing foreground VPN notification remains active and mentions keepalive.
- Adds normal Android WAKE_LOCK permission and a partial CPU wake lock only during an active VPN session. A 10-minute lease is refreshed after about 5 minutes by the existing service monitor; it is released on disconnect, cleanup, revoke, or service destruction. Does not keep the screen on.
- Stop closes the probe's underlying TCP socket without synchronously attempting a TLS close-notify on the UI thread. Worker and CPU lock are released; force stop is not bypassed.
- Home card links to this app's Android settings, with Xiaomi battery/autostart guidance. No automatic battery-optimization exemption, boot startup, forced restart, or hidden vendor API use.

## Important limits
This feature uses extra data and battery. Doze, battery restrictions, Xiaomi process management, loss of network, and user force stop can still pause or terminate the app/network. A wake lock is not a guarantee of permanent process survival. Select battery mode **Tanpa batasan** and allow autostart where appropriate, using device settings. A single failed endpoint test does not prove the VPN is unusable.

No native transport change, VPS change, permanent ping history, ICMP implementation, automatic reconnect, or boot-start feature is claimed. Existing accounts and screenshots remain supported. Install over the previous app without uninstalling.

## Packages
Three independently installable APKs: ARMv7a, ARM64-v8a, Universal. Package `id.dns.vlesslite`, versionCode 13/versionName 0.1.12, Android 8+ (target API35), same signing certificate. Choose one APK matching the OS ABI.

## Validation performed
Release build passed; lint 0 errors, 3 localization warnings. New JVM fake-probe tests passed for recurring execution, duplicate-start prevention, timeout continuation, status/latency reporting, safe error text, idempotent stop/close, no updates after close, close-before-start, and diagnostic grouping/severity. Prior model/parser/formatter tests also passed. Tests did NOT exercise a real Android VPN, Android Keystore, Android wake lock, device Doze, or screen-off operation.

All three APKs passed signature verification and 16KiB zip alignment. Native libraries remain byte-identical to 0.1.11. No physical-device/emulator or real-network keepalive validation was performed. Screen-off retention requires phone testing.
