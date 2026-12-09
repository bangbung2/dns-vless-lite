# deemxray — Xray dnstt server (VPS-direct)

Server-side deployment of **Xray `vless-dnstt`** on a VPS, plus a **VPS-direct
DNS resolver** so the dnstt tunnel domain resolves straight to the VPS (NAT,
**no Cloudflare proxy**).

This is the server that matches the deemxray client profile (`DNS-VLESS-Own-Server`).

## What it installs

| Service | Port | Purpose |
|---|---|---|
| Xray `vless-dnstt` | UDP `53` | dnstt tunnel (KCP-over-DNS, qtype TXT) |
| VPS DNS resolver | UDP `5353` | resolves `ns-dop.cfvpn.net` → VPS IP; forwards other domains to 1.1.1.1 |

## Files
- `xray-linux-amd64` — bundled Xray binary (v25.10.15, linux/amd64, static).
- `xray-config.json` — Xray config (port 53, dnstt, domain, UUID, mtu).
- `vps-dns.py` — authoritative DNS for the cfvpn.net zone + upstream forward.
- `install.sh` — one-shot self-contained installer (uses the bundled binary).

## Install (on the VPS, as root)

**Self-contained** — the Xray binary is bundled in this package. No manual
binary copy needed.

1. Download/extract the release assets on the VPS.
2. Run:
   ```
   VPS_IP=85.209.231.166 \
   DOMAIN=ns-dop.cfvpn.net \
   UUID=4aec5f7d-a9d3-46ab-a01c-6dbdd8ec14db \
   ./install.sh
   ```
   The installer uses `xray-linux-amd64` from the package directory. If the
   binary is missing, it auto-downloads from the release URL.
3. Import the printed profile into the client.

## Client profile

```
dnstt://4aec5f7d-a9d3-46ab-a01c-6dbdd8ec14db@dop.cfvpn.net:53?dns=85.209.231.166%3A5353&domain=ns-dop.cfvpn.net&protocol=vless&qtype=TXT&transport=udp&utls=none#DNS-VLESS-Own-Server
```

The `dns=` resolver **must** point at the VPS resolver (`VPS_IP:5353`) so the
tunnel domain resolves directly. Do **not** use Cloudflare proxy (orange cloud)
on the DNS records — dnstt is UDP:53 and must reach the VPS directly.

## dnstt wire format (verified)

Standard bamsoftware dnstt:
- ClientID = 8 bytes (random; server does not validate against UUID)
- payload = `ClientID(8) || length(1) || data`, length < 0xE0 = data of L bytes, L ≥ 0xE0 = padding
- base32 **lowercase**, strip `=`, split into DNS labels ≤ 63 chars
- QNAME = base32 + `.` + domain, **QTYPE=TXT, QCLASS=IN, EDNS0 OPT required**

## Throughput note

dnstt throughput ≈ `sessions × MTU / RTT` (KCP MTU fixed at **932** in this Xray
build). The VPS location determines the ceiling:
- **Asia / low RTT (~28ms)** → ~17 Mbps at 64 sessions (what the deemxray server achieves).
- **EU / high RTT (~150ms)** → ~3 Mbps at 64 sessions; ~12–13 Mbps at 256 sessions.

If the VPS is far from the user, raise client concurrency (performance mode) to
approach the RTT ceiling, or pick a VPS closer to the client for the full 17 Mbps.
