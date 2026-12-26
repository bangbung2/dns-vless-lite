#!/bin/bash
# ==========================================================
#  SLOW DNS QTYPE CHECKER  —  UDP + TCP, satu baris per tipe
# ==========================================================
# Baru: mengecek SEMUA tipe record (98), bukan cuma TXT.
#  - setiap tipe diuji lewat UDP dan TCP sekaligus
#  - hasilnya SATU BARIS per tipe: nama + ms UDP + ms TCP
#    jadi tidak melebar / tidak turun baris di layar HP
#
# Pemakaian:
#   ./slowdns-qtype-check.sh 8.8.4.4
#   ./slowdns-qtype-check.sh 8.8.4.4 google.com
#   ./slowdns-qtype-check.sh 8.8.4.4 zz.tunnel-anda.com   # uji zone tunnel sendiri
#
# Butuh: dig (Termux: pkg install dnsutils)
# ==========================================================

RED='\033[0;31m'; GREEN='\033[0;32m'; YELLOW='\033[1;33m'
CYAN='\033[0;36m'; DIM='\033[2m'; NC='\033[0m'

RESOLVER="${1:-}"
DOMAIN="${2:-google.com}"
WAIT="${QTYPE_TIMEOUT:-2}"     # detik per query, dig +time

if [ -z "$RESOLVER" ]; then
    echo -e "${YELLOW}Pemakaian:${NC} $0 <IP_RESOLVER> [domain]"
    echo -e "  contoh : $0 8.8.4.4"
    echo -e "           $0 8.8.4.4 zone.tunnel.anda"
    exit 1
fi
if ! command -v dig >/dev/null 2>&1; then
    echo -e "${RED}dig tidak ada. Termux: pkg install dnsutils${NC}"
    exit 1
fi

# --- Tabel QTYPE (dibuat dari core/dns/qtype.go, jangan diedit manual) ---
QTYPES=(A:1 NS:2 MD:3 MF:4 CNAME:5 SOA:6 MB:7 MG:8 MR:9 NULL:10 WKS:11 PTR:12 HINFO:13 MINFO:14 MX:15 TXT:16 RP:17 AFSDB:18 X25:19 ISDN:20 RT:21 NSAP:22 NSAP-PTR:23 SIG:24 KEY:25 PX:26 GPOS:27 AAAA:28 LOC:29 NXT:30 EID:31 NIMLOC:32 SRV:33 ATMA:34 NAPTR:35 KX:36 CERT:37 A6:38 DNAME:39 SINK:40 OPT:41 APL:42 DS:43 SSHFP:44 IPSECKEY:45 RRSIG:46 NSEC:47 DNSKEY:48 DHCID:49 NSEC3:50 NSEC3PARAM:51 TLSA:52 SMIMEA:53 HIP:55 NINFO:56 RKEY:57 TALINK:58 CDS:59 CDNSKEY:60 OPENPGPKEY:61 CSYNC:62 ZONEMD:63 SVCB:64 HTTPS:65 DSYNC:66 HHIT:67 BRID:68 UNECE:69 ISO:70 SPF:99 UINFO:100 UID:101 GID:102 UNSPEC:103 NID:104 L32:105 L64:106 LP:107 EUI48:108 EUI64:109 TKEY:249 TSIG:250 IXFR:251 AXFR:252 MAILB:253 MAILA:254 ANY:255 URI:256 CAA:257 AVC:258 DOA:259 AMTRELAY:260 RESINFO:261 WALLET:262 CLA:263 IPN:264 TA:32768 DLV:32769)

# Satu query: cetak "ms|status|jumlah_jawaban"
probe() {
    local t="$1" proto="$2" out rc time status answers tcpflag
    if [ "$proto" = tcp ]; then tcpflag="+tcp"; else tcpflag="+notcp"; fi
    out=$(timeout $((WAIT + 3)) dig @"$RESOLVER" "$DOMAIN" "$t" \
          $tcpflag +time="$WAIT" +tries=1 +dnssec=0 +noall +comments +stats 2>/dev/null)
    rc=$?
    if [ $rc -eq 124 ] || [ -z "$out" ]; then
        echo "-|TIMEOUT|0"; return
    fi
    # "; -> opcode: QUERY, status: NOERROR, id: 1"  dan "QUERY: 1, ANSWER: 4,"
    echo "$out" > /tmp/.sdnsq.$$ 2>/dev/null
    status=$(sed -n 's/.*status: \([A-Z]*\).*/\1/p' /tmp/.sdnsq.$$ 2>/dev/null | head -n1)
    answers=$(sed -n 's/.*ANSWER: \([0-9]*\).*/\1/p' /tmp/.sdnsq.$$ 2>/dev/null | head -n1)
    time=$(sed -n 's/.*Query time: \([0-9]*\) msec.*/\1/p' /tmp/.sdnsq.$$ 2>/dev/null | head -n1)
    rm -f /tmp/.sdnsq.$$
    [ -z "$status" ] && status="TANPA-JAWAB"
    [ -z "$answers" ] && answers=0
    [ -z "$time" ] && time="-"
    echo "$time|$status|$answers"
}

