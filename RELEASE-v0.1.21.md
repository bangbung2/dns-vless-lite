# DNS VLESS Lite v0.1.21

## Perbaikan

**Izin instalasi tidak ketahan** — saat ingin memasang update dari dalam apk, app sebelumnya
meminta izin `REQUEST_INSTALL_PACKAGES` via dialog sistem yang di sebagian HP tidak muncul,
maka tertahan di toast dan user tidak tahu di mana harus mengaktifkan.

Sekarang app **secara otomatis membuka halaman pengaturan app** (`Setelan → Aplikasi → DNS VLESS Lite`)
setelah unduhan selesai jika izin instal belum diberikan. Di halaman itu aktifkan **"Izin instal"**
(Install unknown apps), lalu tekan **Unduh & pasang** lagi. App juga memberi petunjuk singkat
saat izin ditolak.

## Catatan

- Signature: v2 + v3 (cert sama `daed2fe2...`) → **update langsung dari v0.1.19/v0.1.20**.
- Bug: izin instalasi instal-update sekarang tidak ketahan dan langsung mengarahkan ke pengaturan.

## Unduh

- `app-universal.apk` — satu APK untuk semua perangkat
- `app-arm64-v8a.apk` — Android 64-bit ARM
- `app-armeabi-v7a.apk` — Android 32-bit ARM
