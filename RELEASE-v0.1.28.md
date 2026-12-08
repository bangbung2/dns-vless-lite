# DNS VLESS Lite v0.1.28

## Perbaikan performa tidak stabil

**Kecepatan terasa turun meskipun jaringan lancar** — beberapa penyebab ditangani:

### 1. Keepalive probe lebih ringan
Keepalive probe sebelumnya melakukan **TLS handshake + HTTP GET penuh** ke example.com:443
(~1-3 Mbps overhead). Diubah menjadi **TCP connect ringan** — hanya cek keterhubungan tunnel
tanpa TLS/HTTP. Overhead probe turun drastis.

| Parameter | Sebelum | Sesudah |
|---|---|---|
| Probe | TLS handshake + HTTP GET | **TCP connect (ringan)** |
| Stall window | 120 detik | 120 detik |
| Probe delay | 60 detik | 60 detik |

### 2. Batas session Go core dinaikkan
Batas koneksi concurrent di Go core terlalu kecil untuk aplikasi seperti Speedtest yang buka
banyak koneksi sekaligus:

| Batas | Sebelum | Sesudah |
|---|---|---|
| TCP sessions | 48 | **256** |
| UDP sessions | 64 | **256** |
| DNS concurrent | 12 | **64** |

## Catatan tentang "Could not connect to the test server"

Pesan ini berasal dari **aplikasi Speedtest** (bukan DNS VLESS Lite). DNS tunnel (dnstt) tidak
mendukung semua protokol/koneksi yang Speedtest coba. Untuk test kecepatan, gunakan
**Speedtest yang mendukung HTTP/HTTPS** atau uji dengan download/streaming langsung.

## Catatan

- Signature: v2 + v3 (cert sama `daed2fe2...`) → **update langsung dari v0.1.27**.
- Setelah update, **putuskan dan sambungkan ulang VPN** agar semua perubahan aktif.

## Unduh

- `app-universal.apk` — satu APK untuk semua perangkat
- `app-arm64-v8a.apk` — Android 64-bit ARM
- `app-armeabi-v7a.apk` — Android 32-bit ARM
