#!/bin/bash
# ==========================================
# SLOW DNS TUNNEL CHECKER V3
# PINGBINTAR (Smart Ping Keepalive) + DNS PUSH MENU
# ==========================================
# Tambahan V3:
#  1. PINGBINTAR  — smart ping keepalive. Mengawasi jaringan terus.
#     Kalau jaringan mati, otomatis ngirim ping BARU berulang-ulang
#     (keep alive) biar koneksi tetap hidup dan jaringan kembali stabil.
#  2. DNS PUSH    — menu dns checker dengan tombol pilih resolver.
#     Tekan nomor -> PUSH ke lokasi resolver yang dipilih: langsung
#     diterapkan + dicek, bisa sekalian diterapin ke DNS lokal
#     (/etc/resolv.conf).
# Kompatibel V2: ./slowdns-checker-v3.sh <IP_RESOLVER>
# ==========================================

RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
CYAN='\033[0;36m'
BLUE='\033[0;34m'
MAGENTA='\033[0;35m'
NC='\033[0m'

export TERM="${TERM:-xterm}"

# --- STATE / FILES ---
STATE_DIR="${HOME}/.slowdns_checker_v3"
mkdir -p "$STATE_DIR"

KEEPALIVE_PID="$STATE_DIR/keepalive.pid"
KEEPALIVE_STOP="$STATE_DIR/keepalive.stop"
KEEPALIVE_LOG="$STATE_DIR/keepalive.log"
AUTO_PID="$STATE_DIR/auto.pid"
AUTO_STOP="$STATE_DIR/auto.stop"
AUTO_LOG="$STATE_DIR/auto.log"
NETWORK_STATE="$STATE_DIR/network_state"
LAST_RESOLVER="$STATE_DIR/last_resolver"
PING_TARGET_FILE="$STATE_DIR/ping_target"
PING_INTERVAL_FILE="$STATE_DIR/ping_interval"

PING_BURST=3          # ping baru per burst saat jaringan mati
PING_TIMEOUT=2        # timeout per ping (detik)
BACKOFF_MAX=30        # backoff maks saat masih mati
AUTO_INTERVAL=30      # interval auto-cek DNS (detik)

RESOLVER="${1:-}"     # V2 compat: ./script.sh <IP_RESOLVER>
PING_TARGET=""
PING_INTERVAL=5

# --- PRESET RESOLVER ---
RESOLVERS=(
    "165.21.100.88|SlowDNS Default"
    "10.202.175.90|SlowDNS Alternatif"
    "1.1.1.1|Cloudflare"
    "8.8.8.8|Google"
    "9.9.9.9|Quad9"
    "208.67.222.222|OpenDNS"
)

banner() {
    clear
    echo -e "${CYAN}==========================================${NC}"
    echo -e "${CYAN}     SLOW DNS TUNNEL CHECKER V3          ${NC}"
    echo -e "${CYAN}==========================================${NC}"
}

load_state() {
    [ -f "$PING_TARGET_FILE" ] && PING_TARGET=$(cat "$PING_TARGET_FILE")
    [ -f "$PING_INTERVAL_FILE" ] && PING_INTERVAL=$(cat "$PING_INTERVAL_FILE")
    if [ -z "$RESOLVER" ] && [ -f "$LAST_RESOLVER" ]; then
        RESOLVER=$(cat "$LAST_RESOLVER")
    fi
    [[ "$PING_INTERVAL" =~ ^[0-9]+$ ]] || PING_INTERVAL=5
}

valid_ip() {
    [[ "$1" =~ ^([0-9]{1,3}\.){3}[0-9]{1,3}$ ]]
}

# ---------- INFO JARINGAN ----------
get_local_dns() {
    if [ -f /etc/resolv.conf ]; then
        DNS=$(grep -E "^\s*nameserver" /etc/resolv.conf | awk '{print $2}' | head -n 1)
        if [ -n "$DNS" ]; then echo "$DNS"; return; fi
    fi
    if command -v getprop >/dev/null 2>&1; then
        DNS=$(getprop net.dns1)
        if [ -n "$DNS" ]; then echo "$DNS"; return; fi
    fi
    if command -v ip >/dev/null 2>&1; then
        GW=$(ip route | grep default | awk '{print $3}' | head -n 1)
        if [ -n "$GW" ]; then echo "$GW (Gateway)"; return; fi
    fi
    echo "Tidak terdeteksi"
}

