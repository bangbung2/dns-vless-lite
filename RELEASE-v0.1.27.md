# DNS VLESS Lite v0.1.27

## Perbaikan kecepatan tidak stabil (tersendat)

**Keepalive HTTPS probe tidak mengganggu trafik aktif** — probe sebelumnya bisa fire saat ada
jeda kecil (10 detik) dalam RX, menyebabkan kecepatan turun tiba-tiba (tersendat). Stall window
diperbesar secara signifikan:

| Parameter | Sebelum | Sesudah |
|---|---|---|
| Stall window (jeda RX) | 10 detik | **120 detik (2 menit)** |
| Probe delay | 30 detik | **60 detik** |
| Probe awal | 5 detik | **10 detik** |

Probe HTTPS sekarang benar-benar hanya berjalan saat trafik **idle 2 menit** — selama
unduhan/video/aktivitas trafik, probe dilewati sepenuhnya tanpa gangguan.

## Perbaikan install permission

**Migrasi ke AndroidX FileProvider** — provider install sebelumnya (`UpdateProvider` custom
ContentProvider) diganti dengan **AndroidX `FileProvider`** standar yang kompatibel dengan
system package installer di semua versi Android. Ini memperbaiki masalah install permission
yang tidak bekerja:
- Tambah dependency `androidx.core:core:1.13.1`
- Buat `res/xml/file_paths.xml`
- Provider di manifest diperbarui
- `install()` menggunakan `FileProvider.getUriForFile()`

## Catatan

- Signature: v2 + v3 (cert sama `daed2fe2...`) → **update langsung dari v0.1.26**.
- Setelah update, **putuskan dan sambungkan ulang VPN** agar perubahan kecepatan aktif.

## Unduh

- `app-universal.apk` — satu APK untuk semua perangkat
- `app-arm64-v8a.apk` — Android 64-bit ARM
- `app-armeabi-v7a.apk` — Android 32-bit ARM
