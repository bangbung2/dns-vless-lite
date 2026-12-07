# DNS VLESS Lite — iOS

iOS port of the Android DNS VLESS Lite app: DNSTT/VLESS tunnel over UDP, encrypted
profile storage, operator DNS detection + pick, in-app update check, all in SwiftUI
+ NetworkExtension.

> **Status / how to build**: This project is **source-complete** but was authored on
> Linux and **cannot be compiled here**. iOS compilation requires **macOS + Xcode**.
> The cleanest path is **GitHub Actions** (see below) — it runs on a macOS runner with
> Xcode preinstalled, so you do **not** need a local Mac to build.

## What works / what needs on-device validation

| Feature | State |
|---|---|
| SwiftUI UI (Home / Profiles / Logs) | Complete source |
| Profile model + import/export | Complete source |
| Encrypted profile store (Keychain AES-GCM) | Complete source |
| DNS resolver check (TXT google.com, IPv4 + IPv6) | Complete source |
| Operator DNS detect + pick (highlight) | Complete source |
| In-app update check (GitHub API) | Complete source |
| Go core build (ios/arm64) | Script provided, runs on macOS/CI |
| NetworkExtension tunnel provider | **Source complete — packet relay path needs on-device validation** (see below) |

The **tunnel data path** (`TunnelProvider.swift` + `Relay.swift`) establishes the TUN
and spawns the Go core, but the exact packet-capture/relay wiring against
`NEPacketTunnelProvider` must be validated on a real device — NetworkExtension
packet flow is not unit-testable off-device. Everything above the tunnel (UI, storage,
DNS checks, update) is platform logic that is straightforward.

## Build on GitHub Actions (recommended)

The workflow `.github/workflows/ios-build.yml` runs on `macos-14`:

1. **Build only** (free, no Apple account): push to the `ios` branch, or run the
   workflow manually with `build_only = true`. It builds the Go core, generates the
   Xcode project via XcodeGen, and produces an **unsigned archive**.
2. **Build + sign + IPA**: add these **repository secrets** (base64-encoded):
   - `APPLE_CERT_BASE64` — your `.p12` developer certificate
   - `APPLE_PROVISION_BASE64` — your `.mobileprovision` profile
   - `APPLE_CERT_PASSWORD` — the `.p12` password
   Then run the workflow with `build_only = false`. It archives, re-signs, and uploads
   the IPA as an artifact.

> Signing + installing on a device **requires an Apple Developer account ($99/year)**.
> This is Apple's rule — no toolchain can bypass it. Build-only needs no account.

## Build locally on a Mac

The iOS project lives in `ios/` inside this repo; the Go core is at `core/`.

```bash
# 1. Install Go for macOS and XcodeGen
brew install go xcodegen

# 2. Build the iOS Go core (core/ is a sibling of ios/)
cd ios
chmod +x scripts/build-go-core-ios.sh
./scripts/build-go-core-ios.sh ../core DNSVLESSLite/dnsvless.arm64

# 3. Generate the Xcode project
xcodegen generate

# 4. Open and build in Xcode
open DNSVLESSLite.xcodeproj
```

In Xcode: set your development team, add the NetworkExtension capability, and build
to a device or simulator. For on-device VPN, add the
`com.apple.developer.networking.networkextension` entitlement (already in
`DNSVLESSLite.entitlements` / `TunnelExtension.entitlements`).

## Project layout

```
DNSVLESSLite/
  DNSVLESSLiteApp.swift      App entry + ContentView (tabs)
  AppViewModel.swift         State, connection, DNS fields, update check
  Theme.swift                Colors + reusable Card/Button/Header
  HomeView.swift             Koneksi, DNS checks, operator DNS dialog
  ProfilesView.swift         List + add/edit + import
  LogsView.swift             Diagnostics + copy + cek update
  ProfileStore.swift         Keychain-backed encrypted storage
  DnsProfile.swift           Profile parsing (incl. IPv6)
  DnsCheck.swift             TXT probe (IPv4 + IPv6)
  OperatorDns.swift          Operator DNS detection
  AppUpdater.swift           GitHub release check
  AccountFields.swift        Field validation + resolver formatting
  TunnelProvider.swift       NetworkExtension provider + Go core bridge
  Info.plist / *.entitlements
scripts/
  build-go-core-ios.sh       Build dnsvless for ios/arm64
project.yml                  XcodeGen spec (app + tunnel extension)
.github/workflows/ios-build.yml   macOS CI build
```