show_network_info() {
    local local_ip
    local_ip=$(hostname -I 2>/dev/null | awk '{print $1}')
    if [ -z "$local_ip" ]; then
        local_ip=$(ip route get 1.1.1.1 2>/dev/null | awk '{print $7; exit}')
    fi
    echo -e "\n${CYAN}[*] Informasi Jaringan Saat Ini:${NC}"
    echo -e "    Local IP     : ${GREEN}${local_ip:-Tidak terdeteksi}${NC}"
    echo -e "    Local DNS    : ${GREEN}$(get_local_dns)${NC}"
    if [ -n "$RESOLVER" ]; then
        echo -e "    Target DNS   : ${GREEN}${RESOLVER}${NC}"
    fi
}

# ---------- PINGBINTAR ----------
detect_ping_target() {
    local gw=""
    if command -v ip >/dev/null 2>&1; then
        gw=$(ip route 2>/dev/null | grep default | awk '{print $3}' | head -n 1)
    fi
    if [ -n "$gw" ]; then echo "$gw"; else echo "1.1.1.1"; fi
}

ping_once() {
    local target="$1"
    local out latency
    out=$(ping -c 1 -W "$PING_TIMEOUT" "$target" 2>/dev/null)
    if [ $? -eq 0 ]; then
        latency=$(echo "$out" | awk -F'time=' '/time=/{print $2}' | awk '{print $1}')
        LAST_LATENCY="${latency:-0}"
    else
        LAST_LATENCY="-"
    fi
    # daemon menulis ke file — status (process lain) bisa baca
    echo "$LAST_LATENCY" > "$STATE_DIR/last_latency" 2>/dev/null
    [ "$LAST_LATENCY" = "-" ] && return 1
    return 0
}

save_kpi() {
    local up="$1" down="$2" total="$3" lost="$4"
    echo "$up"    > "$STATE_DIR/kpi_up"
    echo "$down"  > "$STATE_DIR/kpi_down"
    echo "$total" > "$STATE_DIR/kpi_total"
    echo "$lost"  > "$STATE_DIR/kpi_lost"
}

pingbint_ar_loop() {
    local target="$1"
    local up=0 down=0 total=0 lost=0
    local backoff=0 prev_state="UNKNOWN"

    echo "$(date '+%F %T') [KEALIVE] PINGBINTAR mulai — target: $target, interval: ${PING_INTERVAL}s" >> "$KEEPALIVE_LOG"

    while true; do
        if [ -f "$KEEPALIVE_STOP" ]; then
            echo "$(date '+%F %T') [KEALIVE] PINGBINTAR stop" >> "$KEEPALIVE_LOG"
            break
        fi

        if ping_once "$target"; then
            total=$((total + 1)); up=$((up + 1))
            echo "UP" > "$NETWORK_STATE"
            if [ "$prev_state" != "UP" ]; then
                echo "$(date '+%F %T') [KEALIVE] Jaringan stabil kembali — ping rutin dijaga (keep alive)" >> "$KEEPALIVE_LOG"
            fi
            prev_state="UP"; backoff=0
            save_kpi "$up" "$down" "$total" "$lost"
            sleep "$PING_INTERVAL"
        else
            total=$((total + 1)); lost=$((lost + 1)); down=$((down + 1))
            echo "DOWN" > "$NETWORK_STATE"
            echo "$(date '+%F %T') [KEALIVE] Jaringan MATI — kirim PINGBINTAR (ping baru) keep alive..." >> "$KEEPALIVE_LOG"

            local i
            for i in $(seq 1 "$PING_BURST"); do
                if ping_once "$target"; then
                    total=$((total + 1)); up=$((up + 1))
                    echo "UP" > "$NETWORK_STATE"
                    echo "$(date '+%F %T') [KEALIVE] REKOVER — jaringan hidup lagi" >> "$KEEPALIVE_LOG"
                    prev_state="UP"; backoff=0
                    break
                fi
                total=$((total + 1)); lost=$((lost + 1))
                sleep 1
            done

            backoff=$((backoff * 2 + 1))
            [ "$backoff" -gt "$BACKOFF_MAX" ] && backoff=$BACKOFF_MAX
            save_kpi "$up" "$down" "$total" "$lost"
            if [ "$prev_state" != "DOWN" ]; then
                echo "$(date '+%F %T') [KEALIVE] Masih mati — tunggu ${backoff}s, lalu ping baru lagi" >> "$KEEPALIVE_LOG"
            fi
            prev_state="DOWN"
            sleep "$backoff"
        fi
    done
}

