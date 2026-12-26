# DNS VLESS Server 0.3.1

## Satu server, banyak domain tunnel

Sampai 0.3.0 satu proses hanya bisa melayani **satu** domain tunnel, sehingga
domain kedua harus memakai port 53 kedua (tidak mungkin) atau VPS kedua.
Sekarang satu proses melayani **beberapa zona** sekaligus.

### Cara pakai

`domain` tetap zona utama. Tambahkan `domains` untuk zona lain:

```json
{
  "domain": "dnstt.1bin.ccwu.cc",
  "domains": ["dnstt.1bin.ccwu.cc", "dnstt.aiu.ccwu.cc"],
  "nameserver": "dns.1bin.ccwu.cc"
}
```

- Maksimum **8** zona per proses.
- `domain` otomatis ikut masuk daftar; duplikat (beda huruf besar/kecil atau
  titik di akhir) digabung.
- Config lama **tanpa** `domains` berjalan persis seperti sebelumnya — tidak ada
  perubahan perilaku, tidak ada migrasi.

### Detail teknis

- `Server.zones []dns.Name`; `matchZone()` memakai **longest match**, jadi
  `dnstt.aiu.ccwu.cc` tidak akan tertangkap zona `ccwu.cc` bila keduanya
  terdaftar.
- NS dan SOA apex dijawab dengan **nama zona itu sendiri**, bukan nama zona
  utama.
- Query di luar semua zona dijawab **REFUSED**, bukan dilayani dari zona utama.
- `nameserver` wajib berada di luar semua zona (harus di zone lain yang
  mendelegasikannya); dicek saat `-check`.
- `Summary()` menampilkan `zones=N (…)` supaya jelas berapa zona aktif.

### Profil untuk zona kedua

`dns-vless-server -profile` dulu selalu memakai zona utama. Sekarang ada
`-domain`:

```
dns-vless-server -config /etc/dns-vless-server/config.json -profile -qtype TXT -domain dnstt.aiu.ccwu.cc
dns-vlessctl profile TXT "" dnstt.aiu.ccwu.cc
```

Domain harus salah satu zona yang dilayani (kalau tidak, ditolak dengan exit 2).
Host nameserver mengikuti pola installer `dns.<induk zona>`: zona
`dnstt.aiu.ccwu.cc` menghasilkan `dns.aiu.ccwu.cc`. Tanpa `-domain` keluarannya
sama persis seperti 0.3.0 — tidak ada perubahan perilaku.

### Uji

Test baru `TestServerServesMultipleDomains` menjalankan satu instance dengan
tiga zona dan memastikan setiap zona menjawab payload, apex NS menyebut dirinya
sendiri, dan nama di luar zona dijawab REFUSED. `TestConfigMultipleDomainsValidation`
menguji dedup, batas 8 zona, dan penolakan `nameserver` di dalam zona.
`go vet ./...` dan `go test ./...` lulus.

### Upgrade

```
curl -fL https://raw.githubusercontent.com/bangbung2/dns-vless-lite/server-v0.3.1/server/install.sh -o install-dns-vless.sh && bash install-dns-vless.sh
```

Installer mempertahankan seluruh isi `config.json` (termasuk `domains`) dan akun
lama. Format config hanya **bertambah** satu field opsional.
