# DNS VLESS Lite v0.1.31

## Pengurangan ukuran APK (lebih gacor)

APK diperkecil tanpa menghapus sistem/fitur yang sudah ada. Ukuran turun signifikan:

| Variant | Sebelum (v0.1.30) | Sesudah (v0.1.31) | Penurunan |
|---|---|---|---|
| arm64-v8a | 4.7 MB | **3.3 MB** | -30% |
| armeabi-v7a | 4.8 MB | **3.4 MB** | -29% |
| universal | 7.9 MB | **6.5 MB** | -18% |

### Cara pengurangan

**1. R8 code shrinker + resource shrinking (aktif)**
`minifyEnabled` dan `shrinkResources` diaktifkan. R8 menghapus kode Java
yang tidak terpakai dan resource yang tidak diakses. `proguard-rules.pro`
menjaga semua kelas model, VPN, dan native bridge tetap utuh.

**2. `--gc-sections` pada build Go core**
Linker diinstruksikan membuang section ELF yang tidak terpakai dari
`libdnsvless.so`, mengurangi ukuran native library.

**3. `keepDebugSymbols` dihapus**
Debug symbol tidak lagi disimpan di `.so` (sudah stripped), mengurangi
 ukuran binari native.

### Semua sistem dipertahankan
- DNS/VLESS tunnel, SOCKS, ResolverRelay — tetap
- Keepalive DNS + restart otomatis — tetap
- FileProvider update — tetap
- Stats (TX/RX, UDP, durasi) — tetap
- V3 script, semua ABI (arm64, armeabi, universal) — tetap

### Catatan
- Signature: v2 + v3 (cert sama `daed2fe2...`) → **update langsung dari v0.1.30**
- R8 hanya menghapus kode yang tidak bisa dicapai; semua fitur aktif tetap utuh.

## Unduh

- `app-universal.apk` — satu APK untuk semua perangkat
- `app-arm64-v8a.apk` — Android 64-bit ARM
- `app-armeabi-v7a.apk` — Android 32-bit ARM
