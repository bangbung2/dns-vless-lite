#!/bin/bash
# deemxray — Xray dnstt server installer (VPS-direct, no Cloudflare proxy)
# Deploys Xray vless-dnstt on UDP 53 + a VPS-direct DNS resolver on UDP 5353.
#
# Usage:
#   XRAAY_BIN=/path/to/xray ./install.sh
#   VPS_IP=85.209.231.166 DOMAIN=ns-dop.cfvpn.net UUID=4aec5f7d-... ./install.sh
set -e

# ---- config (override via env) ----
VPS_IP="${VPS_IP:-85.209.231.166}"
DOMAIN="${DOMAIN:-ns-dop.cfvpn.net}"
NAMESERVER_HOST="${NAMESERVER_HOST:-dop.cfvpn.net}"
UUID="${UUID:-4aec5f7d-a9d3-46ab-a01c-6dbdd8ec14db}"
DNS_PORT="${DNS_PORT:-5353}"
XRAY_BIN="${XRAY_BIN:-/tmp/xray}"

HERE="$(cd "$(dirname "$0")" && pwd)"
XRAY_DEST=/usr/local/bin/xray
XRAY_CONF=/usr/local/etc/xray/config.json

echo "[deemxray] VPS_IP=$VPS_IP DOMAIN=$DOMAIN UUID=$UUID"

# ---- 1. install Xray binary ----
if [ ! -x "$XRAY_BIN" ]; then
  echo "[deemxray] Xray binary not found at $XRAY_BIN"
  echo "[deemxray] Copy the deemxray Xray binary there first, then re-run."
  exit 1
fi
install -m 0755 "$XRAY_BIN" "$XRAY_DEST"

# ---- 2. install Xray config ----
mkdir -p /usr/local/etc/xray
python3 - "$HERE/xray-config.json" "$DOMAIN" "$UUID" <<'PY'
import json, sys
path, domain, uuid = sys.argv[1:4]
c = json.load(open(path))
inb = c["inbounds"][0]
inb["settings"]["clients"][0]["id"] = uuid
inb["streamSettings"]["dnsttSettings"]["domain"] = domain
json.dump(c, open("/usr/local/etc/xray/config.json", "w"), indent=2)
PY
"$XRAY_DEST" run -c "$XRAY_CONF" -test && echo "[deemxray] Xray config valid"

# ---- 3. Xray systemd ----
cat > /etc/systemd/system/xray.service <<EOF
[Unit]
Description=Xray dnstt server (deemxray)
After=network.target

[Service]
ExecStart=$XRAY_DEST run -c $XRAY_CONF
Restart=always
RestartSec=2
LimitNOFILE=1048576

[Install]
WantedBy=multi-user.target
EOF
systemctl daemon-reload
systemctl enable xray.service
systemctl restart xray.service
sleep 1
systemctl is-active xray.service && echo "[deemxray] Xray active on UDP :53"

# ---- 4. VPS-direct DNS resolver ----
sed "s/VPS_IP = .*/VPS_IP = \"$VPS_IP\"/; s/LISTEN = (\"0.0.0.0\", 5353)/LISTEN = (\"0.0.0.0\", $DNS_PORT)/" \
  "$HERE/vps-dns.py" > /usr/local/bin/vps-dns.py
chmod 0755 /usr/local/bin/vps-dns.py

cat > /etc/systemd/system/vps-dns.service <<EOF
[Unit]
Description=cfvpn.net authoritative DNS (VPS-direct, deemxray)
After=network.target

[Service]
ExecStart=/usr/bin/python3 /usr/local/bin/vps-dns.py
Restart=always
RestartSec=2
LimitNOFILE=65536

[Install]
WantedBy=multi-user.target
EOF
systemctl daemon-reload
systemctl enable vps-dns.service
systemctl restart vps-dns.service
sleep 1
systemctl is-active vps-dns.service && echo "[deemxray] VPS DNS active on UDP :$DNS_PORT"

# ---- 5. client profile ----
PROFILE="dnstt://${UUID}@${NAMESERVER_HOST}:53?dns=${VPS_IP}%3A${DNS_PORT}&domain=${DOMAIN}&protocol=vless&qtype=TXT&transport=udp&utls=none#DNS-VLESS-Own-Server"
echo "------------------------------------------------------------"
echo "[deemxray] Client profile (import into your client):"
echo "$PROFILE"
echo "[deemxray] DNS resolver in profile points to VPS directly: ${VPS_IP}:${DNS_PORT}"
echo "------------------------------------------------------------"
echo "[deemxray] Done. Xray dnstt on UDP :53, VPS DNS on UDP :$DNS_PORT"
