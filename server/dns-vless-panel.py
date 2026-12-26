#!/usr/bin/env python3
# DNS VLESS Lite — panel web tanpa JavaScript wajib.
# HTTP Basic auth; bisa membuka beberapa listener (default 80 dan 8080).
import base64
import copy
import grp
import hashlib
import hmac
import html
import json
import os
import re
import subprocess
import sys
import threading
import time
import uuid
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import parse_qs, parse_qsl, urlencode, urlparse

CONFIG = os.environ.get("VLESS_CONFIG", "/etc/dns-vless-server/config.json")
BIN = os.environ.get("VLESS_BIN", "/usr/local/bin/dns-vless-server")
SERVICE = os.environ.get("VLESS_SERVICE", "dns-vless-server.service")
HTPASSWD = os.environ.get("VLESS_PANEL_PASSWD", "/etc/dns-vless-panel/htpasswd")
LISTEN = os.environ.get("VLESS_PANEL_LISTEN", "0.0.0.0:80,0.0.0.0:8080")
PANEL_VERSION = "panel/1.2.0"

# Generated from core/dns/qtype.go by `go run ./cmd/qtypegen shell`.
# Only carrier-capable types are offered; core/dns/table_test.go fails on drift.
Q_TYPES = [
    "NS", "MD", "MF", "CNAME", "MB", "MG", "MR", "NULL", "WKS", "PTR", "HINFO", "MX",
    "TXT", "AFSDB", "X25", "ISDN", "RT", "NSAP", "NSAP-PTR", "SIG", "KEY", "GPOS", "EID",
    "NIMLOC", "SRV", "ATMA", "KX", "CERT", "DNAME", "SINK", "DS", "SSHFP", "IPSECKEY",
    "RRSIG", "DNSKEY", "DHCID", "TLSA", "SMIMEA", "HIP", "NINFO", "RKEY", "CDS", "CDNSKEY",
    "OPENPGPKEY", "ZONEMD", "SVCB", "HTTPS", "DSYNC", "HHIT", "BRID", "UNECE", "ISO",
    "SPF", "UINFO", "UID", "GID", "UNSPEC", "NID", "L32", "L64", "LP", "URI", "CAA", "AVC",
    "DOA", "AMTRELAY", "RESINFO", "WALLET", "CLA", "IPN", "TA", "DLV",
]
DNS_LABEL = re.compile(r"^[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?$")
ACCOUNT_NAME = re.compile(r"^[a-z0-9][a-z0-9_-]{0,31}$")
UUID_RE = re.compile(r"^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$")
AUTH_LOCK = threading.Lock()
AUTH_FAILS = {}


def sh(args, timeout=10):
    try:
        p = subprocess.run(args, capture_output=True, text=True, timeout=timeout)
        return p.returncode, p.stdout.strip(), p.stderr.strip()
    except Exception as e:
        return 1, "", str(e)


def read_config():
    with open(CONFIG, "r", encoding="utf-8") as f:
        return json.load(f)


def esc(value):
    return html.escape(str(value if value is not None else ""), quote=True)


def mask_uuid(u):
    if isinstance(u, str) and len(u) >= 8:
        return u[:8] + "…(" + str(len(u)) + " chars)"
    return "(tidak ada)"


def valid_name(name):
    if not name or len(name) > 253 or "." not in name:
        return False
    return all(DNS_LABEL.match(label) for label in name.rstrip(".").split("."))


def account_list(c):
    rows = [{"name": "utama", "uuid": mask_uuid(c.get("uuid", "")), "primary": True}]
    for a in c.get("accounts") or []:
        rows.append({"name": a.get("name", ""), "uuid": mask_uuid(a.get("uuid", "")), "primary": False})
    return rows


def validate_domain_save(data, previous):
    cleaned = dict(previous)
    domain = str(data.get("domain", previous.get("domain", ""))).strip().lower().rstrip(".")
    nameserver = str(data.get("nameserver", previous.get("nameserver", ""))).strip().lower().rstrip(".")
    if not valid_name(domain):
        return None, "domain tunnel tidak valid (mis. dnstt.contoh.com)"
    if not valid_name(nameserver):
        return None, "nameserver tidak valid (mis. ns.contoh.com)"
    if nameserver == domain or domain.endswith("." + nameserver):
        return None, "nameserver harus di luar subdomain tunnel"
    cleaned["domain"] = domain
    cleaned["nameserver"] = nameserver
    return cleaned, None


