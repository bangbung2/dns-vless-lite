#!/bin/bash
# Ubuntu/Debian installer. Downloads pinned prebuilt artifacts, not APK binaries.
set -euo pipefail
RELEASE_TAG=server-v0.2.0
REPO=bangbung2/dns-vless-lite
BASE="https://github.com/$REPO/releases/download/$RELEASE_TAG"
CONFIG=/etc/dns-vless-server/config.json
UNIT=/etc/systemd/system/dns-vless-server.service
BIN=/usr/local/bin/dns-vless-server
fail(){ echo "GAGAL: $*" >&2; exit 1; }
[[ ${EUID} == 0 ]] || fail 'Jalankan di VPS sebagai root.'
[[ -f /etc/os-release ]] || fail 'OS tidak dikenali.'
. /etc/os-release
case "${ID:-}" in ubuntu|debian) ;; *) fail 'Installer ini khusus Ubuntu/Debian dengan systemd.';;esac
[[ -d /run/systemd/system ]] || fail 'Jalankan pada VPS dengan systemd, bukan Termux/proot/container tanpa systemd.'
for cmd in curl python3 ip;do
 if ! command -v "$cmd" >/dev/null;then
  echo 'Memasang dependensi minimum...';apt-get update -qq;apt-get install -y -qq ca-certificates curl python3 iproute2;break
 fi
done
case $(uname -m) in x86_64) ARCH=amd64;;aarch64|arm64) ARCH=arm64;;*) fail 'Arsitektur server didukung: x86_64 atau ARM64.';;esac
umask 077
TMP=$(mktemp -d)
trap 'rm -rf "$TMP"' EXIT
ARTIFACT="dns-vless-server-linux-$ARCH"
for file in server-SHA256SUMS.txt "$ARTIFACT" dns-vless-server.service dns-vlessctl dns-vless-server-LICENSES.txt;do
 curl --proto '=https' --tlsv1.2 -fL --retry 2 "$BASE/$file" -o "$TMP/$file"
done
(
 cd "$TMP"
 for file in "$ARTIFACT" dns-vless-server.service dns-vlessctl dns-vless-server-LICENSES.txt;do
  LINE=$(awk -v f="$file" '$2==f {print; found=1} END {if(!found)exit 1}' server-SHA256SUMS.txt) || exit 1
  printf '%s\n' "$LINE" | sha256sum -c -
 done
) || fail 'Pemeriksaan checksum gagal; tidak menginstal.'
# Asset panel bersifat opsional pada rilis lama; lanjut tanpa panel bila tidak ada.
for file in dns-vless-panel.py dns-vless-panel.service;do
 curl --proto '=https' --tlsv1.2 -fL --retry 1 "$BASE/$file" -o "$TMP/$file" 2>/dev/null || rm -f "$TMP/$file"
done
chmod 700 "$TMP/$ARTIFACT"
[[ $("$TMP/$ARTIFACT" -version) == 'DNS VLESS Server 0.2.0' ]] || fail 'Versi binary tidak sesuai (harapkan 0.2.0).'
if [[ -e "$BIN" ]] && [[ $("$BIN" -version 2>/dev/null || true) != DNS\ VLESS\ Server* ]];then fail 'Path binary sudah dipakai program lain.';fi
if id dns-vless >/dev/null 2>&1;then
 [[ -f "$CONFIG" && -f "$UNIT" ]] || fail 'User dns-vless sudah ada tetapi bukan instalasi yang dikenali.'
 [[ $(id -u dns-vless) -lt 1000 ]] || fail 'User dns-vless bukan system user.'
 [[ -z $(getent group dns-vless | cut -d: -f4) ]] || fail 'Group dns-vless memiliki anggota tambahan; periksa izin sebelum update.'
fi
LOCAL_IP=$(ip -4 route get 1.1.1.1 2>/dev/null | awk '{for(i=1;i<=NF;i++)if($i=="src"){print $(i+1);exit}}')
[[ -n "$LOCAL_IP" ]] || fail 'IP antarmuka tidak ditemukan. Periksa jaringan VPS.'
if [[ -f "$CONFIG" ]];then
 "$TMP/$ARTIFACT" -config "$CONFIG" -check
 mapfile -t META < <(python3 - "$CONFIG" <<'PY'
import json,sys
c=json.load(open(sys.argv[1]));print(c['domain']);print(c['nameserver']);print(c.get('listen','0.0.0.0:53').split(':')[0])
PY
 )
 TUNNEL=${META[0]};NAMESERVER=${META[1]};LISTEN_IP=${META[2]}
 cp "$CONFIG" "$TMP/config.json"
 python3 - "$TMP/config.json" "$LISTEN_IP" <<'PY'
