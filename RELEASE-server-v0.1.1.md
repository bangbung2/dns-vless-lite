# DNS VLESS Server 0.1.1

Server mandiri (native Go) untuk DNS VLESS Lite. **Dukungan semua qtype** dan
**otomatis menyesuaikan qtype permintaan klien**.

## Dukungan qtype

Server mendukung semua qtype klien:

| qtype | Type | Format |
|---|---|---|
| NULL | 10 | binary RDATA |
| TXT | 16 | TXT character-string |
| SPF | 99 | TXT (format SPF) |
| DNSKEY | 48 | 4 byte + binary |
| URI | 256 | priority/weight + base32 |
| CAA | 257 | flags/tag + base32 |

## Otomatis menyesuaikan qtype

Server merespons dengan qtype yang diminta klien. Jika qtype tidak didukung,
server **otomatis mengganti** ke qtype yang didukung (NULL/10) tanpa memutus
koneksi. Klien v0.1.32 ke atas toleran terhadap fallback ini.

## Instalasi

```
curl -fL https://raw.githubusercontent.com/bangbung2/dns-vless-lite/server-v0.1.1/server/install.sh -o install-dns-vless.sh && bash install-dns-vless.sh
```

## Artefak

- `dns-vless-server-linux-amd64` — VPS x86_64
- `dns-vless-server-linux-arm64` — VPS ARM64
- `install-dns-vless-server.sh` — installer
- `dns-vlessctl` — kontrol server
- `dns-vless-server.service` — unit systemd
- `server-SHA256SUMS.txt` — verifikasi SHA256
- `README-server.md` — dokumentasi lengkap