def validate_account(name, account_uuid, previous, exclude_name=None):
    name = name.strip().lower()
    account_uuid = account_uuid.strip().lower()
    if not ACCOUNT_NAME.match(name):
        return None, "nama akun 1–32 karakter: huruf kecil, angka, - atau _"
    if name == "utama":
        return None, "nama utama dipakai akun bawaan"
    if account_uuid and not UUID_RE.match(account_uuid):
        return None, "UUID tidak valid; kosongkan untuk dibuat otomatis"
    existing_names = {"utama"}
    existing_uuids = {str(previous.get("uuid", "")).lower()}
    for a in previous.get("accounts") or []:
        if a.get("name", "").lower() != exclude_name:
            existing_names.add(a.get("name", "").lower())
            existing_uuids.add(str(a.get("uuid", "")).lower())
    if name in existing_names:
        return None, "nama akun sudah dipakai"
    if account_uuid and account_uuid in existing_uuids:
        return None, "UUID sudah dipakai akun lain"
    return {"name": name, "uuid": account_uuid or str(uuid.uuid4())}, None


def backup_config():
    ts = time.strftime("%Y%m%d%H%M%S")
    dest = CONFIG + ".panel-backup." + ts
    with open(CONFIG, "rb") as src, open(dest, "wb") as dst:
        dst.write(src.read())
    os.chmod(dest, 0o640)
    return dest


def binary_check(path):
    rc, out, err = sh([BIN, "-config", path, "-check"], timeout=8)
    return rc == 0, (out + "\n" + err).strip()


def write_config(c):
    staged = CONFIG + ".stage"
    with open(staged, "w", encoding="utf-8") as f:
        json.dump(c, f, indent=2)
        f.write("\n")
    return staged


def replace_config(staged, backup):
    ok, detail = binary_check(staged)
    if not ok:
        os.replace(backup, CONFIG)
        os.unlink(staged)
        return False, "binary menolak config: " + detail
    os.replace(staged, CONFIG)
    os.chmod(CONFIG, 0o640)
    try:
        os.chown(CONFIG, 0, grp.getgrnam("dns-vless").gr_gid)
    except KeyError:
        pass
    return True, detail


def restart_service():
    rc, out, err = sh(["systemctl", "restart", SERVICE], timeout=15)
    ok, _, _ = sh(["systemctl", "is-active", SERVICE], timeout=5)
    return rc == 0 and ok == 0, (out + err).strip()


def save_domain(data):
    previous = read_config()
    cleaned, err = validate_domain_save(data, previous)
    if err:
        return {"ok": False, "error": err}, 400
    backup = backup_config()
    staged = write_config(cleaned)
    ok, detail = replace_config(staged, backup)
    if not ok:
        return {"ok": False, "error": detail}, 400
    restart_ok, detail = restart_service()
    if not restart_ok:
        os.replace(backup, CONFIG)
        return {"ok": False, "error": "restart gagal; config lama dipulihkan", "detail": detail}, 502
    return {"ok": True, "backup": backup, "check": detail, "state": service_state()}, 200


def apply_account_change(mutator, rollback_message):
    try:
        previous = read_config()
    except OSError as e:
        return {"ok": False, "error": str(e)}, 500
    backup = backup_config()
    c = copy.deepcopy(previous)
    message = mutator(c)
    if message:
        return {"ok": False, "error": message}, 400
    staged = write_config(c)
    ok, detail = replace_config(staged, backup)
    if not ok:
        return {"ok": False, "error": detail}, 400
    restart_ok, restart_detail = restart_service()
    if not restart_ok:
        os.replace(backup, CONFIG)
        return {"ok": False, "error": rollback_message, "detail": restart_detail}, 502
    return {"ok": True, "backup": backup, "check": detail, "state": service_state()}, 200


