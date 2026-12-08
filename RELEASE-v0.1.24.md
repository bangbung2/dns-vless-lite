# DNS VLESS Lite v0.1.24

## Perbaikan tampilan stats di halaman utama

**Hanya info yang penting di awal** — card "TRAFIK & KONFIGURASI" di halaman Beranda sekarang
menampilkan **hanya**:
- **Waktu koneksi** (durasi)
- **TX/RX**
- **UDP TX/RX**

Tanpa detail teknis lain. Detail lengkap tetap ada di tab Log.

**Ukuran auto-format** — nilai byte sekarang otomatis diubah ke **KB / MB / GB** sesuai
ukurannya (bukan menampilkan angka byte mentah). Contoh: `187 / 212 B` → `187.39 KB / 212.98 KB`.

## Catatan

- Signature: v2 + v3 (cert sama `daed2fe2...`) → **update langsung dari v0.1.23**.

## Unduh

- `app-universal.apk` — satu APK untuk semua perangkat
- `app-arm64-v8a.apk` — Android 64-bit ARM
- `app-armeabi-v7a.apk` — Android 32-bit ARM
