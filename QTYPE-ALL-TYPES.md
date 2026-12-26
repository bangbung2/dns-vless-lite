# QTYPE: semua tipe record, server + APK

Ringkas: dulu tunnel hanya bisa memakai 6 tipe record (TXT, SPF, NULL, DNSKEY,
URI, CAA) dan daftar itu ditulis ulang di 6 tempat berbeda. Sekarang ada **satu
tabel** (`core/dns/qtype.go`) berisi **98 tipe** dari registry IANA, dan semua
lapisan lain dibangkitkan dari tabel itu. Tidak ada lagi daftar yang bisa
berbeda antar file.

## Kenapa tidak semua tipe bisa dipakai

Tunnel menaruh data di **QNAME** saat naik dan di **RDATA** satu record jawaban
saat turun. Sisi QNAME tidak peduli tipe, jadi *setiap* tipe bisa dikirim
sebagai query. Sisi RDATA tidak: RDATA harus punya tempat untuk menaruh byte
stream yang diberi panjang.

Karena itu tabel membagi tipe ke 4 kelas pembawa (`CarrierClass`):

| Kelas | Cara menaruh data | Contoh |
|---|---|---|
| `raw` | byte apa adanya setelah header tetap | NULL, DNSKEY, DS, RRSIG, TLSA, OPENPGPKEY, SSHFP, CERT, WKS |
| `charstr` | deretan `<character-string>` gaya TXT | TXT, SPF, HINFO, X25, ISDN, GPOS, AVC |
| `base32` | teks base32 (URI pakai character-string, CAA tidak) | URI, CAA |
| `name` | payload jadi label base32 di dalam nama domain RDATA | NS, CNAME, PTR, DNAME, MX, SRV, SVCB, HTTPS, KX, AFSDB, RT, LP |

Hasilnya **72 tipe bisa membawa data**, **26 tipe tidak bisa**. Yang tidak bisa
bukan karena belum dikerjakan, tapi karena batas struktural:

- **RDATA berukuran tetap** — `A` (4 byte), `AAAA` (16), `LOC` (16), `EUI48` (6),
  `EUI64` (8). Stream yang diberi panjang tidak bisa diframing di ukuran tetap;
  kalau dipaksa, paket terakhir akan terpotong dan data hilang tanpa error.
- **Multi-field dengan dua nama / nama + bitmap** — `SOA`, `MINFO`, `RP`, `PX`,
  `NAPTR`, `NSEC`, `NSEC3`, `CSYNC`, `APL`, `TALINK`, `NXT`, `NSEC3PARAM`.
  Tidak ada tempat untuk byte mentah tanpa merusak sintaks.
- **Meta / zone transfer** — `OPT`, `TKEY`, `TSIG`, `AXFR`, `IXFR`, `MAILB`,
  `MAILA`, `ANY`. Tidak pernah jadi satu record jawaban.

Tipe di luar 72 itu tetap **diterima** sebagai QTYPE profil dan **tetap dijawab
server**, tapi jawabannya jatuh ke **TXT** (perilaku lama, dipertahankan supaya
klien versi lama tetap jalan). Ini dipilih di kode, bukan ditebak model.

## Batas yang perlu diketahui

1. **Label base32 lebih mahal.** Tipe kelas `name` menaruh payload di nama
   domain, jadi satu jawaban hanya membawa ~120 byte (tergantung panjang zone)
   dibanding ~500 byte di TXT. Untuk tipe itu throughput turun. Kode
   menghitung batasnya (`dns.NameCarrierMaxPayload`) dan **menolak** payload
   yang tidak muat (mengembalikan `nil`), bukan memotongnya.
2. **Kompression pointer.** Resolver bebas mengganti sufiks nama di RDATA
   dengan pointer kompresi. Karena itu klien membaca ulang jawaban dari **wire
   mentah** dan mengikuti pointer (`core/transport/dns.go`), bukan dari record
   yang sudah diparse. Ada test khusus untuk ini:
   `TestCarriersSurviveNameCompression`.
3. **Resolver strict bisa menolak.** Untuk tipe opaque, sebagian resolver
   memvalidasi sintaks RDATA. Yang paling aman tetap `TXT`, `NULL`, `DNSKEY`,
   `URI`, `CAA`, `NS`, `CNAME`. Skrip checker di bawah dipakai untuk membuktikan
   mana yang lolos di resolver Anda, bukan di resolver saya.