is_running() {
    [ -f "$1" ] && kill -0 "$(cat "$1")" 2>/dev/null
}

start_keepalive() {
    if is_running "$KEEPALIVE_PID"; then
        echo -e "${YELLOW}[!] PINGBINTAR sudah jalan.${NC}"
        return
    fi
    if ! command -v ping >/dev/null 2>&1; then
        echo -e "${RED}[✗] Komponen 'ping' tidak ada. Install dulu (pkg install iputils-ping).${NC}"
        return
    fi
    if [ -z "$PING_TARGET" ]; then
        PING_TARGET=$(detect_ping_target)
        echo -e "${YELLOW}[*] Target ping otomatis terdeteksi: ${GREEN}$PING_TARGET${NC}"
    fi
    rm -f "$KEEPALIVE_STOP"
    # nohup tidak bisa jalankan fungsi shell — bungkus dengan bash -c + declare -f
    export STATE_DIR KEEPALIVE_STOP NETWORK_STATE KEEPALIVE_LOG PING_INTERVAL PING_TIMEOUT PING_BURST BACKOFF_MAX
    nohup bash -c "$(declare -f ping_once save_kpi pingbint_ar_loop); pingbint_ar_loop \"\$1\"" bash "$PING_TARGET" >> "$KEEPALIVE_LOG" 2>&1 &
    echo $! > "$KEEPALIVE_PID"
    echo -e "${GREEN}[✓] PINGBINTAR aktif!${NC} Target: ${CYAN}$PING_TARGET${NC} | Interval: ${PING_INTERVAL}s | Burst ping baru saat mati: ${PING_BURST}"
}

stop_keepalive() {
    if ! is_running "$KEEPALIVE_PID"; then
        echo -e "${YELLOW}[!] PINGBINTAR tidak sedang jalan.${NC}"
        return
    fi
    touch "$KEEPALIVE_STOP"
    kill "$(cat "$KEEPALIVE_PID")" 2>/dev/null
    rm -f "$KEEPALIVE_PID" "$KEEPALIVE_STOP"
    echo -e "${GREEN}[✓] PINGBINTAR dihentikan.${NC}"
}

status_keepalive() {
    echo -e "${CYAN}=== STATUS PINGBINTAR ===${NC}"
    if is_running "$KEEPALIVE_PID"; then
        local loss="?"
        local kpi_total kpi_lost
        kpi_total=$(cat "$STATE_DIR/kpi_total" 2>/dev/null || echo 0)
        kpi_lost=$(cat "$STATE_DIR/kpi_lost" 2>/dev/null || echo 0)
        [ "$kpi_total" -gt 0 ] 2>/dev/null && loss=$((kpi_lost * 100 / kpi_total))
        echo -e "  Status      : ${GREEN}AKTIF${NC} (PID $(cat "$KEEPALIVE_PID"))"
        echo -e "  Target      : ${GREEN}${PING_TARGET:-auto}${NC}"
        echo -e "  Interval    : ${GREEN}${PING_INTERVAL}s${NC}"
        echo -e "  Kiri/Sksl   : up ${GREEN}$(cat "$STATE_DIR/kpi_up" 2>/dev/null || echo 0)${NC} | down ${RED}$(cat "$STATE_DIR/kpi_down" 2>/dev/null || echo 0)${NC} | loss ${YELLOW}${loss}%${NC}"
        echo -e "  Jaringan    : $( [ "$(cat "$NETWORK_STATE" 2>/dev/null)" = "UP" ] && echo -e "${GREEN}UP - stabil${NC}" || echo -e "${RED}DOWN - ping baru berjalan${NC}" )"
        echo -e "  Last ping   : ${GREEN}$(cat "$STATE_DIR/last_latency" 2>/dev/null || echo 0) ms${NC}"
    else
        echo -e "  Status      : ${RED}TIDAK AKTIF${NC}"
    fi
    echo -e "  Log         : ${CYAN}$KEEPALIVE_LOG${NC}"
    echo -e "\n  ${BLUE}-- Aktivitas terakhir --${NC}"
    tail -n 5 "$KEEPALIVE_LOG" 2>/dev/null | sed 's/^/  /'
    echo
}

