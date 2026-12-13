#!/bin/sh
set -eu
ROOT=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
DEST=${1:-"$ROOT/server-artifacts"}
mkdir -p "$DEST"
DEST=$(CDPATH= cd -- "$DEST" && pwd)
cd "$ROOT/core"
go vet ./...
go test -race -timeout 120s ./...
CGO_ENABLED=0 GOOS=linux GOARCH=amd64 go build -trimpath -ldflags='-s -w' -o "$DEST/dns-vless-server-linux-amd64" ./cmd/dnsvless-server
CGO_ENABLED=0 GOOS=linux GOARCH=arm64 go build -trimpath -ldflags='-s -w' -o "$DEST/dns-vless-server-linux-arm64" ./cmd/dnsvless-server
cp "$ROOT/server/install.sh" "$DEST/install-dns-vless-server.sh"
cp "$ROOT/server/dns-vlessctl" "$DEST/dns-vlessctl"
cp "$ROOT/server/dns-vless-server.service" "$DEST/dns-vless-server.service"
cp "$ROOT/server/dns-vless-panel.py" "$DEST/dns-vless-panel.py"
cp "$ROOT/server/dns-vless-panel.service" "$DEST/dns-vless-panel.service"
cp "$ROOT/server/README.md" "$DEST/README-server.md"
python3 - "$ROOT" "$DEST" <<'PY'
from pathlib import Path
import hashlib,sys
root,dest=map(Path,sys.argv[1:])
files=[root/'LICENSE',root/'core/licenses/DNSTT-CC0.txt',*sorted((root/'android/app/src/main/assets/licenses/go-dependencies').glob('*.txt'))]
(dest/'dns-vless-server-LICENSES.txt').write_text('\n\n'.join(str(p.relative_to(root))+'\n'+'='*60+'\n'+p.read_text() for p in files))
assets=[p for p in sorted(dest.iterdir()) if p.is_file() and p.name!='server-SHA256SUMS.txt']
(dest/'server-SHA256SUMS.txt').write_text(''.join(hashlib.sha256(p.read_bytes()).hexdigest()+'  '+p.name+'\n' for p in assets))
print('Server artifacts:',dest)
PY
