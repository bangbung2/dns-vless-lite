# DNS VLESS Lite v0.1.29

## Perbaikan: VPN tetap "tersambung" tapi tidak ada jaringan setelah beberapa menit

### Masalah
Setelah beberapa menit VPN masih menunjukkan tersambung, tapi **tidak ada jaringan**.
Tunnel macet (proses inti Go masih hidup, koneksi VLESS ke server putus) tapi
**tidak ada yang restart** — keepalive sebelumnya hanya memantau & menampilkan teks,
tidak bertindak saat probe gagal.

### Perbaikan

**1. Keepalive otomatis restart tunnel**
KeepaliveWorker sekarang memiliki callback `restart()`. Ketika probe TCP gagal
**2 kali berturut-turut**, tunnel di-restart otomatis:

| Parameter | Sebelum | Sesudah |
|---|---|---|
| Reaksi probe gagal | Hanya tampil teks | **Restart tunnel otomatis** |
| Trigger restart | — | **2 kegagalan berturut-turut** |

**2. Logika restart di TunnelService**
- Logika start diekstrak ke `startTunnel()` agar bisa dipanggil ulang
- `restartTunnel()`: cleanup (tutup TUN, relay, proses, adaptor) lalu mulai ulang
- Flag `restarting` mencegah `monitor()` bentrok selama restart berlangsung

**3. Probe tetap TCP ringan** (dari v0.1.28)

### Catatan
- Signature: v2 + v3 (cert sama `daed2fe2...`) → **update langsung dari v0.1.28**
- Setelah update, putuskan & sambungkan ulang VPN. Jika jaringan mati saat VPN aktif,
  aplikasi akan restart tunnel sendiri dalam hitungan detik.

## Unduh

- `app-universal.apk` — satu APK untuk semua perangkat
- `app-arm64-v8a.apk` — Android 64-bit ARM
- `app-armeabi-v7a.apk` — Android 32-bit ARM