# ---------- DNS CHECK (dari V2) ----------
dns_check() {
    local resolver="${1:-$RESOLVER}"
    if [ -z "$resolver" ]; then
        echo -e "${YELLOW}[!] Belum ada resolver. Gunakan menu 1 (PUSH) dulu.${NC}"
        return 1
    fi
    if ! valid_ip "$resolver"; then
        echo -e "${RED}[✗] Format IP resolver tidak valid: $resolver${NC}"
        return 1
    fi
    if ! command -v dig >/dev/null 2>&1; then
        echo -e "${RED}[✗] 'dig' tidak ditemukan. Install: ${CYAN}pkg install dnsutils${NC} (Termux) / ${CYAN}apt install dnsutils${NC} (Linux)"
        return 1
    fi

    local domain="google.com"
    echo -e "\n${CYAN}[*] Mengirim DNS Query (TXT) ke $resolver:53...${NC}"
    echo -e "    (Mohon tunggu maksimal 3 detik)..."

    local start_time end_time response latency
    start_time=$(date +%s%3N)
    response=$(dig @"$resolver" "$domain" TXT +short +time=3 +tries=1 2>/dev/null)
    end_time=$(date +%s%3N)
    latency=$((end_time - start_time))

    echo -e "\n${CYAN}=========================================${NC}"
    if [ -n "$response" ]; then
        echo -e "${GREEN} (Success) SlowDNS Tunnel is Supported! ${NC}"
        echo -e "${CYAN}=========================================${NC}"
        echo -e "  DNS Resolver : ${GREEN}$resolver${NC}"
        echo -e "  Response     : ${GREEN}$response${NC}"
        echo -e "  Latency      : ${GREEN}$latency ms${NC}"
        echo -e "  Status       : ${GREEN}AKTIF - Bisa dipakai untuk DNSTT${NC}"
        echo "$(date '+%F %T') [CHECK] $resolver -> OK (${latency}ms)" >> "$AUTO_LOG" 2>/dev/null
        return 0
    else
        echo -e "${RED} (Failed) Resolver Tidak Merespon! ${NC}"
        echo -e "${CYAN}=========================================${NC}"
        echo -e "  DNS Resolver : ${RED}$resolver${NC}"
        echo -e "  Status       : ${RED}BLOCKED / MATI / TIMEOUT${NC}"
        echo -e "\n${YELLOW}Kemungkinan Penyebab:${NC}"
        echo -e "  1. IP Resolver memang mati/down."
        echo -e "  2. ISP Anda memblokir port 53 (DNS eksternal)."
        echo -e "  3. Jaringan lambat / tidak stabil."
        echo "$(date '+%F %T') [CHECK] $resolver -> FAIL" >> "$AUTO_LOG" 2>/dev/null
        return 1
    fi
    echo -e "${CYAN}=========================================${NC}\n"
}

# ---------- DNS PUSH ----------
apply_local_dns() {
    local dns="$1"
    if [ -f /etc/resolv.conf ]; then
        cp -f /etc/resolv.conf "/etc/resolv.conf.bak.$(date +%s)" 2>/dev/null
        if sed -i '/^[[:space:]]*nameserver/d' /etc/resolv.conf 2>/dev/null && \
           printf 'nameserver %s\n' "$dns" >> /etc/resolv.conf 2>/dev/null && \
           grep -q "$dns" /etc/resolv.conf 2>/dev/null; then
            echo -e "  ${GREEN}[✓] /etc/resolv.conf diterapin: nameserver $dns${NC}"
        else
            echo -e "  ${YELLOW}[!] Gagal menulis /etc/resolv.conf (butuh akses root/proot). Resolver tetap dipakai untuk cek.${NC}"
        fi
    else
        echo -e "  ${YELLOW}[!] /etc/resolv.conf tidak ada di env ini — skip, resolver hanya dipakai untuk cek.${NC}"
    fi
}

