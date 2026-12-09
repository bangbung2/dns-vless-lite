# DNS VLESS Server 0.1.2

## Perbaikan kompatibilitas qtype

- **Default fallback qtype → TXT** (paling kompatibel melalui resolver).
- Semua qtype tetap didukung (NULL, TXT, SPF, DNSKEY, URI, CAA).
- Auto-adapt fallback kini ke **TXT** (bukan NULL).

## Rekomendasi

Gunakan **TXT** untuk kompatibilitas maksimal melalui resolver (operator/publik).
qtype lain tetap didukung, tetapi sebagian resolver tidak memforward type tidak
umum — jika qtype lain tidak berfungsi, gunakan TXT.

## Kompatibel dengan klien v0.1.33 ke atas (DoH support).