import json,sys
path,ip=sys.argv[1:]
c=json.load(open(path))
if not c.get('altListen'):c['altListen']=ip+':5300'
with open(path,'w') as f:json.dump(c,f,indent=2);f.write('\n')
PY
 echo 'Akun dan konfigurasi lama dipertahankan.'
else
 printf '\nDomain yang DNS-nya Anda kuasai (contoh: contoh.com): '
 IFS= read -r DOMAIN
 DOMAIN=$(printf '%s' "$DOMAIN" | tr '[:upper:]' '[:lower:]' | sed 's/\.$//')
 TUNNEL="dnstt.$DOMAIN";NAMESERVER="dns.$DOMAIN";LISTEN_IP=${DNS_VLESS_LISTEN_IP:-$LOCAL_IP}
 python3 - "$TMP/config.json" "$TUNNEL" "$NAMESERVER" "$LISTEN_IP" <<'PY'
import json,sys,uuid
path,domain,ns,ip=sys.argv[1:]
c={'listen':ip+':53','altListen':ip+':5300','domain':domain,'nameserver':ns,'uuid':str(uuid.uuid4()),'maxUDP':1232,'window':8192,'maxSessions':16,'maxStreams':256,'workers':16,'maxQPS':20000}
with open(path,'w') as f:json.dump(c,f,indent=2);f.write('\n')
PY
 "$TMP/$ARTIFACT" -config "$TMP/config.json" -check
fi
PUBLIC_DEFAULT=$(python3 - "$LOCAL_IP" <<'PY'
import ipaddress,sys
try:
 a=ipaddress.IPv4Address(sys.argv[1]);print(a if a.is_global and not a.is_multicast and not a.is_reserved else '')
except ValueError:print('')
PY
)
printf 'IPv4 publik VPS untuk record A [%s]: ' "${PUBLIC_DEFAULT:-wajib diisi}"
IFS= read -r PUBLIC_IP
PUBLIC_IP=${PUBLIC_IP:-$PUBLIC_DEFAULT}
python3 - "$PUBLIC_IP" <<'PY' || fail 'IPv4 publik tidak valid.'
import ipaddress,sys
try:a=ipaddress.IPv4Address(sys.argv[1]);assert a.is_global and not a.is_multicast and not a.is_reserved
except Exception:sys.exit(1)
PY
if ! systemctl is-active --quiet dns-vless-server.service;then
 python3 - "$LISTEN_IP" <<'PY' || fail 'Port 53/5300 pada IP pilihan sedang dipakai. Tidak mematikan DNS/resolved yang ada. Periksa: ss -luntp | grep -E ":53 |:5300 "'
import socket,sys
ip=sys.argv[1]
ok=True
for port in (53,5300):
 u=socket.socket(socket.AF_INET,socket.SOCK_DGRAM);t=socket.socket(socket.AF_INET,socket.SOCK_STREAM)
 try:u.bind((ip,port));t.bind((ip,port))
 except OSError:ok=False
 finally:u.close();t.close()
sys.exit(0 if ok else 1)
PY
fi
if ! id dns-vless >/dev/null 2>&1;then useradd --system --user-group --no-create-home --shell /usr/sbin/nologin dns-vless;fi
install -d -o root -g dns-vless -m 750 /etc/dns-vless-server
install -d -o root -g root -m 755 /usr/share/doc/dns-vless-server
if [[ -f "$CONFIG" ]];then install -o root -g root -m 600 "$CONFIG" "${CONFIG}.backup.$(date +%Y%m%d%H%M%S)";fi
if [[ -f "$BIN" ]];then cp -p "$BIN" "$TMP/previous-bin";fi
if [[ -f "$UNIT" ]];then cp -p "$UNIT" "$TMP/previous-unit";fi
install -o root -g dns-vless -m 640 "$TMP/config.json" "$CONFIG"
# Write a new inode and atomically rename: safe even while old executable runs.
install -o root -g root -m 755 "$TMP/$ARTIFACT" "${BIN}.new"
mv -f "${BIN}.new" "$BIN"
install -o root -g root -m 755 "$TMP/dns-vlessctl" /usr/local/bin/dns-vlessctl
install -o root -g root -m 644 "$TMP/dns-vless-server.service" "$UNIT"
install -o root -g root -m 644 "$TMP/dns-vless-server-LICENSES.txt" /usr/share/doc/dns-vless-server/LICENSES.txt
# ---- Panel web publik di 0.0.0.0:8080, dilindungi HTTP Basic auth ----
PANEL_FIRST_PASS=""
if [[ -f "$TMP/dns-vless-panel.py" && -f "$TMP/dns-vless-panel.service" ]];then
 install -d -m 700 /etc/dns-vless-panel
 install -m 755 "$TMP/dns-vless-panel.py" /usr/local/bin/dns-vless-panel.py
 install -m 644 "$TMP/dns-vless-panel.service" /etc/systemd/system/dns-vless-panel.service
 if [[ ! -f /etc/dns-vless-panel/htpasswd ]];then
  PANEL_FIRST_PASS=$(python3 -c 'import secrets;print(secrets.token_urlsafe(18))')
  PANEL_HASH=$(python3 -c 'import hashlib,sys;print(hashlib.sha256(sys.argv[1].encode()).hexdigest())' "$PANEL_FIRST_PASS")
  printf 'admin:%s\n' "$PANEL_HASH" > /etc/dns-vless-panel/htpasswd
  chmod 600 /etc/dns-vless-panel/htpasswd
 fi
