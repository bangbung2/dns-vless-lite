# DNS VLESS Lite v0.1.26

## Perbaikan kecepatan

**Kecepatan turun ke ~5 Mbps diperbaiki** — dua penyebab utama ditangani:

### 1. TCP buffer diperbesar (TunnelConfig)
TCP buffer sebelumnya sangat kecil (16 KB / 64 KB) — ini batas utama throughput tunnel.
Ditingkatkan secara signifikan:
- **Non-fast**: 16 KB → **256 KB**
- **Fast/throughput besar**: 64 KB → **1 MB**

### 2. KCP window diperbesar (Go core)
KCP window sebelumnya terlalu kecil (64 / 512), membatasi aliran data. Ditingkatkan:
- **Non-performance**: 64 → **256**
- **Performance**: 512 → **2048**

### 3. Timeout diperpanjang
- `tcp-read-write-timeout`: 300s → **600s** (10 menit)
- `udp-read-write-timeout`: 60s → **120s** (2 menit)
- `max-session-count`: 32 → **64**

## Catatan

- Signature: v2 + v3 (cert sama `daed2fe2...`) → **update langsung dari v0.1.25**.
- Setelah update, **putuskan dan sambungkan ulang VPN** agar buffer dan window baru diterapkan.
- Pastikan opsi **"Buffer throughput besar"** diaktifkan untuk throughput maksimum (1 MB buffer + KCP window 2048).

## Unduh

- `app-universal.apk` — satu APK untuk semua perangkat
- `app-arm64-v8a.apk` — Android 64-bit ARM
- `app-armeabi-v7a.apk` — Android 32-bit ARM
