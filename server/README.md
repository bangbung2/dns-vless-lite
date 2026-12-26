# DNS VLESS Server — 0.3.1

Server mandiri yang cocok dengan DNS VLESS Lite APK, **Mode 2**. Native Go, tanpa Xray/DeemXray binary dan tanpa database; panel web opsional memakai file config JSON yang sama. Ubuntu 24.04 pada VPS 1 CPU/1 GB adalah target awal.

## Persyaratan

- VPS Linux x86_64 atau ARM64 dengan root/systemd; bukan Termux/proot.
- IPv4 publik dan akses masuk **UDP 53 serta TCP 53**. UDP publik wajib: TCP-only ingress tidak cukup.
- Domain yang record A dan NS-nya dapat diubah.
- Tidak ada program lain pada IP antarmuka yang akan dipakai, port 53. Installer tidak mematikan systemd-resolved/BIND/dnsmasq dan tidak mengubah `/etc/resolv.conf` atau SSH.

## Instalasi di VPS

```
curl -fL https://raw.githubusercontent.com/bangbung2/dns-vless-lite/server-v0.3.1/server/install.sh -o install-dns-vless.sh && bash install-dns-vless.sh
```

Installer mengunduh binary siap pakai dan memeriksa SHA256; tidak mengompilasi Go di VPS 1 GB. Digest disajikan pada kanal HTTPS yang sama, bukan tanda tangan independen. Domain/IP dibaca interaktif; UUID baru dibuat pada VPS. Konfigurasi dan akun lama dipertahankan saat installer diulang.

Jika memasukkan `contoh.com`, nama yang dibuat adalah:

| Type | Name/FQDN | Value |
|---|---|---|
| A | `dns.contoh.com` | IPv4 publik VPS |
| NS | `dnstt.contoh.com` | `dns.contoh.com` |

Gunakan **DNS only**, jangan proxy HTTP/CDN untuk record A tersebut. Jangan menambah AAAA pada nameserver IPv4 ini. NS mendelegasikan subdomain `dnstt`, bukan mengganti nameserver seluruh domain. Jangan menambah DS/DNSSEC untuk child tunnel yang tidak ditandatangani. Jangan menghapus record website/email/domain yang ada.

Installer menampilkan nama dan IP nyata sesuai input, bukan mengubah DNS provider otomatis. Jika UFW sudah aktif, installer meminta izin menambahkan port 53/UDP+TCP tanpa mengubah aturan SSH. Jika firewall provider aktif, buka port itu di dashboard provider juga. Installer tidak mengaktifkan UFW baru.

Untuk VPS di belakang NAT, IP antarmuka lokal dan IP publik bisa berbeda. A record memakai IP publik; service bind ke IP lokal yang dideteksi dari route. Admin dapat menetapkan `DNS_VLESS_LISTEN_IP` sebelum instalasi jika perlu memilih antarmuka khusus. Salah IP/port yang sedang dipakai akan menghentikan instalasi, bukan mematikan DNS lain.

## Profil APK

```
dns-vlessctl profile SPF
```

Perintah ini menampilkan **profil privat lengkap**. Jangan kirim profil/UUID ke issue, screenshot publik, atau log. Salinan ada di `/root/dns-vless-profile.txt` mode600. Tempel profil ke APK, gunakan **Mode 2**. SPF/URI/CAA/DNSKEY/NULL/TXT tersedia; semuanya diuji dengan inti klien yang sama. Binary DeemXray dan akun pihak lain tidak dipakai/dibundel. Kompatibilitas terhadap aplikasi lain belum diklaim.

Default field `dns=` pada profil sekarang memakai **IPv4 listen server:53** langsung. Ini tetap jalan ketika record A nameserver publik belum dibuat; resolver publik `1.1.1.1:53` dapat dipaksa secara eksplisit dengan `dns-vless-server -profile -resolver 1.1.1.1:53`, tetapi jalur itu baru tuntas setelah A record nameserver benar-benar ada dan terlihat oleh resolver publik.

Konfigurasi `/etc/dns-vless-server/config.json` disimpan root:dns-vless mode640 dalam direktori750. UUID akun utama dan akun tambahan diperiksa constant-time sebelum koneksi keluar; tidak ada SOCKS publik atau recursion DNS umum. Control-stream handshake bukan autentikasi; VLESS UUID tetap wajib setiap stream aplikasi.

## Pengelolaan

```
dns-vlessctl status
dns-vlessctl log
dns-vlessctl restart
dns-vlessctl tune balanced
dns-vlessctl tune fast
```