fi
systemctl daemon-reload
systemctl enable dns-vless-server.service
if [[ -f /etc/systemd/system/dns-vless-panel.service ]];then systemctl enable dns-vless-panel.service;fi
rollback(){
 if [[ -f "$TMP/previous-bin" ]];then install -m 755 "$TMP/previous-bin" "${BIN}.new";mv -f "${BIN}.new" "$BIN";fi
 if [[ -f "$TMP/previous-unit" ]];then install -m 644 "$TMP/previous-unit" "$UNIT";systemctl daemon-reload;fi
 if [[ -f "$TMP/previous-bin" ]];then systemctl restart dns-vless-server.service || true;fi
}
if ! systemctl restart dns-vless-server.service;then rollback;fail 'Service gagal. Lihat: journalctl -u dns-vless-server -n 40 --no-pager';fi
sleep 1
if ! systemctl is-active --quiet dns-vless-server.service;then rollback;fail 'Service tidak aktif. Lihat journalctl; layanan DNS lain tidak diubah.';fi
if [[ -f /etc/systemd/system/dns-vless-panel.service ]];then systemctl restart dns-vless-panel.service;fi
if command -v ufw >/dev/null && ufw status 2>/dev/null | grep -q '^Status: active';then
 printf 'UFW aktif. Tambahkan izin UDP+TCP port 53 dan 5300 (tanpa mengubah SSH)? [Y/n]: '
 IFS= read -r ALLOW
 case "$ALLOW" in n|N|no|NO) echo 'Buka port 53/5300 sendiri sebelum menguji.';;*) ufw allow 53/udp comment 'DNS VLESS tunnel';ufw allow 53/tcp comment 'DNS VLESS TCP fallback';ufw allow 5300/udp comment 'DNS VLESS alias';ufw allow 5300/tcp comment 'DNS VLESS alias TCP';ufw allow 80/tcp comment 'DNS VLESS panel Basic auth' ; ufw allow 8080/tcp comment 'DNS VLESS panel Basic auth';;esac
fi
"$BIN" -config "$CONFIG" -profile -qtype TXT > /root/dns-vless-profile.txt
chmod 600 /root/dns-vless-profile.txt
printf '\nSERVER AKTIF. Atur dua record DNS berikut pada domain Anda:\n'
printf 'A   %s   -> %s   (DNS only, jangan diproxy)\n' "$NAMESERVER" "$PUBLIC_IP"
printf 'NS  %s   -> %s\n' "$TUNNEL" "$NAMESERVER"
printf '\nBuka UDP 53 dan TCP 53 juga pada firewall provider/VPS. SSH tidak diubah.\n'
printf 'Jangan pasang AAAA pada host nameserver ini; server sekarang IPv4.\n'
printf 'Profil privat: /root/dns-vless-profile.txt\nLihat profil: dns-vlessctl profile TXT\nStatus: dns-vlessctl status\n'
printf 'Pakai APK Mode 2. Tuning: dns-vlessctl tune balanced atau tune fast (tidak menjamin 30 Mbps).\n'
if [[ -n "$PANEL_FIRST_PASS" ]];then
 printf '\nPANEL WEB PUBLIK: http://%s/ dan http://%s:8080  user admin, password pertama: %s\n' "${PUBLIC_IP:-<IP-VPS>}" "${PUBLIC_IP:-<IP-VPS>}" "$PANEL_FIRST_PASS"
 printf 'Koneksi belum TLS; jangan pakai password ini di layanan lain. Ganti: dns-vlessctl panel-passwd\n'
 printf 'Status panel: dns-vlessctl panel | profil akun: dns-vlessctl profile TXT tamu-1\n'
fi
