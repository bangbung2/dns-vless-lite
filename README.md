# DNS VLESS Lite — 0.1.2-test

APK Android native Java eksperimental, tanpa WebView/iklan, untuk pengujian akun DNSTT/VLESS. **Perbaikan handshake tunnel: uji langsung akun berhasil untuk NULL/SPF hingga HTTPS terverifikasi.** Masih perlu pengujian APK pada HP; bukan jaminan semua aplikasi/game bekerja.

## Pakai di HP

1. Instal APK universal, Android 8.0 atau lebih baru.
2. Tempel profil `dnstt://`; tautan yang tersalin sebagai Markdown juga dibersihkan saat dibaca.
3. Tekan **Baca profil**, pilih **SPF**, resolver `1.1.1.1:53`, Mode 2.
4. Tekan **Sambungkan VPN Uji**, izinkan VPN Android, lalu coba buka situs.
5. Jika gagal, coba Mode 1 atau NULL/TXT. Gunakan **Salin diagnostik aman** untuk melaporkan hasil tanpa akun.
6. **Putuskan** menutup TUN dan proses inti; tersedia juga di notifikasi.

Profil tidak dibundel di APK. Simpan/Lihat/Sembunyikan/Hapus tersedia; penyimpanan persisten menggunakan Android Keystore AES-GCM. Cadangan Android dinonaktifkan. Screenshot dinonaktifkan agar profil tidak tersalin tanpa sengaja.

## Yang benar-benar ada

- Native Java Activity/VpnService, tanpa dependensi UI tambahan.
- ARM64 + ARM32 dalam satu APK; min26 / target35.
- QTYPE SPF (RR99), NULL, TXT; resolver bisa diganti; smux1/2 untuk percobaan kompatibilitas.
- Inti Go independen berbasis format DNSTT berlisensi CC0 + KCP/smux + VLESS; tidak memakai APK/binary DeemXray.
- Adapter TUN HEV berlisensi terbuka dari proyek sebelumnya, disertai lisensi/revisi.
- Soket resolver dilindungi VpnService.protect dan diikat ke jaringan fisik; inti mengirim melalui relay UDP loopback.
- SOCKS lokal wajib password acak per sesi; konfigurasi akun dikirim melalui stdin, tidak ditulis sebagai JSON plaintext.
- TCP seluruh HP dan penerusan DNS melalui VLESS TCP/53. UDP game/QUIC/ICMP tidak didukung pada versi ini; Mode kompatibilitas IPv4: koneksi IPv6 ditangkap dan ditolak cepat agar aplikasi bisa fallback, bukan dibocorkan ke jaringan fisik.
- Uji HTTPS memverifikasi sertifikat, tanpa allowInsecure atau fallback jaringan langsung. Label VPN uji aktif bukan klaim internet bekerja.

## Validasi

- Go vet dan tes race: PASS untuk NULL/TXT/SPF x smux1/2 melalui fixture DNS -> KCP -> smux -> VLESS -> TLS dengan verifikasi sertifikat.
- Jalur SOCKS autentikasi -> SPF -> VLESS -> HTTPS fixture: PASS; password salah ditolak; shutdown listener diuji.
- Truncated response, invalid config dan pembatalan pending read: PASS.
- Android assembleRelease + lintRelease: PASS (0 error, 2 peringatan UI nonblokir).
- ARM64/ARM32 executable berhasil dibangun dengan Android NDK r27c; ELF LOAD 16KB; alignment APK dan tanda tangan v2/v3 terverifikasi.
- Belum dijalankan pada HP/emulator Android. Tidak mengklaim VPN HP sudah lolos tes.
- Live v0.1.1: NULL dan SPF dengan transport DNS UDP/smux2 berhasil Google HTTPS204 dengan verifikasi sertifikat setelah control-stream handshake diperbaiki.
- Live jalur adapter SPF: SOCKS terautentikasi -> DNS UDP gaya HP -> VLESS TCP/53 berhasil; SOCKS -> VLESS -> HTTPS Google204 berhasil. Lihat LIVE-VALIDATION-v0.1.1.json (tanpa akun).
- v0.1.0 gagal karena melewatkan control-stream handshake sebelum VLESS; bukan karena transport akun perlu diganti menjadi TCP.

