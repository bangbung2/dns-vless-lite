# DNS VLESS Lite v0.1.33

## Perbaikan: hanya TXT yang berfungsi + hanya WiFi + resolver operator

### 1. Default qtype → TXT (paling kompatibel)
Default qtype diubah ke **TXT**. TXT adalah satu-satunya record type yang
semua resolver (operator, publik) forward dengan benar. qtype lain (SPF, URI,
CAA, DNSKEY, NULL) tetap didukung, tetapi sebagian resolver tidak memforward
type tidak umum — jika qtype lain tidak berfungsi, gunakan TXT.

### 2. Server auto-adapt fallback → TXT
Server 0.1.2: fallback qtype diubah ke TXT (bukan NULL) agar kompatibel
melalui resolver.

### 3. DoH resolver support (berjalan di data seluler)
**Resolver sekarang mendukung DoH** (DNS over HTTPS, port 443). Dengan DoH:
- Bekerja di **data seluler** (bypass blokir UDP 53 operator).
- **Tidak perlu DNS operator** — gunakan DoH publik (Cloudflare/Google).

Cara: di halaman pengaturan, ketuk **DoH: Cloudflare** atau **DoH: Google**,
lalu Simpan. Atau isi resolver biasa (host:port) untuk WiFi.

- Signature: v2 + v3 -> update langsung dari v0.1.32
