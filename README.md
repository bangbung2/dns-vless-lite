# DNS VLESS Lite

Aplikasi VPN Android native Java ringan untuk akun DNSTT/VLESS. Tanpa WebView, iklan, analitik, atau akun bawaan.

**Versi terbaru: 0.1.3-test — UDP IPv4 eksperimental.**

- [Unduh APK dari Releases](https://github.com/bangbung2/dns-vless-lite/releases)
- Android 8.0+; satu APK untuk ARM64 + ARM32.
- Pengguna melaporkan situs web sudah terbuka pada v0.1.2. Dukungan UDP v0.1.3 sudah diuji dari lingkungan pengembangan; masih perlu diuji pada HP.

## Cara pakai

1. Instal APK. Untuk update, instal menimpa versi lama; package dan signer sama.
2. Tempel akun `dnstt://`, tekan **Baca profil**.
3. Pilih QTYPE **SPF**, resolver sesuai akun (misalnya `1.1.1.1:53`), **Mode 2**.
4. Tekan **Sambungkan VPN Uji** dan izinkan VPN Android.
5. Bila bermasalah, tekan **Salin diagnostik aman**; hasilnya tidak menyertakan UUID/domain akun.
6. **Putuskan** menutup TUN, relay dan proses inti; tersedia juga di notifikasi.

Profil disimpan persisten dengan Android Keystore AES-GCM, dilengkapi Lihat/Sembunyikan/Hapus. Cadangan dan screenshot dinonaktifkan. Profil dan kunci penandatanganan privat tidak disertakan di repo atau APK.

## Fitur dan batas

- Transport tunnel ke resolver: **UDP DNS**, QTYPE SPF/NULL/TXT, resolver dapat diubah.
- Trafik aplikasi TCP serta **UDP IPv4 melalui VLESS command 2**. Satu stream per tujuan UDP mempertahankan batas datagram dan mendukung banyak balasan.
- DNS HP melewati kebijakan kompatibilitas IPv4 yang sama untuk UDP maupun TCP. Resolver virtual Android `198.18.0.2` diteruskan melalui VLESS ke `1.1.1.1:53`; bukan DNS langsung/bypass.
- AAAA/SVCB/HTTPS di DNS HP diberi NOERROR/NODATA untuk menghindari IPv6 yang gagal pada jalur akun yang diuji. QTYPE tunnel luar tidak terpengaruh. Ini bukan DNSSEC validator.
- Rute IPv6 ditangkap tetapi koneksi IPv6 ditolak cepat agar tidak bocor keluar VPN; situs IPv6-only belum didukung. ICMP dan fragmen SOCKS UDP belum didukung.
- Batas UDP: 60.000 byte/datagram, 32 tujuan/association, 64 stream UDP total, timeout idle 60 detik. Fragmentasi IP ditangani adapter sesuai kemampuannya; tidak ada klaim dukungan semua bentuk fragmentasi.
- Karena UDP dibawa lewat tunnel andal KCP/smux, latensi/performa tidak setara UDP langsung. **Keberhasilan STUN bukan bukti game, video call, QUIC, atau semua aplikasi sudah bekerja.**
- Tidak ada fallback jaringan langsung untuk trafik aplikasi, maupun bypass verifikasi sertifikat pada probe HTTPS.
- Transport DNS kandidat ini tidak memakai lapisan Noise/TLS tambahan. VLESS encryption=none dan base32 bukan enkripsi. HTTPS tujuan tetap diverifikasi. Jangan gunakan build uji ini untuk data sensitif.

## Validasi

| Pemeriksaan | Hasil |
|---|---|
| Go vet + tes race berulang | PASS |
| Fixture NULL/TXT/SPF × smux1/2 → VLESS → TLS terverifikasi | PASS |
| SOCKS autentikasi, password salah, shutdown, IPv6 rejection | PASS |
| Kebijakan DNS TCP/UDP dan batas datagram UDP | PASS |
| UDP fixture: 0/1/31/1200/4096 byte, dua tujuan, stream persisten | PASS |
| Live SPF/NULL → HTTPS Google204 | PASS |
| Live DNS virtual → A → IPv4 hasil DNS → Google204/YouTube200/example.com200 | PASS |
| Live UDP VLESS → STUN Google19302/Cloudflare3478 | PASS, transaction ID dan magic cookie diperiksa |
| Android assembleRelease + lintRelease | PASS, 0 error |
| Signer v2/v3, APK alignment 16KB, dual ARM | Diperiksa sebelum rilis |
| APK v0.1.3 pada HP, game/QUIC/video call | Belum dikonfirmasi |

Hasil live tersanitasi ada di `LIVE-VALIDATION-*.json`. Tidak berisi profil akun, alamat NAT hasil STUN, atau kunci privat. HTTP200 YouTube hanya membuktikan respons halaman, bukan pemutaran video. Respons situs403 adalah kebijakan situs, bukan keberhasilan membuka kontennya.

## Build

Toolchain: JDK17, Android SDK35, Gradle8.9/AGP8.7.3, Go1.27.4, Android NDK27.2.12479018 pada Linux x86_64.

```
export JAVA_HOME=/path/to/jdk17
export ANDROID_HOME=/path/to/android-sdk
export ANDROID_NDK_HOME="$ANDROID_HOME/ndk/27.2.12479018"
sh scripts/build-core.sh
cd android
./gradlew assembleRelease lintRelease
```

Go harus tersedia di PATH. Set `android/local.properties` jika SDK tidak terdeteksi. APK hasil build lokal belum ditandatangani. Kunci rilis tidak dipublikasikan.

`android/` berisi UI/VpnService, relay resolver terlindungi, serta adapter HEV berlisensi terbuka. `core/` berisi protokol dan tes Go. `protocol/` berisi parser dan tes Java. Lisensi dependensi dan revisi adapter dibundel dalam `android/app/src/main/assets/licenses/`. Inti menggunakan bagian DNSTT CC0 dan implementasi VLESS/control exchange independen; **tidak menyertakan binary aplikasi referensi DeemXray**.

## Riwayat singkat

- **0.1.3:** UDP IPv4 melalui VLESS, lifecycle/limit per-flow, penghitung UDP.
- **0.1.2:** mode kompatibilitas IPv4, DNS virtual/filter, penghitung trafik langsung. Pengguna mengonfirmasi web terbuka.
- **0.1.1:** perbaikan handshake awal DNSTT; HTTPS langsung berhasil.
- **0.1.0:** build uji pertama, belum berhasil interoperabilitas.