## Batas keamanan

Transport DNS kandidat tidak memakai Noise/TLS tambahan. VLESS encryption=none bukan enkripsi; base32 bukan enkripsi. HTTPS situs tetap diperiksa, tetapi jangan gunakan APK uji ini untuk data sensitif. UDP selain DNS dibuang. Tidak ada jaminan kecepatan, anonimitas, atau kompatibilitas server. Keystore melindungi profil tersimpan, bukan menjadikan protokol tunnel terenkripsi.

## Sumber dan build

`android/`: aplikasi, Gradle wrapper, adapter HEV dan lisensinya. `core/`: Go dan tes independen. `protocol/`: parser Java dan tes. `scripts/build-core.sh` membangun dua ABI. Gunakan JDK17, Android SDK35, Gradle8.9, AGP8.7.3, Go1.27.4, Android NDK27.2.12479018. Set ANDROID_HOME, JAVA_HOME, ANDROID_NDK_HOME dan PATH Go. Ubah android/local.properties sesuai SDK lokal (file ini tidak disertakan arsip sumber).

```
sh scripts/build-core.sh
cd android
./gradlew assembleRelease lintRelease
```

APK hasil build lokal belum ditandatangani. Kunci rilis privat tidak disertakan. Lisensi dependensi lengkap dibundel dalam assets/licenses APK dan arsip sumber. Tidak ada akun, endpoint pengguna, atau kunci penandatanganan di sumber rilis.


## Perubahan 0.1.1

Melakukan control-stream exchange satu byte sebelum membuka stream VLESS. Wire behavior ditemukan lewat inspeksi statis aplikasi referensi; implementasi sendiri, tidak menyalin kode ataupun menyertakan binary aplikasi referensi. Handshake adalah setup transport, bukan bukti autentikasi VLESS; keberhasilan VLESS dan HTTPS diuji terpisah. Diagnostik sekarang menampilkan Transport akun UDP dan status handshake. Kunci tanda tangan/package sama: instal sebagai pembaruan, akun tersimpan dipertahankan.


## Perubahan 0.1.2: mode kompatibilitas IPv4

Laporan HP: beberapa situs terbuka tetapi lainnya gagal walaupun handshake dan VLESS aktif. Probe terpisah ke Google, YouTube, Wikipedia, example.com menemukan koneksi IPv4/domain mencapai TLS/HTTP, sedangkan keempat koneksi IPv6 berakhir dengan TLS EOF. Ini bukti masalah jalur IPv6 yang diuji, bukan bukti bahwa semua kegagalan di HP hanya disebabkan IPv6.

- DNS Android memakai resolver virtual 198.18.0.2; query diteruskan lewat VLESS ke 1.1.1.1:53, bukan ke jaringan langsung. Resolver tunnel luar tetap mengikuti input pengguna, transport UDP.
- DNS dalam VPN untuk AAAA28/SVCB64/HTTPS65 dibalas NOERROR/NODATA untuk menghindari IPv6 dan petunjuk HTTP3 yang tidak tersedia. A/TXT/SPF tidak difilter. Kebijakan kompatibilitas ini bukan validasi DNSSEC; AD dikosongkan pada respons sintetis.
- DNS UDP maupun TCP melewati kebijakan yang sama; IPv6 tujuan yang tersimpan di cache ditolak cepat oleh SOCKS, sementara rute IPv6 tetap ditangkap agar tidak bypass VPN. Situs IPv6-only tidak didukung pada mode ini.
- TX/RX sekarang dihitung selama transfer, bukan baru setelah koneksi tutup; diagnostik menampilkan DNS kompatibilitas dan IPv6 ditolak.
- Live test jalur bergaya HP: SOCKS UDP -> resolver virtual -> DNS A melalui VLESS -> IP hasil DNS -> TLS/HTTP berhasil Google204, YouTube200, example.com200. AAAA/HTTPS menghasilkan NODATA sesuai kebijakan. Bukan tes pemutaran video atau bukti kecepatan.
- Tes race menambahkan pemeriksaan DNS sintetis, kebijakan TCP/UDP DNS dan penolakan IPv6.
- Tetap perlu diuji pada HP; instal sebagai update, sambungkan ulang dan tutup/buka browser agar cache lama tidak terus dipakai.