menu_push() {
    echo -e "${CYAN}=== DNS PUSH — PILIH RESOLVER ===${NC}"
    local count=${#RESOLVERS[@]}
    for i in "${!RESOLVERS[@]}"; do
        local ip label
        ip=$(echo "${RESOLVERS[$i]}" | cut -d'|' -f1)
        label=$(echo "${RESOLVERS[$i]}" | cut -d'|' -f2)
        echo -e "  $((i + 1)). ${GREEN}$ip${NC}  —  ${label}"
    done
    echo -e "  $((count + 1)). ${MAGENTA}Ketik IP manual${NC}"
    echo

    local choice ip="" manual
    read -rp "Tombol: Pilih nomor resolver [1]: " choice
    choice=${choice:-1}
    if [[ "$choice" =~ ^[0-9]+$ ]] && [ "$choice" -ge 1 ] && [ "$choice" -le "$count" ]; then
        ip=$(echo "${RESOLVERS[$((choice - 1))]}" | cut -d'|' -f1)
    else
        read -rp "Ketik IP resolver: " manual
        ip="$manual"
    fi

    if ! valid_ip "$ip"; then
        echo -e "${RED}[✗] IP tidak valid.${NC}\n"
        return
    fi

    echo -e "\n${YELLOW}[PUSH] -> lokasi resolver: ${GREEN}$ip${NC}"
    echo "$ip" > "$LAST_RESOLVER"
    RESOLVER="$ip"

    local apply
    read -rp "Terapkan juga ke DNS lokal (/etc/resolv.conf)? (y/n) [n]: " apply
    case "$apply" in
        [yY]) echo; apply_local_dns "$ip" ;;
    esac

    echo
    dns_check "$ip"
    echo
}

# ---------- MODE OTOMATIS ----------
auto_check_loop() {
    local resolver
    resolver=$(cat "$LAST_RESOLVER" 2>/dev/null)
    echo "$(date '+%F %T') [AUTO] Mulai — resolver: $resolver, interval: ${AUTO_INTERVAL}s" >> "$AUTO_LOG"
    while true; do
        if [ -f "$AUTO_STOP" ]; then
            echo "$(date '+%F %T') [AUTO] Stop" >> "$AUTO_LOG"
            break
        fi
        if [ "$(cat "$NETWORK_STATE" 2>/dev/null)" = "UP" ] && [ -n "$resolver" ]; then
            echo "$(date '+%F %T') [AUTO] Cek DNS $resolver ..." >> "$AUTO_LOG"
            dns_check "$resolver" >> "$AUTO_LOG" 2>&1
        fi
        sleep "$AUTO_INTERVAL"
    done
}

start_auto() {
    if ! is_running "$AUTO_PID"; then
        if ! is_running "$KEEPALIVE_PID"; then
            start_keepalive || return
        fi
        [ -n "$RESOLVER" ] || { echo -e "${RED}[✗] Belum ada resolver. Push dulu lewat menu 1.${NC}"; return; }
        rm -f "$AUTO_STOP"
        # nohup tidak bisa jalankan fungsi shell — bungkus dengan bash -c + declare -f
        export STATE_DIR AUTO_STOP AUTO_LOG NETWORK_STATE AUTO_INTERVAL RESOLVER LAST_RESOLVER
        nohup bash -c "$(declare -f valid_ip dns_check auto_check_loop); auto_check_loop" >/dev/null 2>&1 &
        echo $! > "$AUTO_PID"
        echo -e "${GREEN}[✓] Mode Otomatis aktif!${NC} Keepalive + cek DNS tiap ${AUTO_INTERVAL}s (hanya cek kalau jaringan UP)."
    else
        echo -e "${YELLOW}[!] Mode Otomatis sudah jalan.${NC}"
    fi
}

stop_auto() {
    if ! is_running "$AUTO_PID"; then
        echo -e "${YELLOW}[!] Mode Otomatis tidak jalan.${NC}"
    else
        touch "$AUTO_STOP"
        kill "$(cat "$AUTO_PID")" 2>/dev/null
        rm -f "$AUTO_PID" "$AUTO_STOP"
        echo -e "${GREEN}[✓] Mode Otomatis dihentikan.${NC}"
    fi
    stop_keepalive
}