4. **`jev`/model tidak terlibat.** Semua keputusan tipe ada di kode.

## Yang berubah per file

| File | Perubahan |
|---|---|
| `core/dns/qtype.go` | **baru** — tabel 98 tipe, kelas pembawa, prefix RDATA, codec label, `EncodeCarrier` |
| `core/dns/table_test.go` | **baru** — invarian tabel + uji anti-drift terhadap Java/Swift/Python |
| `core/cmd/qtypegen/` | **baru** — pembangkit tabel untuk Java, shell, Swift |
| `core/server/dns.go` | `supported()`/`encodeRData()` lama (switch 6 tipe) diganti pemanggilan tabel; payload yang tidak muat = `nil`, bukan dipotong |
| `core/transport/dns.go` | decoder tabel-driven + pembacaan nama dari wire mentah dengan dukungan pointer kompresi |
| `core/engine/tunnel.go` | validasi QTYPE dari tabel; pesan error menyebut alasan tipe ditolak |
| `core/cmd/dnsvless-server/main.go` | `-qtype` divalidasi lewat tabel, bukan daftar 6 tipe |
| `protocol/.../DnsProfile.java`, `android/.../DnsProfile.java` | 42 → 98 tipe |
| `android/.../Settings.java` | picker = 72 tipe yang bisa membawa data |
| `android/.../DnsCheck.java` | cek resolver mengikuti QTYPE terpilih, hasil **satu baris** |
| `android/.../MainActivity.java` | tombol & tampilan hasil cek DNS jadi satu baris |
| `ios/.../DnsProfile.swift` | tabel 98 tipe — sekaligus **memperbaiki 4 kode yang salah**: `RT`=21 (dulu 19), `PX`=26 (dulu 21), `SPF`=99 (dulu 256), `URI`=256 (dulu 257) |
| `server/dns-vless-panel.py` | `Q_TYPES` = 72 pembawa, dibangkitkan |
| `assets/scripts/slowdns-qtype-check.sh` | **baru** — checker semua tipe, UDP + TCP, satu baris per tipe |

`slowdns-checker-v3.sh` **tidak diubah**.

## Cara verifikasi

```sh
cd core
go test ./...            # termasuk 4 uji anti-drift tabel
go vet ./...
```

Uji yang menjaga perubahan ini:

- `TestEveryCarrierRoundTrips` — setiap tipe yang mengaku bisa membawa data
  benar-benar di-encode, dijadikan wire, diparse, lalu di-decode kembali.
- `TestCarriersSurviveNameCompression` — payload selamat walau nama dikompresi.
- `TestServerAnswersInRequestedCarrier` — server menjawab dengan tipe yang
  diminta, bukan TXT, untuk ke-72 tipe.
- `TestServerFallsBackToTXTForNonCarriers` — A/AAAA/ANY/AXFR dijawab TXT.
- `TestGeneratedTablesMatchAndroid`, `TestShellTableMatchesGo`,
  `TestSwiftAndPanelTablesMatchGo` — gagal kalau tabel Java/Swift/Python/shell
  menyimpang dari Go.

## Yang wajib dilakukan sebelum APK dipakai

`libdnsvless.so` di `jniLibs/` adalah **binari Go yang sudah dikompilasi**. Inti
klien baru (dan semua tipe baru) belum masuk ke APK sampai dibangun ulang:

```sh
export ANDROID_NDK_HOME=/path/ndk/27.2.12479018
scripts/build-core.sh
```

Tanpa langkah itu, APK masih memakai inti lama yang hanya menerima 6 tipe —
server sudah mendukung semuanya, tapi aplikasinya belum.

## Checker

```sh
# semua tipe, UDP dan TCP, satu baris per tipe
./slowdns-qtype-check.sh 8.8.4.4
./slowdns-qtype-check.sh 8.8.4.4 zone.tunnel.anda
```

Contoh keluaran (lebar ±30 kolom, tidak melebar di HP):

```
 [OK] A           87  87  2jwb
 [OK] MX          95  95
 [NO] AXFR         —   —  udp:SERVFAIL tcp:SERVFAIL
```

Kolom: `status  QTYPE  ms-UDP  ms-TCP  catatan`. Untuk tipe yang tidak bisa
membawa data, NOERROR hanya berarti resolver mau meneruskan query — bukan
berarti tipe itu bisa dipakai tunnel.