def add_account(name, account_uuid):
    def mutate(c):
        item, error = validate_account(name, account_uuid, c)
        if error:
            return error
        c.setdefault("accounts", []).append(item)
        return None
    return apply_account_change(mutate, "restart gagal; akun lama dipulihkan")


def rotate_account(name):
    def mutate(c):
        if name == "utama":
            c["uuid"] = str(uuid.uuid4())
            return None
        for item in c.get("accounts") or []:
            if item.get("name", "").lower() == name:
                item["uuid"] = str(uuid.uuid4())
                return None
        return "akun tidak ditemukan"
    return apply_account_change(mutate, "restart gagal; UUID lama dipulihkan")


def remove_account(name):
    if name == "utama":
        return {"ok": False, "error": "akun utama tidak boleh dihapus"}, 400
    def mutate(c):
        before = len(c.get("accounts") or [])
        c["accounts"] = [a for a in c.get("accounts") or [] if a.get("name", "").lower() != name]
        if len(c["accounts"]) == before:
            return "akun tidak ditemukan"
        return None
    return apply_account_change(mutate, "restart gagal; daftar akun lama dipulihkan")


def service_state():
    rc, out, _ = sh(["systemctl", "show", SERVICE,
                     "-p", "ActiveState,SubState,UnitFileState,MainPID,MemoryCurrent,NRestarts,ActiveEnterTimestamp"])
    data = {}
    if rc == 0:
        for line in out.splitlines():
            if "=" in line:
                k, v = line.split("=", 1)
                data[k] = v
    rc2, ver, _ = sh([BIN, "-version"], timeout=5)
    data["version"] = ver if rc2 == 0 else "tidak terbaca"
    data["panel"] = PANEL_VERSION
    data["listener"] = LISTEN
    return data


def make_profile(qtype, account="utama"):
    q = qtype.upper()
    if q not in Q_TYPES:
        return None, "qtype tidak didukung"
    args = [BIN, "-config", CONFIG, "-profile", "-qtype", q]
    if account and account != "utama":
        args += ["-account", account]
    rc, out, err = sh(args, timeout=8)
    if rc != 0:
        return None, (err or out or "gagal membuat profil").strip()
    return out.strip(), None


def recent_logs(n=40):
    _, out, _ = sh(["journalctl", "-u", SERVICE, "-n", str(n), "--no-pager", "-o", "cat"], timeout=8)
    return out or "(kosong)"


CSS = """
:root{--bg:#0b0d13;--panel:#12151f;--line:#232838;--txt:#d7dce8;--muted:#8590a6;--accent:#f59e0b;--ok:#10b981;--bad:#ef4444}
*{box-sizing:border-box}body{margin:0;background:var(--bg);color:var(--txt);font:14px/1.5 system-ui,'Segoe UI',sans-serif}
header{padding:14px 20px;border-bottom:1px solid var(--line)}main{max-width:1000px;margin:18px auto;padding:0 16px;display:grid;gap:14px}
.card{background:var(--panel);border:1px solid var(--line);border-radius:10px;padding:16px}
h1{font-size:17px;margin:0}h2{font-size:14px;margin:0 0 10px;color:var(--accent)}
label{display:block;font-size:12px;color:var(--muted);margin:8px 0 4px}
input,select{width:100%;background:#0d1018;border:1px solid var(--line);color:var(--txt);border-radius:7px;padding:8px;font:13px monospace}
button,input[type=submit]{background:var(--accent);color:#111;border:0;border-radius:7px;padding:8px 12px;font-weight:600;cursor:pointer;margin:8px 6px 0 0}
.sec{background:#1d2333;color:var(--txt);border:1px solid var(--line)}.danger{background:#3b1d22;color:#fca5a5;border:1px solid #5b2730}
.ok{color:var(--ok)}.bad{color:var(--bad)}pre{background:#07090f;border:1px solid var(--line);border-radius:8px;padding:10px;overflow:auto;white-space:pre-wrap;font-size:12px}
table{width:100%;border-collapse:collapse;font-size:12px}td,th{padding:6px 8px;border-bottom:1px solid var(--line);text-align:left;vertical-align:middle}
form{display:inline} .small{font-size:12px;color:var(--muted)} a{color:var(--accent)}
"""