status_auto() {
    echo -e "${CYAN}=== STATUS MODE OTOMATIS ===${NC}"
    if is_running "$AUTO_PID"; then
        echo -e "  Status      : ${GREEN}AKTIF${NC} (PID $(cat "$AUTO_PID"))"
        echo -e "  Resolver    : ${GREEN}${RESOLVER:-(belum set)}${NC}"
        echo -e "  Interval    : ${GREEN}${AUTO_INTERVAL}s${NC}"
    else
        echo -e "  Status      : ${RED}TIDAK AKTIF${NC}"
    fi
    echo -e "  Log         : ${CYAN}$AUTO_LOG${NC}"
    echo -e "\n  ${BLUE}-- Aktivitas terakhir --${NC}"
    tail -n 5 "$AUTO_LOG" 2>/dev/null | sed 's/^/  /'
    echo
}

# ---------- MENU ----------
menu_config() {
    echo -e "${CYAN}=== SETTING PINGBINTAR ===${NC}"
    echo -e "  Target ping sekarang: ${GREEN}${PING_TARGET:-(belum set — akan auto-deteksi gateway/1.1.1.1)}${NC}"
    local t
    read -rp "Target ping baru (IP/hostname, Enter = tetap): " t
    if [ -n "$t" ]; then
        echo "$t" > "$PING_TARGET_FILE"
        PING_TARGET="$t"
        echo -e "  ${GREEN}[✓] Target ping disimpan: $t${NC}"
    fi
    local iv
    read -rp "Interval ping (detik, 2-300) [$PING_INTERVAL]: " iv
    if [[ "$iv" =~ ^[0-9]+$ ]] && [ "$iv" -ge 2 ] && [ "$iv" -le 300 ]; then
        echo "$iv" > "$PING_INTERVAL_FILE"
        PING_INTERVAL="$iv"
        echo -e "  ${GREEN}[✓] Interval disimpan: ${iv}s${NC}"
    else
        echo -e "  ${YELLOW}[!] Interval tidak valid, tetap ${PING_INTERVAL}s.${NC}"
    fi
    echo
}

main_loop() {
    while true; do
        load_state
        banner
        show_network_info
        echo -e "-------------------------------------"
        echo "1. PILIH + PUSH RESOLVER → CEK DNS"
        echo "2. PINGBINTAR (Smart Ping Keepalive)"
        echo "3. Cek DNS sekarang"
        echo "4. Mode Otomatis (Keepalive + Auto-Cek)"
        echo "5. Atur Target Ping & Interval"
        echo "0. Keluar"
        echo "-------------------------------------"
        local menu
        read -rp "Pilih menu [1]: " menu
        menu=${menu:-1}

        case $menu in
            1) menu_push ;;
            2)
                echo -e "${CYAN}=== PINGBINTAR ===${NC}"
                echo "1. Mulai   2. Status   3. Stop"
                local k
                read -rp "Pilih [1]: " k; k=${k:-1}
                case $k in
                    1) start_keepalive ;;
                    2) status_keepalive ;;
                    3) stop_keepalive ;;
                    *) echo -e "${RED}Pilihan tidak valid!${NC}" ;;
                esac ;;
            3) dns_check "$RESOLVER"; echo ;;
            4)
                echo -e "${CYAN}=== MODE OTOMATIS ===${NC}"
                echo "1. Mulai   2. Status   3. Stop"
                local a
                read -rp "Pilih [1]: " a; a=${a:-1}
                case $a in
                    1) start_auto ;;
                    2) status_auto ;;
                    3) stop_auto ;;
                    *) echo -e "${RED}Pilihan tidak valid!${NC}" ;;
                esac ;;
            5) menu_config ;;
            0)
                touch "$KEEPALIVE_STOP" "$AUTO_STOP" 2>/dev/null
                echo "Sampai jumpa!"
                exit 0 ;;
            *) echo -e "${RED}Pilihan tidak valid!${NC}" ;;
        esac
        echo
    done
}

trap 'touch "$KEEPALIVE_STOP" "$AUTO_STOP" 2>/dev/null' EXIT

# V2 compat: jalankan cek sekali pakai dan exit
if [ -n "${1:-}" ]; then
    banner
    show_network_info
    echo
    dns_check "$1"
    exit $?
fi

main_loop
