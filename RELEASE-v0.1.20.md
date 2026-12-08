# DNS VLESS Lite v0.1.20

## Yang baru

**Export akun bersih** — tombol Export sekarang menyalin **hanya tautan `dnstt://`** yang bersih (UUID@host:port + query params + fragmen nama), bukan lagi blok teks berlabel. Tautan ini bisa langsung ditempel kembali ke Import profil dan dipulihkan 100%.

Format tautan yang dihasilkan:
```
dnstt://<UUID>@<host>:<port>?protocol=vless&domain=<domain>&dns=<resolver>&qtype=<QTYPE>&transport=udp&utls=none#<nama-profil>
```

**Import tetap kompatibel** — Import masih menerima:
- Tautan `dnstt://` tunggal (format baru ini)
- Blok backup lama (dengan label `Tautan:`, `QTYPE:`, `Resolver:`, `Mode sesi:`, `Buffer throughput:`)

## Konversi konfigurasi Xray JSON → dnstt://

Konfigurasi Xray JSON dengan transport `dnstt` dikonversi ke tautan `dnstt://` sebagai berikut:

| Field JSON (outbounds[0]) | → Bagian tautan |
|---|---|
| `settings.vnext[0].address` | host (`@host`) |
| `settings.vnext[0].port` | port |
| `settings.vnext[0].users[0].id` | userinfo (UUID, sebelum `@`) |
| `streamSettings.dnsttSettings.domain` | `domain` |
| `streamSettings.dnsttSettings.server` | `dns` (URL-encoded) |
| `streamSettings.dnsttSettings.qtype` | `qtype` |
| `streamSettings.dnsttSettings.transport` | `transport` |
| `streamSettings.dnsttSettings.utls` | `utls` |
| `tag` | fragmen (`#tag`) |

Contoh:
```
dnstt://eaee4f13-862a-4257-aafa-31057b6cbfbf@xd.hackdeem.biz.id:53?protocol=vless&domain=ns-sg.hackdeem.biz.id&dns=1.1.1.1%3A53&qtype=SPF&transport=udp&utls=none#proxy
```

## Catatan

- Signature: v2 + v3 (cert sama `daed2fe2...`) → **update langsung dari v0.1.19**, tidak perlu uninstall.
- Fitur: import/export profil, cek DNS operator (IPv4+IPv6), cek update APK.

## Unduh

- `app-universal.apk` — satu APK untuk semua perangkat
- `app-arm64-v8a.apk` — Android 64-bit ARM
- `app-armeabi-v7a.apk` — Android 32-bit ARM