# ms kolom: 3 siku + "ms" tidak perlu, header sudah bilang ms -> hemat lebar
fmt_ms() { if [ "$1" = "-" ]; then printf '%3s' '—'; else printf '%3s' "$1"; fi; }

supports() { # NOERROR dianggap didukung untuk tipe ini
    case "$1" in NOERROR|NXDOMAIN) return 0;; *) return 1;; esac
}

udp_ok=0; tcp_ok=0; both=0; total=0
udp_no=0; tcp_no=0
rows_ok=""; rows_no=""

printf '%b\n' "${CYAN}==========================================================${NC}"
printf '%b\n' "${CYAN}   SLOW DNS QTYPE CHECKER — UDP + TCP${NC}"
printf '%b\n' "${CYAN}==========================================================${NC}"
printf '  Resolver : %b\n' "${GREEN}${RESOLVER}${NC}"
printf '  Domain   : %b\n' "${GREEN}${DOMAIN}${NC}"
printf '  Tipe     : %d\n' "${#QTYPES[@]}"
printf '  Format   : NAMA  udp  tcp  (ms)   %b\n' "${DIM}— = tidak menjawab${NC}"
printf '%b\n' "${DIM}----------------------------------------------------------${NC}"

for item in "${QTYPES[@]}"; do
    t="${item%%:*}"; code="${item##*:}"
    u=$(probe "$t" udp);  ums="${u%%|*}";  rest="${u#*|}"; ustat="${rest%%|*}"; uans="${rest##*|}"
    c=$(probe "$t" tcp);  cms="${c%%|*}";  crest="${c#*|}"; cstat="${crest%%|*}"; cans="${crest##*|}"
    total=$((total+1))

    uok=0; cok=0
    supports "$ustat" && uok=1
    supports "$cstat" && cok=1
    [ "$uok" = 1 ] && udp_ok=$((udp_ok+1)) || udp_no=$((udp_no+1))
    [ "$cok" = 1 ] && tcp_ok=$((tcp_ok+1)) || tcp_no=$((tcp_no+1))
    [ "$uok" = 1 ] && [ "$cok" = 1 ] && both=$((both+1))

    ans=$((uans > cans ? uans : cans))
    # Satu baris, sempit: status  nama  udp  tcp  [jwb]  [catatan]
    if [ "$uok" = 1 ] && [ "$cok" = 1 ]; then mark="${GREEN}[OK]${NC}"
    elif [ "$uok" = 1 ] || [ "$cok" = 1 ]; then mark="${YELLOW}[½ ]${NC}"
    else mark="${RED}[NO]${NC}"; fi

    note=""
    [ "$uok" = 1 ] || note="udp:${ustat}"
    if [ "$cok" != 1 ]; then note="${note:+$note }tcp:${cstat}"; fi
    [ "$ans" -gt 0 ] && note="${note:+$note }${ans}jwb"

    printf ' %b %-10s %s %s' "$mark" "$t" "$(fmt_ms "$ums")" "$(fmt_ms "$cms")"
    [ -n "$note" ] && printf '  %s' "$note"
    printf '\n'

    if [ "$uok" = 1 ]; then rows_ok="$rows_ok $t"; else rows_no="$rows_no $t"; fi
done

printf '%b\n' "${DIM}----------------------------------------------------------${NC}"
printf '  Dicek      : %d tipe (UDP+TCP)\n' "$total"
printf '  UDP OK     : %d   TCP OK : %d   dua-duanya : %d\n' "$udp_ok" "$tcp_ok" "$both"
printf '  UDP gagal  : %d   TCP gagal : %d\n' "$udp_no" "$tcp_no"
printf '\n'
printf '  %b\n' "${GREEN}UDP OK:${NC}"
printf '%s\n' "$rows_ok" | fold -s -w 44 | sed 's/^/    /' 
printf '  %b\n' "${RED}UDP gagal:${NC}"
printf '%s\n' "$rows_no" | fold -s -w 44 | sed 's/^/    /' 
printf '\n'
printf '%b\n' "${DIM}Catatan: NOERROR hanya berarti resolver mau meneruskan tipe itu."
printf '%b\n' "Bukan jaminan tipe itu bisa dipakai jadi pembawa data tunnel.${NC}"
printf 'Uji zone tunnel sendiri: %s <resolver> <zone.tunnel.anda>\n' "$0"
exit 0
