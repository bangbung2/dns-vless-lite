# DNS VLESS Lite v0.1.23

## Perbaikan

**Stats di halaman utama VPN** — tampilan trafik sekarang muncul **langsung di halaman Beranda**
(card "TRAFIK & KONFIGURASI"), bukan hanya di tab Log. Saat VPN aktif, card ini menampilkan
secara otomatis:
- Waktu koneksi
- TX/RX
- UDP TX/RX
- QTYPE, mode, handshake, DNS, packet, dan detail lainnya

**Install update diperbaiki** — masalah install dari dalam APK diperbaiki:
- `REQUEST_INSTALL_PACKAGES` adalah izin khusus yang **tidak bisa di-grant via dialog**
  `requestPermissions()`. App sekarang langsung membuka halaman pengaturan app.
- Setelah mengaktifkan "Izin instal" di pengaturan dan kembali ke app, install **dijalankan
  otomatis** (auto-retry) tanpa perlu tekan "Unduh & pasang" lagi.

## Catatan

- Signature: v2 + v3 (cert sama `daed2fe2...`) → **update langsung dari v0.1.22**.

## Unduh

- `app-universal.apk` — satu APK untuk semua perangkat
- `app-arm64-v8a.apk` — Android 64-bit ARM
- `app-armeabi-v7a.apk` — Android 32-bit ARM
