# Android 0.1.10 — automatic data size units

- UI transfer counters automatically scale B -> KB -> MB -> GB -> TB -> PB -> EB using 1024 per step (KB/MB labels are conventional binary-scaled labels, not decimal SI).
- Each TX/RX direction scales independently, with up to two decimals and trailing zeroes removed. Rounding carries to the next unit when needed (avoids `1024 KB`).
- Applies to tunnel TX/RX, UDP TX/RX, and TUN byte totals. Packet, flow, DNS, error, and KCP counters are not converted. TUN `byte:` label becomes `data:` in the UI.
- Full diagnostic copy uses readable sizes, with original raw-byte lines appended for troubleshooting. Internal counters and native diagnostic output are unchanged.
- Same colored status labels and encrypted profile storage as 0.1.9. No VPS or connection-engine changes. Install over the existing app without uninstalling.

## Validation
Release build passed; lint 0 errors, 3 localization warnings. Unit formatter tests passed for zero, all units, boundary promotion, rounding, Long.MAX_VALUE, independent direction sizes, TUN mapping, packet-counter preservation, repeated formatting, oversized text numbers, and raw-copy appendix. Prior diagnostic/account/profile/config/parser tests passed.

APK v2/v3 signature and 16KiB zip alignment verified; signing certificate unchanged. All four native libraries and TunnelService.java are byte-identical to 0.1.9. Production DEX has no literal account UUID. Physical-device rendering and real Keystore migration were not tested in this environment.
