# DNS VLESS Server 0.3.0

## Semua tipe record: 98 QTYPE, 72 di antaranya bisa membawa data

Server dulu hanya mengenali **6 tipe** (TXT, SPF, NULL, DNSKEY, URI, CAA) lewat
`switch` di `core/server/dns.go`; tipe lain dijawab TXT. Sekarang tipe dipilih
dari **satu tabel** (`core/dns/qtype.go`) yang sama dengan yang dipakai APK,
iOS, panel, dan skrip checker.

### Cara server menjawab

| Kelas | Tipe | RDATA |
|---|---|---|
| `raw` | NULL, DNSKEY, DS, CDS, CDNSKEY, RRSIG, SIG, KEY, TA, DLV, TLSA, SMIMEA, SSHFP, CERT, OPENPGPKEY, DHCID, IPSECKEY, HIP, ZONEMD, WKS, NSAP, ATMA, EID, NIMLOC, SINK, NINFO, RKEY, UNECE, ISO, UINFO, UID, GID, UNSPEC, NID, L32, L64, DOA, AMTRELAY, CLA, IPN, DSYNC, HHIT, BRID | header tetap + payload mentah |
| `charstr` | TXT, SPF, HINFO, X25, ISDN, GPOS, AVC, RESINFO, WALLET | character-string gaya TXT |
| `base32` | URI, CAA | teks base32 |
| `name` | NS, CNAME, PTR, DNAME, MX, SRV, SVCB, HTTPS, KX, AFSDB, RT, LP, MD, MF, MB, MG, MR, NSAP-PTR | payload jadi label base32 di nama RDATA |

Tipe di luar 72 itu (A, AAAA, LOC, EUI48/64, SOA, MINFO, RP, PX, NAPTR, NSEC,
NSEC3, NSEC3PARAM, CSYNC, APL, TALINK, NXT, OPT, TKEY, TSIG, AXFR, IXFR,
MAILB, MAILA, ANY) tetap **diterima** dan dijawab **TXT** — fallback lama,
supaya klien versi lama tidak putus.

### Detail teknis yang berubah

- `supported()` dan `encodeRData()` tidak lagi `switch` 6 tipe; keduanya
  membaca tabel. Encoder mengembalikan `nil` kalau payload tidak muat untuk
  tipe itu (mis. kelas `name` ~120 byte per jawaban) dan server mengirim yang
  sudah muat — **bukan memotong** payload di tengah paket.
- Klien membaca ulang RDATA dari wire mentah dan mengikuti pointer kompresi,
  jadi tipe seperti NS/CNAME/MX/SRV tetap bekerja walau resolver mengompresi
  nama di RDATA.
- `dnsvless-server -profile -qtype X` memvalidasi X lewat tabel; tidak ada lagi
  daftar 6 tipe terpisah di CLI.
- Panel: daftar QTYPE naik dari 6 menjadi 72 tipe pembawa.

### Upgrade

Installer di versi ini menunjuk `server-v0.3.0`:

```
curl -fL https://raw.githubusercontent.com/bangbung2/dns-vless-lite/server-v0.3.0/server/install.sh -o install-dns-vless.sh && bash install-dns-vless.sh
```

Config dan akun lama dipertahankan. Tidak ada perubahan format config.

### Batas yang jujur

- Tipe `name` menurunkan throughput (payload per jawaban lebih kecil).
- Sebagian resolver memvalidasi sintaks RDATA dan bisa menolak tipe
  non-standar; yang paling aman tetap TXT, NULL, DNSKEY, URI, CAA, NS, CNAME.
- Rilis ini **belum diuji pada VPS sungguhan**. Yang sudah lulus: `go test ./…`,
  `go test -race ./dns ./transport ./server`, `go vet ./…`, tes server-nyata
  lokal untuk ke-72 tipe pembawa (`TestServerAnswersInRequestedCarrier`) dan
  fallback TXT untuk non-pembawa (`TestServerFallsBackToTXTForNonCarriers`).
