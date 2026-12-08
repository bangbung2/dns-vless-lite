# DNS VLESS Lite v0.1.30

## Perbaikan: jaringan jadi lambat/madet setelah v0.1.29 (regression)

### Masalah
Setelah v0.1.29, jaringan jadi lambat/madet dan sebagian web tidak bisa dibuka.
Restart otomatis yang ditambahkan v0.1.29 terlalu agresif: probe **TCP ke
example.com:443** bisa gagal sementara padahal tunnel DNS masih sehat, lalu
restart otomatis memotong koneksi yang sebenarnya lancar → jaringan jadi madet.

### Perbaikan

**1. Probe diganti ke DNS query (lebih akurat)**
Keepalive probe diubah dari TCP connect ke example.com:443 menjadi **DNS query
via 198.18.0.2:53**. DNS relay hanya bisa forward ke upstream bila tunnel VLESS
aktif — jadi jawaban DNS yang valid adalah bukti tunnel sehat yang paling akurat.
Probe ini jauh lebih ringan dan **tidak memotong koneksi aplikasi** yang sedang
berjalan.

| Parameter | Sebelum (v0.1.29) | Sesudah (v0.1.30) |
|---|---|---|
| Probe | TCP connect ke example.com:443 | **DNS query via 198.18.0.2:53** |
| Akurasi | Rendah (bisa gagal sementara) | **Tinggi (selalu sesuai kesehatan tunnel)** |
| Dampak ke koneksi | Bisa potong koneksi sehat | **Tidak memotong koneksi** |

**2. Restart lebih konservatif**
Restart otomatis tidak lagi di trigger setelah 2 kegagalan. Sekarang lebih
hati-hati agar tidak restart saat tunnel sebenarnya lancar:

| Parameter | Sebelum (v0.1.29) | Sesudah (v0.1.30) |
|---|---|---|
| Trigger restart | 2 kegagalan berturut-turut | **3 kegagalan berturut-turut** |
| Cooldown restart | — | **Minimal 60 detik antar restart** |

**3. Teks keepalive diupdate** menjadi "Keepalive DNS" agar sesuai probe.

### Catatan
- Signature: v2 + v3 (cert sama `daed2fe2...`) → **update langsung dari v0.1.29**
- Setelah update, putuskan & sambungkan ulang VPN. Restart otomatis sekarang
  hanya terjadi bila DNS query benar-benar gagal berturut-turut (tunnel mati).

## Unduh

- `app-universal.apk` — satu APK untuk semua perangkat
- `app-arm64-v8a.apk` — Android 64-bit ARM
- `app-armeabi-v7a.apk` — Android 32-bit ARM
