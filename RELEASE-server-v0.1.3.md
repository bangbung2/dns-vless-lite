# DNS VLESS Server 0.1.3

## Pembaruan script installer

- **Version string** server diperbarui ke **0.1.3** (sebelumnya masih 0.1.0-test).
- **Installer memverifikasi versi** binary: mengharapkan `DNS VLESS Server 0.1.3`.
  Jika versi tidak sesuai, installer menolak menginstal (aman dari binary salah).
- **Default profile qtype → TXT** (paling kompatibel melalui resolver).
- Installer mengunduh dari release `server-v0.1.3`.

## Dukungan qtype

Semua qtype didukung (NULL, TXT, SPF, DNSKEY, URI, CAA). Gunakan **TXT** untuk
kompatibilitas maksimal. Auto-adapt fallback ke TXT.

## Instalasi

```
curl -fL https://raw.githubusercontent.com/bangbung2/dns-vless-lite/server-v0.1.3/server/install.sh -o install-dns-vless.sh && bash install-dns-vless.sh
```

## Catatan

- Kompatibel dengan klien v0.1.33 ke atas (DoH support).
- Upgrade dari 0.1.2: jalankan installer lagi, konfigurasi/akun dipertahankan.
