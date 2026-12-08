# DNS VLESS Lite v0.1.25

## Perbaikan izin install update

**Flow izin install diperbaiki** — masalah update tidak sampai ke izin install diperbaiki:
- `REQUEST_INSTALL_PACKAGES` sekarang **diminta via `requestPermissions()` terlebih dahulu**.
  Pada banyak HP (MIUI, berbagai OEM), dialog izin ini **sebenarnya muncul** — sebelumnya
  tidak dipanggil, sehingga flow izin tidak pernah trigger.
- Jika dialog izin **ditolak** atau tidak muncul, app **otomatis buka pengaturan app**
  (`Setelan → Aplikasi → DNS VLESS Lite`) untuk mengaktifkan "Izin instal".
- Setelah mengaktifkan dan kembali ke app, install **dijalankan otomatis** (auto-retry di `onResume`).

## Alur install update:

1. Tekan **Cek update apk** → **Unduh & pasang**
2. App minta izin install via dialog sistem
3. Jika granted → instal langsung
4. Jika denied → app buka pengaturan → aktifkan "Izin instal" → kembali ke app → instal otomatis

## Catatan

- Signature: v2 + v3 (cert sama `daed2fe2...`) → **update langsung dari v0.1.24**.

## Unduh

- `app-universal.apk` — satu APK untuk semua perangkat
- `app-arm64-v8a.apk` — Android 64-bit ARM
- `app-armeabi-v7a.apk` — Android 32-bit ARM
