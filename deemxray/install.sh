#!/bin/bash
# deemxray — Xray dnstt server installer (VPS-direct, no Cloudflare proxy)
# Deploys Xray vless-dnstt on UDP 53 + a VPS-direct DNS resolver on UDP 5353.
#
# Self-contained: uses the bundled xray-linux-amd64 binary in this package.
# Override config via env vars (see defaults below).
#
# Usage:
#   ./install.sh
#   VPS_IP=1.2.3.4 DOMAIN=ns-dop.cfvpn.net UUID=... ./install.sh
set -e

# ---- config (override via env) ----
VPS_IP="${VPS_IP:-85.209.231.166}"
DOMAIN="${DOMAIN:-ns-dop.cfvpn.net}"
NAMESERVER_HOST="${NAMESERVER_HOST:-dop.cfvpn.net}"
UUID="${UUID:-4aec5f7d-a9d3-46ab-a01c-6dbdd8ec14db}"
DNS_PORT="${DNS_PORT:-5353}"

HERE="$(cd "$(dirname "$0")" && pwd)"
XRAY_DEST=/usr/local/bin/xray
XRAY_CONF=/usr/local/etc/xray/config.json

# ---- release download base (auto-bootstrap missing files) ----
RELEASE_URL="https://github.com/bangbung2/dns-vless-lite/releases/download/deemxray"

fetch() {
  # fetch <filename> : download from release into $HERE if not already present.
  local f="$1"
  if [ -f "$HERE/$f" ]; then return 0; fi
  echo "[deemxray] $f not found locally, downloading from release..."
  local tmp="/tmp/deemxray-$$-$f"
  if command -v curl >/dev/null 2>&1; then
    curl -fL --retry 3 -o "$tmp" "$RELEASE_URL/$f"
  elif command -v wget >/dev/null 2>&1; then
    wget -O "$tmp" "$RELEASE_URL/$f"
  else
    echo "[deemxray] Neither curl nor wget available. Place $f in $HERE and re-run."
    exit 1
  fi
  mv "$tmp" "$HERE/$f"
  echo "[deemxray] $f downloaded."
}

echo "[deemxray] VPS_IP=$VPS_IP DOMAIN=$DOMAIN UUID=$UUID"

# ---- 0. bootstrap any missing package files from the release ----
fetch xray-config.json
fetch vps-dns.py

# ---- 1. locate / obtain Xray binary ----
# Priority: XRAY_BIN env > bundled binary > download from GitHub release.
XRAY_BIN="${XRAY_BIN:-}"
if [ -z "$XRAY_BIN" ]; then
  if [ -x "$HERE/xray-linux-amd64" ]; then
    XRAY_BIN="$HERE/xray-linux-amd64"
  elif [ -x "$HERE/xray" ]; then
    XRAY_BIN="$HERE/xray"
  else
    fetch xray-linux-amd64
    chmod 0755 "$HERE/xray-linux-amd64"
    XRAY_BIN="$HERE/xray-linux-amd64"
  fi
fi
if [ ! -x "$XRAY_BIN" ]; then
  echo "[deemxray] Xray binary not executable at $XRAY_BIN"
  exit 1
fi
install -m 0755 "$XRAY_BIN" "$XRAY_DEST"
echo "[deemxray] Xray binary installed: $XRAY_DEST ($("$XRAY_DEST" version 2>/dev/null | head -1))"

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
