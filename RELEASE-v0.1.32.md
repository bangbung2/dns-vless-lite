# DNS VLESS Lite v0.1.32

## Kompatibel dengan server 0.1.1 (dukungan semua qtype + auto-adapt)

Client engine diperbarui agar **toleran terhadap qtype jawaban server**. Jika
server merespons dengan qtype berbeda dari yang diminta (auto-adapt fallback),
klien tetap mendekode payload dengan benar. Server 0.1.1 mendukung semua qtype
(NULL, TXT, SPF, DNSKEY, URI, CAA) dan secara otomatis menyesuaikan qtype
permintaan klien.

- Signature: v2 + v3 (cert sama) -> update langsung dari v0.1.31