- `balanced`: KCP window512, cocok untuk mulai.
- `fast`: KCP window1024; memakai lebih banyak resource, belum terbukti lebih cepat pada VPS pengguna.
- `tune` membuat backup config privat, mempertahankan UUID dan DNS payload size, memvalidasi sebelum restart, serta mencoba memulihkan config lama bila restart gagal. Profil tidak perlu diganti.
- Tidak ada limit aplikasi yang sengaja ditetapkan 10 Mbps; ada **resource guard**: QPS5000 default, sessions8, streams64, peers32, pending DNS1024, UDP packet60.000B dan timeout idle. Batas tersebut dapat membatasi throughput di kondisi tertentu, bukan jaminan kecepatan.
- Default UDP DNS payload1232 menghindari fragmentasi umum. `maxUDP` dapat diubah ke1232..4096 oleh admin, tetapi nilai tinggi dapat menyebabkan fragmentasi/filtering dan justru menurunkan konektivitas. Mode fast tidak otomatis menaikkannya.
- Tidak mengubah sysctl/kernel secara global. Buffer socket dapat dibatasi kernel/provider. Service memakai GOMAXPROCS1, GOMEMLIMIT256MiB, MemoryMax384M agar ada ruang untuk Ubuntu/SSH pada VPS1GB.
- Konfigurasi baru perlu restart. `maxSessions`1..16, `maxStreams`1..256, `window`64..1024, `workers`1..16, `maxQPS`100..20000; jangan menaikkan semua batas sekaligus.

**30 Mbps bukan janji.** CPU, RTT/lokasi VPS, kapasitas provider, resolver, QTYPE, ukuran DNS/fragmentasi, setting klien dan pola koneksi menentukan hasil. Bandingkan pada akun/jaringan/server speedtest yang sama. Belum ada benchmark server terpasang di VPS pengguna.

## Keamanan dan batas

- Server hanya meneruskan IPv4 publik. Loopback, private/CGNAT/link-local/metadata/reserved/multicast/IPv6 ditolak. DNS target divalidasi lalu dialamatkan ke IP yang sudah diperiksa untuk mencegah DNS rebinding. Ini bukan audit keamanan menyeluruh.
- UUID adalah kredensial; VLESS encryption=none dan base32 bukan enkripsi. DNS transport tidak memakai Noise/TLS tambahan. HTTPS aplikasi tetap memberikan enkripsi target; jangan gunakan build uji untuk data sensitif.
- Autentikasi mencegah penggunaan relay tanpa akun, tetapi frontend DNS publik/control handshake dapat diserang DoS; ada batas resource, bukan jaminan anti-DDoS. Firewall/provider protections tetap diperlukan.
- TCP aplikasi memiliki batas sesi saat ini 5 menit; UDP idle60 detik. ICMP, IPv6, expired/quota belum didukung. Multi-UUID akun dan panel dasar didukung; kuota per-akun belum ada. Game/QUIC/video call di VPS nyata belum diuji.
- DNS yang disajikan hanya authoritative untuk subdomain tunnel, bukan open recursive resolver. NS/SOA dasar dan DNS-over-TCP fallback tersedia. Tidak menyajikan zone DNSSEC bertanda tangan.
- Journal berisi angka agregat, bukan UUID, isi paket atau riwayat tujuan situs. Perintah `profile` sengaja menampilkan rahasia hanya atas permintaan admin.

## Pengujian pengembangan

`go vet ./...` dan `go test -race ./...` lulus. Server nyata lokal (bukan fixture server semu) diuji dengan inti klien APK: control exchange -> UUID -> HTTPS dengan sertifikat diverifikasi dan payload48KB, lalu UDP dengan datagram0/1/31/1200/4096B. Sejak 0.3.0, pemilihan QTYPE diuji terpisah untuk **ke-72 tipe pembawa** (encode -> wire -> parse -> decode) plus fallback TXT untuk 26 tipe non-pembawa. Tes lain mencakup UUID salah tidak pernah dial, kebijakan private/metadata, NS authoritative via TCP, TC/stash/TCP fallback, config bounds dan shutdown outbound idle. Ini tidak membuktikan delegasi DNS/firewall/kecepatan pada VPS pengguna.

Installer dan manager diperiksa sintaks Bash; unit diperiksa dengan systemd-analyze menggunakan path executable uji. Belum ada uji instalasi Ubuntu VM penuh; verifikasi VPS pengguna tetap wajib. Kode installer dapat dibaca sebelum dijalankan.

## Build mandiri

Dari direktori `core/`, dengan Go1.27.4:

