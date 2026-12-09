# DNS VLESS Server 0.1.4

## Alias DNS port 5300 (selain port 53)

Server sekarang **listen di dua port DNS**:
- **Port 53** (UDP+TCP) — port DNS standar
- **Port 5300** (UDP+TCP) — **alias**, menerima query DNS yang sama

Kedua port menerima query DNS identik — klien bisa pakai salah satu.

## Config

```json
{
  "listen":    "<IP>:53",
  "altListen": "<IP>:5300",
  ...
}
```

- `listen`: port utama (53)
- `altListen`: port alias (5300), opsional (default `0.0.0.0:5300`)

## Installer

- Cek port **53 + 5300** bebas sebelum install.
- UFW: izin UDP+TCP **53 dan 5300**.
- Config baru otomatis include `altListen`.
- Upgrade: config lama otomatis ditambahkan `altListen`.

## Catatan

- Kedua port butuh **UDP 53 + 5300** dan **TCP 53 + 5300** dibuka di firewall VPS.
- Rekomendasi record DNS: arahkan `dnstt.<domain>` / `ns.<domain>` ke IP VPS, lalu query lewat port 53 **atau** 5300.
- Kompatibel dengan klien v0.1.33 ke atas.
- Upgrade dari 0.1.3: jalankan installer lagi, konfigurasi/akun dipertahankan.
