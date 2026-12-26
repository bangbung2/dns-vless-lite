# DNS VLESS Lite v0.1.43

## Semua tipe record (QTYPE), bukan cuma 6

Sebelumnya aplikasi hanya menerima **6 QTYPE** (TXT, SPF, URI, CAA, DNSKEY,
NULL) dan daftar itu ditulis terpisah di 6 tempat — Go server, Go core, Java
protocol, Java app, Swift iOS, dan panel Python. Isinya berbeda-beda, jadi
menambah tipe di satu file tidak berpengaruh ke yang lain. Swift bahkan punya
4 kode yang salah (`RT`, `PX`, `SPF`, `URI`).

Sekarang ada **satu tabel** (`core/dns/qtype.go`) berisi **98 tipe** dari
registry IANA, dan semua lapisan dibangkitkan dari tabel itu. Ada 4 tes yang
**gagal** kalau ada file yang menyimpang lagi.

### Yang bisa dipilih sekarang

**72 tipe bisa membawa data** dan muncul di pemilih QTYPE:

- **TXT, SPF, NULL, DNSKEY, URI, CAA** (yang lama, tetap paling kompatibel)
- **NS, CNAME, PTR, DNAME, MX, SRV, SVCB, HTTPS** — payload masuk ke nama
  domain di RDATA
- **DS, CDS, CDNSKEY, RRSIG, SIG, TLSA, SMIMEA, SSHFP, CERT, OPENPGPKEY,
  DHCID, IPSECKEY, HIP, ZONEMD, KEY, TA, DLV** — digest/signature/kunci
- **HINFO, X25, ISDN, GPOS, AVC, RESINFO, WALLET**
- dan sisanya yang RDATA-nya opaque: WKS, NSAP, ATMA, EID, NIMLOC, SINK,
  NINFO, RKEY, UNECE, ISO, UINFO, UID, GID, UNSPEC, NID, L32, L64, DOA,
  AMTRELAY, CLA, IPN, DSYNC, HHIT, BRID, MD, MF, MB, MG, MR, NSAP-PTR,
  AFSDB, RT, KX, LP

**26 tipe tidak bisa membawa data** dan tidak ditawarkan di pemilih: `A`,
`AAAA`, `LOC`, `EUI48`, `EUI64` (RDATA berukuran tetap 4/16/16/6/8 byte —
stream yang diberi panjang tidak bisa diframing), `SOA`, `MINFO`, `RP`, `PX`,
`NAPTR`, `NSEC`, `NSEC3`, `NSEC3PARAM`, `CSYNC`, `APL`, `TALINK`, `NXT`
(sintaks multi-field), serta `OPT`, `TKEY`, `TSIG`, `AXFR`, `IXFR`, `MAILB`,
`MAILA`, `ANY` (meta / zone transfer).

Kalau tautan `dnstt://` memakai salah satu tipe itu, aplikasi menolak dengan
pesan yang jelas, bukan diam-diam gagal.

### Cek DNS resolver: satu baris

Tombol **“Cek DNS resolver (TXT google.com)”** menjadi **“Cek DNS resolver
(QTYPE terpilih)”** dan mengikuti QTYPE yang sedang dipilih. Hasilnya satu
baris, tidak turun baris di layar HP:

```
8.8.4.4:53  AKTIF · 87 ms · MX: 10 smtp.google.com
8.8.4.4:53  GAGAL · 3000 ms · timeout 3 dtk
```

Jenis jawaban yang dikenali: TXT/SPF (isi teks), A (alamat IPv4), tipe lain
secara jumlah jawaban. Saat VPN aktif, cek keluar langsung ke resolver (di
luar tunnel) seperti sebelumnya.

### Checker semua tipe (skrip, bukan di dalam app)

`android/app/src/main/assets/scripts/slowdns-qtype-check.sh` — baru. Mengecek
**semua tipe lewat UDP dan TCP sekaligus**, satu baris per tipe:

```
 [OK] A           87  87  2jwb
 [OK] MX          95  95
 [NO] AXFR         —   —  udp:SERVFAIL tcp:SERVFAIL
```

```sh
./slowdns-qtype-check.sh 8.8.4.4
./slowdns-qtype-check.sh 8.8.4.4 zone.tunnel.anda
```

`slowdns-checker-v3.sh` tidak diubah.

### Penting

- **Wajib rebuild inti**: `libdnsvless.so` adalah binari Go jadi. Jalankan
  `export ANDROID_NDK_HOME=…/ndk/27.2.12479018 && sh scripts/build-core.sh`
  sebelum `./gradlew assembleRelease`. Tanpa itu APK masih memakai inti lama
  yang hanya menerima 6 tipe.
- Kompatibel dengan **server 0.3.0**. Server 0.2.0 dan yang lebih lama tetap
  bisa dipakai: server lama menjawab TXT untuk tipe yang tidak dikenal, dan
  klien ini tetap membaca jawaban TXT.
- Signature: v2 + v3 → update langsung dari v0.1.42.
- **Belum diuji pada HP** untuk tipe selain yang lama. Keberhasilan tipe
  bergantung resolver: sebagian resolver memvalidasi sintaks RDATA dan menolak
  tipe non-standar. Yang paling aman di lapangan tetap TXT, NULL, DNSKEY, URI,
  CAA, NS, CNAME. Pakai skrip checker untuk melihat mana yang lolos di
  jaringan Anda, bukan menganggap semuanya pasti jalan.
- Tipe kelas `name` (NS/CNAME/MX/SRV/…) membawa ~120 byte per jawaban,
  lebih sedikit dari TXT (~500 byte), jadi throughput bisa lebih rendah.