```
go test -race ./...
CGO_ENABLED=0 GOOS=linux GOARCH=amd64 go build -trimpath -ldflags='-s -w' -o dns-vless-server ./cmd/dnsvless-server
```

ARM64: ganti `GOARCH=arm64`. Dependensi sama dengan klien, lisensi/notice disertakan dalam rilis. Kode server independen; format transport didasarkan DNSTT CC0 dan perilaku wire yang diuji.


Binary Linux amd64 juga dijalankan dengan account dummy lokal dan egress publik nyata: HTTPS Google204 terverifikasi, STUN UDP Google dengan transaction ID cocok, NS authoritative, dan shutdown bersih semuanya PASS. Ringkasan tersanitasi: `VALIDATION.json`. Angka RSS sampel saat idle/traffic ringan bukan estimasi RAM maksimum saat banyak pengguna. ARM64 dibangun tetapi tidak dieksekusi pada mesin ARM dalam pengujian ini.

## Dukungan qtype (semua type klien)

Server mendukung **semua qtype** yang digunakan klien DNS VLESS Lite:

| qtype | Type code | Format RDATA |
|---|---|---|
| NULL | 10 | binary RDATA langsung |
| TXT | 16 | TXT character-string |
| SPF | 99 | TXT character-string (format SPF) |
| DNSKEY | 48 | 4 byte tetap + binary payload |
| URI | 256 | priority/weight + base32 |
| CAA | 257 | flags/tag + base32 |

### Otomatis menyesuaikan qtype permintaan klien

Server **secara otomatis merespons dengan qtype yang diminta klien**. Jika klien
menggunakan qtype yang tidak didukung (misal A, AAAA, CNAME, atau type lain),
server otomatis **mengganti** ke qtype yang didukung (NULL/10) tanpa memutus
koneksi — klien yang kompatibel tetap menerima data tunnel dengan benar.

Klien DNS VLESS Lite v0.1.32 ke atas juga toleran: bila server menjawab dengan
qtype berbeda dari yang diminta (fallback), klien tetap mendekode payload
sesuai type jawaban. Jadi server dan klien saling menyesuaikan qtype secara
otomatis.

## Catatan versi

### 0.3.1

- Satu proses dapat melayani beberapa zona tunnel sekaligus lewat `domains`
  (maksimum 8). `domain` tetap menjadi zona utama, sehingga konfigurasi lama
  tidak berubah perilakunya.
- Pencocokan zona memakai longest-match, dan setiap zona menjawab NS/SOA apex
  dengan namanya sendiri. Nama di luar semua zona dijawab REFUSED.
- Installer tetap mempertahankan seluruh isi `config.json` saat update, jadi
  daftar `domains` tidak hilang.

### 0.3.0

- **Semua tipe record**: server menerima 98 QTYPE dari registry IANA dan
  menjawab dalam tipe yang diminta untuk 72 tipe yang bisa membawa data
  (`raw`, `charstr`, `base32`, dan `name`). Rinciannya di
  [QTYPE-ALL-TYPES.md](../QTYPE-ALL-TYPES.md).
- 26 tipe yang tidak bisa membawa stream (A, AAAA, SOA, AXFR, IXFR, ANY, meta,
  RDATA berukuran tetap) tetap diterima dan dijawab sebagai **TXT** — fallback
  lama dipertahankan.
- Tabel QTYPE kini satu sumber (`core/dns/qtype.go`) dan dipakai juga oleh
  APK, iOS, panel, dan skrip checker; ada tes yang gagal bila tabel menyimpang.
- Klien membaca RDATA nama dari wire mentah dan mengikuti pointer kompresi,
  jadi NS/CNAME/MX/SRV tetap bekerja lewat resolver yang mengompresi.
- Panel: pilihan QTYPE mengikuti 72 tipe pembawa, bukan 6.

### 0.2.0

- Multi-UUID tetap didukung: field `uuid` utama plus array `accounts` bernama.
- Profil tanpa flag `-resolver` memakai IPv4 `listen:53` langsung, sehingga bootstrap CLI/APK inti tetap teruji walau A record nameserver publik belum tersedia.
- Panel web v1.2.0: form HTML tanpa JavaScript wajib, listener port 80 dan 8080, daftar akun, profil per akun, dan restart.
- Uji langsung dari inti klien ke VDS produksi: keenam QTYPE awal berhasil sampai HTTPS `200` lewat jalur DNS langsung; jalur resolver publik tetap menunggu A record nameserver. Tipe baru (0.3.0) belum diuji di VPS.

- Server 0.1.1: dukungan banyak qtype + auto-adapt fallback.
- Kompatibel dengan klien DNS VLESS Lite v0.1.32 ke atas.