class Handler(BaseHTTPRequestHandler):
    server_version = "DNSVLESSLitePanel/1.2"

    def log_message(self, fmt, *args):
        sys.stderr.write("[panel] %s - %s\n" % (self.address_string(), fmt % args))

    def authorized(self):
        ip = self.client_address[0]
        now = time.time()
        with AUTH_LOCK:
            first, count = AUTH_FAILS.get(ip, (0, 0))
            if first and now - first < 900 and count >= 5:
                return False
        header = self.headers.get("Authorization", "")
        if not header.startswith("Basic "):
            self.fail_auth(ip, now)
            return False
        try:
            decoded = base64.b64decode(header[6:]).decode("utf-8")
            user, _, passwd = decoded.partition(":")
        except Exception:
            self.fail_auth(ip, now)
            return False
        try:
            with open(HTPASSWD, "r", encoding="utf-8") as f:
                for line in f:
                    line = line.strip()
                    if not line or line.startswith("#"):
                        continue
                    stored_user, _, stored_hash = line.partition(":")
                    if hmac.compare_digest(user, stored_user):
                        candidate = hashlib.sha256(passwd.encode("utf-8")).hexdigest()
                        if hmac.compare_digest(candidate, stored_hash.strip()):
                            with AUTH_LOCK:
                                AUTH_FAILS.pop(ip, None)
                            return True
        except OSError:
            pass
        self.fail_auth(ip, now)
        return False

    def fail_auth(self, ip, now):
        with AUTH_LOCK:
            _, count = AUTH_FAILS.get(ip, (0, 0))
            AUTH_FAILS[ip] = (now, count + 1)

    def deny(self):
        body = "<h1>401 Unauthorized</h1><p>Username <code>admin</code> dan Basic auth dibutuhkan.</p>"
        self.send_response(401)
        self.send_header("Content-Type", "text/html; charset=utf-8")
        self.send_header("WWW-Authenticate", 'Basic realm="dns-vless-panel", charset="UTF-8"')
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body.encode())

    def send_html(self, text, status=200):
        body = text.encode("utf-8")
        self.send_response(status)
        self.send_header("Content-Type", "text/html; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def send_json(self, obj, status=200):
        body = json.dumps(obj, ensure_ascii=False, indent=2).encode("utf-8")
        self.send_response(status)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def read_json(self):
        length = int(self.headers.get("Content-Length") or 0)
        if length <= 0 or length > 65536:
            return {}
        try:
            return json.loads(self.rfile.read(length).decode("utf-8"))
        except Exception:
            return {}

    def read_body(self):
        length = int(self.headers.get("Content-Length") or 0)
        if length <= 0:
            return {}
        raw = self.rfile.read(length).decode("utf-8")
        try:
            data = json.loads(raw)
            return data if isinstance(data, dict) else {}
        except Exception:
            return {k: v[0] for k, v in parse_qs(raw, keep_blank_values=True).items()}

    def redirect(self, message, ok=True):
        query = urlencode({"msg": message, "ok": "1" if ok else "0"})
        self.send_response(303)
        self.send_header("Location", "/?" + query)
        self.send_header("Content-Length", "0")
        self.end_headers()

    def do_GET(self):
        if not self.authorized():
            return self.deny()
        parsed = urlparse(self.path)
        path = parsed.path
        qs = dict(parse_qsl(parsed.query))
        if path == "/":
            return self.dashboard(qs.get("msg", ""), qs.get("ok", "1") == "1")
        if path == "/profile":
            return self.profile_page(qs.get("name", "utama"), qs.get("qtype", "TXT"))
        if path == "/api/status":
            return self.send_json(service_state())
        if path == "/api/config":
            c = read_config()
            payload = dict(c)
            payload["uuid"] = mask_uuid(payload.get("uuid", ""))
            payload["accounts"] = account_list(c)
            return self.send_json(payload)
        if path == "/api/accounts":
            c = read_config()
            return self.send_json({"accounts": account_list(c), "count": len(account_list(c))})
        if path == "/api/profile":
            text, err = make_profile(qs.get("qtype", "TXT"), qs.get("account", "utama"))
            if err:
                return self.send_json({"error": err}, 502)
            return self.send_json({"account": qs.get("account", "utama"), "qtype": qs.get("qtype", "TXT"), "profile": text})
        if path == "/api/logs":
            return self.send_json({"logs": recent_logs()})
        if path == "/favicon.ico":
            self.send_response(404)
            self.send_header("Content-Length", "0")
            self.end_headers()
            return
        return self.send_json({"error": "not found"}, 404)

    def do_POST(self):
        if not self.authorized():
            return self.deny()
        path = urlparse(self.path).path
        data = self.read_body()

        if path in ("/domain", "/api/config"):
            result, status = save_domain(data)
            if path == "/domain":
                return self.redirect(result.get("error") or "Domain & NS tersimpan; service di-restart.", result.get("ok", False))
            return self.send_json(result, status)

        if path in ("/accounts/add", "/api/accounts/add"):
            result, status = add_account(data.get("name") or data.get("newName", ""), data.get("uuid", ""))
            if path == "/accounts/add":
                return self.redirect(result.get("error") or "Akun ditambahkan.", result.get("ok", False))
            return self.send_json(result, status)

        if path in ("/accounts/rotate", "/api/accounts/rotate"):
            result, status = rotate_account(data.get("name", "utama"))
            if path == "/accounts/rotate":
                return self.redirect(result.get("error") or "UUID akun diganti.", result.get("ok", False))
            return self.send_json(result, status)

        if path in ("/accounts/remove", "/api/accounts/remove"):
            result, status = remove_account(data.get("name", ""))
            if path == "/accounts/remove":
                return self.redirect(result.get("error") or "Akun dihapus.", result.get("ok", False))
            return self.send_json(result, status)

        if path in ("/restart", "/api/restart"):
            ok, detail = restart_service()
            if path == "/restart":
                return self.redirect("Service restarted." if ok else "Restart gagal: " + detail, ok)
            return self.send_json({"ok": ok, "detail": detail, "state": service_state()}, 200 if ok else 502)

        return self.send_json({"error": "not found"}, 404)

    def dashboard(self, message="", ok=True):
        c = read_config()
        s = service_state()
        rows = [("State", s.get("ActiveState")), ("SubState", s.get("SubState")), ("Unit", s.get("UnitFileState")),
                ("PID", s.get("MainPID")), ("Restart", s.get("NRestarts")), ("Memory", s.get("MemoryCurrent")),
                ("Versi server", s.get("version")), ("Versi panel", s.get("panel"))]
        status_rows = "".join(f"<tr><td>{esc(k)}</td><td>{esc(v)}</td></tr>" for k, v in rows)
        flash = f'<p class="{"ok" if ok else "bad"}">{esc(message)}</p>' if message else ""

        account_rows = []
        for a in account_list(c):
            profile_options = "".join(f'<option value="{q}">{q}</option>' for q in Q_TYPES)
            actions = f"""
<form method="get" action="/profile">
  <input type="hidden" name="name" value="{esc(a['name'])}">
  <select name="qtype" aria-label="qtype">{profile_options}</select>
  <button type="submit">Profil</button>
</form>
<form method="post" action="/accounts/rotate">
  <input type="hidden" name="name" value="{esc(a['name'])}">
  <button class="sec" type="submit">Rotasi UUID</button>
</form>"""
            if not a["primary"]:
                actions += f"""
<form method="post" action="/accounts/remove" onsubmit="return confirm('Hapus akun {esc(a['name'])}?')">
  <input type="hidden" name="name" value="{esc(a['name'])}">
  <button class="danger" type="submit">Hapus</button>
</form>"""
            account_rows.append(
                f"<tr><td>{esc(a['name'] + (' (utama)' if a['primary'] else ''))}</td>"
                f"<td>{esc(a['uuid'])}</td><td>{actions}</td></tr>")

        html_doc = f"""<!doctype html><html lang="id"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1"><title>DNS VLESS Panel</title><style>{CSS}</style></head><body>
<header><h1>DNS VLESS Lite — Panel Akun</h1><div class="small">{esc(s.get('version',''))} · {esc(s.get('panel',''))} · {esc(s.get('listener',''))}</div></header>
<main>
 {flash}
 <section class="card"><h2>Status Layanan</h2><table>{status_rows}</table>
 <form method="post" action="/restart"><button type="submit">Restart service</button></form></section>

 <section class="card"><h2>Domain & Nameserver DNS</h2>
  <form method="post" action="/domain">
   <label>Domain tunnel (dnstt)</label><input name="domain" value="{esc(c.get('domain',''))}">
   <label>Nameserver (NS record)</label><input name="nameserver" value="{esc(c.get('nameserver',''))}">
   <button type="submit">Simpan domain & NS</button>
  </form>
  <p class="small">Alamat IP listen/port dikelola binary dan tidak diubah di panel ini.</p>
 </section>

 <section class="card"><h2>Daftar Akun User (UUID)</h2>
  <table><thead><tr><th>Akun</th><th>UUID</th><th>Aksi</th></tr></thead><tbody>{''.join(account_rows)}</tbody></table>
  <h2>Tambah akun</h2>
  <form method="post" action="/accounts/add">
   <label>Nama akun (mis. tamu-1)</label><input name="newName" placeholder="tamu-1">
   <label>UUID (kosongkan untuk dibuat otomatis)</label><input name="uuid" placeholder="kosong = acak otomatis">
   <button type="submit">Simpan akun baru</button>
  </form>
  <p class="small">Akun utama memakai field <code>uuid</code>. Akun tambahan disimpan di <code>accounts</code> dan langsung diterima setelah service restart.</p>
 </section>

 <section class="card"><h2>Log Terakhir</h2><pre>{esc(recent_logs())}</pre></section>
 <p class="small">HTTP Basic auth belum TLS. Ganti password dengan <code>sudo dns-vlessctl panel-passwd</code>. Lima kegagalan login diblokir 15 menit.</p>
</main></body></html>"""
        self.send_html(html_doc)

    def profile_page(self, name, qtype):
        text, err = make_profile(qtype, name)
        body = err if err else text
        choices = "".join(f'<option value="{q}"{" selected" if q == qtype.upper() else ""}>{q}</option>' for q in Q_TYPES)
        doc = f"""<!doctype html><html lang="id"><head><meta charset="utf-8"><title>Profil {esc(name)}</title><style>{CSS}</style></head><body>
<main><section class="card"><h2>Profil akun {esc(name)} — {esc(qtype.upper())}</h2>
<form method="get" action="/profile"><input type="hidden" name="name" value="{esc(name)}">
<label>QTYPE</label><select name="qtype">{choices}</select><button type="submit">Buat ulang</button></form>
<pre>{esc(body)}</pre><p><a href="/">← Kembali ke panel</a></p>
<p class="small">Jangan tempel profil ke grup publik; UUID adalah kredensial.</p></section></main></body></html>"""
        self.send_html(doc, 502 if err else 200)


def main():
    pairs = [item.strip() for item in LISTEN.split(",") if item.strip()]
    servers = []
    for item in pairs:
        host, _, port = item.rpartition(":")
        try:
            port = int(port)
        except ValueError:
            print("LISTEN tidak valid:", item, file=sys.stderr)
            sys.exit(2)
        if not os.path.exists(HTPASSWD):
            print("File kredensial panel tidak ada:", HTPASSWD, file=sys.stderr)
            sys.exit(2)
        server = ThreadingHTTPServer((host, port), Handler)
        servers.append(server)
        threading.Thread(target=server.serve_forever, daemon=True).start()
        print(f"panel listening on http://{host}:{port} ({PANEL_VERSION})")
    try:
        servers[0].serve_forever()
    except KeyboardInterrupt:
        for server in servers:
            server.shutdown()


if __name__ == "__main__":
    main()
