# DNS VLESS Lite v0.1.22

## Yang baru

**Import konfigurasi JSON Xray** — Impor profil sekarang menerima **konfigurasi JSON Xray**
langsung. Tempel seluruh blok JSON yang berisi outbound `vless` + transport `dnstt`, app
otomatis mengekstrak `vnext` (UUID, address, port), `dnsttSettings` (domain, server,
qtype, transport, utls) dan `tag`, lalu membangun tautan `dnstt://` internal. Markdown link
sintaksis seperti `[addr](http://addr)` di field address/domain juga ditangani otomatis.

Format JSON yang didukung:
```json
{
  "outbounds": [{
    "protocol": "vless",
    "settings": { "vnext": [{ "address": "...", "port": 53, "users": [{ "id": "UUID", "encryption": "none" }] }] },
    "streamSettings": { "network": "dnstt", "dnsttSettings": { "domain": "...", "server": "1.1.1.1:53", "qtype": "SPF", "transport": "udp", "utls": "none" } },
    "tag": "proxy"
  }]
}
```

**Stats diperbaiki** — tampilan diagnostik di Log sekarang diurut ulang:
- **TX/RX** dan **UDP TX/RX** ditempatkan **di depan** agar traffic terlihat dulu
- Tambah **Waktu koneksi** di baris paling atas (format: `Xm Yd` atau `Yd`)

## Impor tetap kompatibel

- Tautan `dnstt://` tunggal
- Konfigurasi JSON Xray (baru)
- Blok backup lama (label `Tautan:`, `QTYPE:`, dll)

## Catatan

- Signature: v2 + v3 (cert sama `daed2fe2...`) → **update langsung dari v0.1.21**.

## Unduh

- `app-universal.apk` — satu APK untuk semua perangkat
- `app-arm64-v8a.apk` — Android 64-bit ARM
- `app-armeabi-v7a.apk` — Android 32-bit ARM