## Catatan versi 0.1.3

- Default fallback qtype diubah ke **TXT** (paling kompatibel melalui resolver).
- Semua qtype tetap didukung; auto-adapt fallback kini ke TXT.

## Rekomendasi qtype

Gunakan **TXT** untuk kompatibilitas maksimal. qtype lain (SPF, URI, CAA,
DNSKEY, NULL) tetap didukung, tetapi beberapa resolver tidak memforward type
tidak umum — jika tidak berfungsi, gunakan **TXT**.

## Catatan versi 0.1.3

- Version string server diperbarui ke **0.1.3** (installer memverifikasi versi).
- Default profile qtype ke **TXT** (paling kompatibel).
- Installer mengunduh dari release `server-v0.1.6`.

## Catatan versi 0.1.4

- **Alias port DNS**: server sekarang listen di **port 53** **dan** **port 5300** (UDP+TCP).
- Kedua port menerima query DNS yang sama — pakai salah satu.
- Config: `listen` (port 53) + `altListen` (port 5300).
- Installer: cek port 53+5300, UFW allow 53+5300, config baru otomatis include `altListen`.
- Upgrade: config lama otomatis ditambahkan `altListen`.

## Catatan versi 0.1.7

- **Window KCP dinaikkan**: `window 512 → 8192` (batas validasi 1024 → 16384).
- Buffer smux: `MaxReceiveBuffer 4MB → 8MB`, `MaxStreamBuffer 512KB → 1MB`.
- Default tuning: sessions 16, streams 256, workers 8, maxQPS 20000.
- **maxUDP tetap 1232** (resolver operator) — 4096 terbukti lebih lambat.
- Bersama client v0.1.37 (window 16384), efektif window naik 1024 → 8192 untuk kecepatan sustain.

## Catatan versi 0.1.6

- **Revert tuning ke nilai optimal** — restore default tuning seperti 0.1.4 yang terbukti lebih cepat:
  - `maxUDP`: 4096 → **1232** (payload pas melalui resolver operator; 4096 bikin lambat karena resolver membatasi/drop payload besar → re-transmit)
  - `window`: 1024 → **512**
  - `maxSessions`: 16 → **8**
  - `maxStreams`: 256 → **64**
  - `workers`: 8 → **4**
  - `maxQPS`: 20000 → **5000**
- **Penyebab 0.1.5 lambat**: `maxUDP 4096` tidak cocok saat client pakai resolver operator — resolver jadi perantara yang membatasi payload besar, causing re-transmit.
- `maxUDP 4096` hanya cocok untuk koneksi **langsung** (resolver = IP server, tanpa perantara). Untuk resolver operator, gunakan 1232.
- Installer: config baru otomatis pakai tuning optimal.

## Panel web (panel/1.2.0)

Bila asset rilis menyertakan `dns-vless-panel.py` dan `dns-vless-panel.service`, installer memasang panel di `0.0.0.0:80` dan `0.0.0.0:8080` dengan HTTP Basic auth. Tampilan memakai form HTML biasa (tanpa JavaScript wajib): status service, edit domain tunnel dan nameserver, daftar akun UUID (utama + akun tambahan), tambah/rotasi/hapus akun, profil per akun untuk TXT/SPF/URI/NULL/CAA/DNSKEY, restart, dan log 40 baris. Alamat IP listen/port DNS tidak diedit dari panel.

- Akun utama memakai field `uuid`; akun tambahan ada di array `accounts` dengan `name` dan `uuid`. Keduanya diterima saat handshake. Maksimum 16 akun tambahan; UUID kosong pada form tambah akun dibuat otomatis.
- Autentikasi HTTP Basic `admin`; password acak dibuat sekali saat instalasi dan disimpan sebagai hash SHA-256 di `/etc/dns-vless-panel/htpasswd` (mode 600). Lima kegagalan login dari satu IP diblokir 15 menit di proses panel.
- Akses publik: `http://<IP-VPS>/` (port 80) atau `http://<IP-VPS>:8080`. Koneksi ini belum TLS; ganti password dengan `dns-vlessctl panel-passwd`, dan tambahkan reverse proxy TLS bila panel akan dipakai jangka panjang.
- Simpan config selalu dibuat backup `config.json.panel-backup.<timestamp>`; validasi `dns-vless-server -check` lebih dulu, dan bila restart gagal config lama dipulihkan.
- Perintah: `dns-vlessctl panel` (status + alamat), `dns-vlessctl panel-passwd` (ganti password admin), `dns-vlessctl profile TXT tamu-1` (profil akun bernama).
