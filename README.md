# DNS VLESS Lite

Aplikasi VPN Android native Java ringan untuk akun DNSTT/VLESS. Tanpa WebView, iklan, analitik, atau akun bawaan.

**Versi kode Android: 0.1.43 — semua tipe record (QTYPE) dan cek DNS satu baris.**

APK tersedia di halaman Releases:
- [v0.1.43 — semua QTYPE + cek DNS satu baris](https://github.com/bangbung2/dns-vless-lite/releases/tag/v0.1.43)
- [v0.1.13 — ping seperlunya & cek DNS](https://github.com/bangbung2/dns-vless-lite/releases/tag/v0.1.13)
- [v0.1.12 — keepalive & ping HTTPS](https://github.com/bangbung2/dns-vless-lite/releases/tag/v0.1.12)
- [v0.1.11 — pilih APK v7a / v8a / Universal](https://github.com/bangbung2/dns-vless-lite/releases/tag/v0.1.11)
- [v0.1.10 — ukuran data otomatis](https://github.com/bangbung2/dns-vless-lite/releases/tag/v0.1.10)
- [v0.1.9 — log dan diagnostik berwarna](https://github.com/bangbung2/dns-vless-lite/releases/tag/v0.1.9)
- [v0.1.8 — editor akun per kolom](https://github.com/bangbung2/dns-vless-lite/releases/tag/v0.1.8)
- [v0.1.7 — UI dan multi-profil](https://github.com/bangbung2/dns-vless-lite/releases/tag/v0.1.7)

- [Unduh APK dari Releases](https://github.com/bangbung2/dns-vless-lite/releases)
- Android 8.0+; tersedia APK ARMv7a (32-bit), ARM64-v8a (64-bit), atau Universal (keduanya). Cukup instal satu varian. Tidak mendukung x86.
- Pengguna melaporkan situs web sudah terbuka pada v0.1.2. Dukungan UDP sudah diuji dari lingkungan pengembangan; masih perlu diuji pada HP.

## Server sendiri (baru)

Server Linux siap pakai tersedia di [panduan server](server/README.md). Cocok dengan APK ini, Mode2, seluruh tipe record yang bisa membawa data, TCP+UDP. Installer Ubuntu/Debian menghasilkan akun baru di VPS; tidak memakai akun pihak lain. Rilis server terpisah: [server-v0.1.0](https://github.com/bangbung2/dns-vless-lite/releases/tag/server-v0.1.0). Public UDP53/TCP53 dan delegasi DNS A+NS wajib. Bukan Cloudflare Worker/Railway TCP-only ingress, dan bukan jaminan 30Mbps.

## Cara pakai

1. Instal APK. Untuk update, instal menimpa versi lama; package dan signer sama.
2. Buka **Profil → Tambah akun**. Isi nama, UUID, alamat server, port, domain tunnel, resolver, dan QTYPE di kolom terpisah.
3. Alternatif: pilih **Punya tautan? Impor otomatis**, tempel tautan `dnstt://`, lalu **Isi kolom dari tautan**. Nama profil dapat dibaca dari bagian `#` tautan. Format tautan Markdown juga dinormalisasi.
4. Simpan lalu pilih profil. Beranda menyediakan resolver dan port terpisah, QTYPE, serta opsi lanjutan Mode 2/1 dan buffer.
5. Tekan **Sambung** dan izinkan VPN Android. Status VPN aktif belum menjamin internet tersedia.
6. Buka **Log → Salin diagnostik** bila perlu. Log ini adalah diagnostik sesi terakhir, bukan riwayat permanen atau perbaikan logging native startup.
7. **Putuskan** menutup TUN, relay, dan proses inti; tersedia juga di notifikasi.

Profil disimpan persisten dengan Android Keystore AES-GCM. Hingga 30 profil dapat ditambah, dipilih, diedit, atau dihapus. Profil tunggal lama dimigrasikan menjadi **Profil saya**. Jangan uninstall/hapus data sebelum update bila ingin mempertahankan akun.

Screenshot biasa **diizinkan**. UUID disamarkan di editor secara bawaan; hindari membagikan screenshot setelah menekan Tampilkan UUID. Nama/domain/resolver masih dapat terlihat. Cadangan Android dinonaktifkan. Akun pengguna dan kunci penandatanganan privat tidak disertakan di repo atau APK.

Update ini mempertahankan UDP dan mesin koneksi sebelumnya; tidak menjanjikan perbaikan resolver operator atau peningkatan throughput.

## Keepalive & ping HTTPS (seperlunya)

Ping HTTPS **hanya berjalan saat tidak ada lalu lintas data**. Jika byte masuk (RX) masih berubah — unduhan, streaming, browsing — tes dilewati agar kecepatan tidak turun sekitar 1–3 Mbps. Setelah trafik berhenti sekitar 10 detik (idle atau koneksi putus), cek dijalankan kembali, lalu mengulang sekitar 30 detik selama tetap tanpa trafik. Latensi mencakup DNS/TLS/HTTP, bukan ping ICMP. HTTPS dibawa di dalam tunnel; transport luar tetap DNS UDP. Hasil dan jumlah gagal tampil di Beranda/Log. Satu kegagalan tidak memutus VPN otomatis.

Layanan foreground dan partial CPU wake lock membantu sesi aktif saat layar mati. Keduanya bukan jaminan aplikasi tidak bisa dihentikan Android/Xiaomi. Buka **Atur baterai → Tanpa batasan** dan izinkan autostart bila tersedia. Putuskan/force stop tetap dihormati. Tidak ada auto-reconnect atau auto-start saat boot. Lihat [catatan rilis](RELEASE-v0.1.13.md) untuk detail dan batas pengujian.

## Cek DNS resolver

Tombol **Cek DNS resolver (QTYPE terpilih)** di Beranda mengirim satu query dengan QTYPE yang sedang dipilih ke resolver dan port yang sedang dipilih (timeout 3 detik, satu kali coba — sama dengan `dig @resolver google.com <QTYPE> +time=3 +tries=1`). Hasilnya **satu baris**: `8.8.4.4:53  AKTIF · 87 ms · TXT: "…"`, `NODATA` bila resolver menjawab tanpa data, atau `GAGAL · 87 ms · timeout 3 dtk`. Saat VPN aktif, cek keluar langsung ke resolver (di luar tunnel) agar hasilnya mencerminkan jalur jaringan asli. Cek ini tidak mengubah pengaturan dan tidak memutus VPN.

Untuk memeriksa semua tipe record sekaligus (UDP dan TCP), pakai skrip di `android/app/src/main/assets/scripts/slowdns-qtype-check.sh` — satu baris per tipe, jadi tidak melebar di layar HP:

```
./slowdns-qtype-check.sh 8.8.4.4              # resolver publik
./slowdns-qtype-check.sh 8.8.4.4 zone.tunnel.anda   # zone tunnel sendiri
```

## Fitur dan batas

- Transport tunnel ke resolver: **UDP DNS**, 72 tipe record yang bisa membawa data (TXT/SPF/NULL/DNSKEY/URI/CAA/NS/CNAME/MX/SRV/DNAME/SVCB/HTTPS/DS/TLSA/OPENPGPKEY/…), resolver dapat diubah. Daftar lengkap 98 tipe ada di `core/dns/qtype.go`; tipe yang tidak bisa membawa data (A, AAAA, SOA, AXFR, IXFR, ANY, meta) tetap bisa di-query dan dijawab TXT.
- Trafik aplikasi TCP serta **UDP IPv4 melalui VLESS command 2**. Satu stream per tujuan UDP mempertahankan batas datagram dan mendukung banyak balasan.
- DNS HP melewati kebijakan kompatibilitas IPv4 yang sama untuk UDP maupun TCP. Resolver virtual Android `198.18.0.2` diteruskan melalui VLESS ke `1.1.1.1:53`; bukan DNS langsung/bypass.
- AAAA/SVCB/HTTPS di DNS HP diberi NOERROR/NODATA untuk menghindari IPv6 yang gagal pada jalur akun yang diuji. QTYPE tunnel luar tidak terpengaruh. Ini bukan DNSSEC validator.
- Rute IPv6 ditangkap tetapi koneksi IPv6 ditolak cepat agar tidak bocor keluar VPN; situs IPv6-only belum didukung. ICMP dan fragmen SOCKS UDP belum didukung.
- Batas UDP: 60.000 byte/datagram, 32 tujuan/association, 64 stream UDP total, timeout idle 60 detik. Fragmentasi IP ditangani adapter sesuai kemampuannya; tidak ada klaim dukungan semua bentuk fragmentasi.
- Karena UDP dibawa lewat tunnel andal KCP/smux, latensi/performa tidak setara UDP langsung. **Keberhasilan STUN bukan bukti game, video call, QUIC, atau semua aplikasi sudah bekerja.**
- Tidak ada fallback jaringan langsung untuk trafik aplikasi, maupun bypass verifikasi sertifikat pada probe HTTPS.
- Transport DNS kandidat ini tidak memakai lapisan Noise/TLS tambahan. VLESS encryption=none dan base32 bukan enkripsi. HTTPS tujuan tetap diverifikasi. Jangan gunakan build uji ini untuk data sensitif.

## Opsi throughput (uji)

Mode 2 tetap bawaan dan disarankan. Checkbox **Buffer throughput besar** tersedia, **nonaktif secara bawaan** agar setelan normal yang sudah berjalan tetap tersedia.

| Parameter | Normal | Buffer besar |
|---|---|---|
| KCP send/receive window | 64 paket | 512 paket |
| smux receive / per-stream buffer | 1 MiB / 128 KiB | 4 MiB / 512 KiB |
| Adapter TCP buffer | 16 KiB | 64 KiB |
| Permintaan buffer UDP socket | default OS | RX1 MiB / TX256 KiB (OS bisa membatasi) |

Timer/retransmit KCP normal tidak diubah; kenaikan memori dibatasi dan bukan jaminan throughput. Coba ON/OFF dengan **QTYPE, server uji, dan jaringan yang sama**, lalu sambungkan ulang setiap perubahan. Matikan bila lebih lambat atau tidak stabil.

**Belum ada bukti bahwa versi ini menyamai 10–15 Mbps aplikasi referensi.** Eksperimen desktop awal dengan timer agresif tidak menunjukkan peningkatan konsisten, sehingga perubahan timer itu dibatalkan. Data eksperimen di `BENCHMARK-v0.1.4.json` bukan hasil APK akhir, bukan uji DeemXray, dan tidak dapat memprediksi speed HP. `scripts/benchmark.py` adalah alat transfer HTTPS terbatas dengan konfigurasi privat hanya lewat stdin.

URI dan CAA memakai codec akun yang diamati: URI priority/weight + character-strings base32; CAA flags/tag + base32. DNSKEY memakai prefix empat byte + payload biner. Parser menolak header/encoding yang tidak lengkap. Dukungan codec bukan jaminan semua resolver/server menerima record tersebut.

## Validasi

| Pemeriksaan | Hasil |
|---|---|
| Go vet + tes race berulang | PASS |
| Fixture SPF/URI/CAA/DNSKEY/NULL/TXT × smux1/2 → VLESS → TLS terverifikasi | PASS |
| SOCKS autentikasi, password salah, shutdown, IPv6 rejection | PASS |
| Kebijakan DNS TCP/UDP dan batas datagram UDP | PASS |
| UDP fixture: 0/1/31/1200/4096 byte, dua tujuan, stream persisten | PASS |
| Live SPF/NULL/URI/CAA/DNSKEY → HTTPS Google204 | PASS |
| URI/CAA/DNSKEY, profil normal dan buffer besar → HTTPS204 | PASS |
| Live DNS virtual → A → IPv4 hasil DNS → Google204/YouTube200/example.com200 | PASS |
| Live UDP VLESS → STUN Google19302/Cloudflare3478 | PASS, transaction ID dan magic cookie diperiksa |
| Android assembleRelease + lintRelease | PASS, 0 error |
| Signer v2/v3, APK alignment 16KB, dual ARM | Diperiksa sebelum rilis |
| APK v0.1.4 pada HP, game/QUIC/video call | Belum dikonfirmasi |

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

Go harus tersedia di PATH. Set `android/local.properties` jika SDK tidak terdeteksi. APK hasil build lokal belum ditandatangani. Gradle menghasilkan `app-armeabi-v7a-release-unsigned.apk`, `app-arm64-v8a-release-unsigned.apk`, dan `app-universal-release-unsigned.apk` di `android/app/build/outputs/apk/release/`. Kunci rilis tidak dipublikasikan.

`android/` berisi UI/VpnService, relay resolver terlindungi, serta adapter HEV berlisensi terbuka. `core/` berisi protokol dan tes Go. `protocol/` berisi parser dan tes Java. Lisensi dependensi dan revisi adapter dibundel dalam `android/app/src/main/assets/licenses/`. Inti menggunakan bagian DNSTT CC0 dan implementasi VLESS/control exchange independen; **tidak menyertakan binary aplikasi referensi DeemXray**.

## Riwayat singkat

- **0.1.43:** 98 QTYPE dari satu tabel untuk server, core, APK, iOS, dan panel; 72 tipe bisa membawa data (raw/charstr/base32/name), 26 tipe dijawab TXT; decoder mengikuti pointer kompresi; cek DNS resolver ikut QTYPE terpilih dan tampil satu baris; checker semua tipe UDP+TCP. Lihat [QTYPE-ALL-TYPES.md](QTYPE-ALL-TYPES.md).
- **0.1.4:** URI/CAA/DNSKEY, pilihan buffer throughput opt-in, diagnostik QTYPE/Mode/window, tes codec/transfer besar.
- **0.1.3:** UDP IPv4 melalui VLESS, lifecycle/limit per-flow, penghitung UDP.
- **0.1.2:** mode kompatibilitas IPv4, DNS virtual/filter, penghitung trafik langsung. Pengguna mengonfirmasi web terbuka.
- **0.1.1:** perbaikan handshake awal DNSTT; HTTPS langsung berhasil.
- **0.1.0:** build uji pertama, belum berhasil interoperabilitas.
