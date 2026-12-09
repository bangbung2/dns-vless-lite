#!/usr/bin/env python3
# VPS-direct authoritative DNS for cfvpn.net (Cloudflare bypass).
# Serves cfvpn.net zone (ns-dop/dop/_cfvpn/ns1/ns2) on UDP 5353 and
# forwards all other domains to 1.1.1.1. Used by the dnstt client as the
# DNS resolver so the tunnel domain resolves directly to the VPS (NAT, no
# Cloudflare proxy).
import socket, struct, threading

VPS_IP = "85.209.231.166"          # VPS public IP (tunnel host)
UPSTREAM = ("1.1.1.1", 53)         # upstream resolver for non-cfvpn domains
LISTEN = ("0.0.0.0", 5353)         # DNS resolver port for the client

ZONE = {
    "ns-dop.cfvpn.net": [(1, bytes([int(x) for x in VPS_IP.split(".")]))],
    "dop.cfvpn.net":    [(1, bytes([int(x) for x in VPS_IP.split(".")]))],
    "_cfvpn.cfvpn.net": [(16, b"dns-vless")],
    "ns1.cfvpn.net":    [(1, bytes([int(x) for x in VPS_IP.split(".")]))],
    "ns2.cfvpn.net":    [(1, bytes([int(x) for x in VPS_IP.split(".")]))],
}
APEX_NS = ["ns1.cfvpn.net", "ns2.cfvpn.net"]


def parse_name(d, off):
    parts = []
    o = off
    while True:
        l = d[o]
        if l == 0:
            o += 1
            break
        if l & 0xC0 == 0xC0:
            o += 2
            break
        parts.append(d[o + 1:o + 1 + l].decode("latin1"))
        o += 1 + l
    return ".".join(parts).lower(), o


def enc_name(name):
    out = b""
    for lbl in name.split("."):
        out += bytes([len(lbl)]) + lbl.encode("latin1")
    return out + b"\x00"


def build_resp(query, answers):
    tid = query[0:2]
    flags = struct.unpack(">H", query[2:4])[0]
    flags = (flags | 0x8000) & ~0x0080   # QR=1, clear AD
    flags |= 0x0080                      # RA
    off = 12
    qcount = struct.unpack(">H", query[4:6])[0]
    qpart = b""
    for _ in range(qcount):
        n, off = parse_name(query, off)
        qpart += enc_name(n)
        qpart += query[off:off + 4]
        off += 4
    resp = tid + struct.pack(">HHHHH", flags, qcount, len(answers), 0, 0) + qpart
    for rname, rtype, rdata, ttl in answers:
        resp += enc_name(rname) + struct.pack(">HHIH", rtype, 1, ttl, len(rdata)) + rdata
    return resp


def handle(query):
    if len(query) < 12:
        return None
    qcount = struct.unpack(">H", query[4:6])[0]
    if qcount == 0:
        return None
    off = 12
    try:
        qname, off = parse_name(query, off)
        qtype, qclass = struct.unpack(">HH", query[off:off + 4])
        off += 4
    except Exception:
        return None
    answers = []
    if qname in ZONE:
        for rtype, rdata in ZONE[qname]:
            if rtype == qtype or qtype == 0:
                answers.append((qname, rtype, rdata, 120))
        return build_resp(query, answers)
    if qname == "cfvpn.net" and qtype == 2:
        for ns in APEX_NS:
            answers.append((qname, 2, enc_name(ns), 120))
        return build_resp(query, answers)
    try:
        s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
        s.settimeout(4)
        s.sendto(query, UPSTREAM)
        d, _ = s.recvfrom(4096)
        s.close()
        return d
    except Exception:
        return build_resp(query, [])


def _serve(data, addr, sock):
    try:
        resp = handle(data)
        if resp:
            sock.sendto(resp, addr)
    except Exception:
        pass


def loop():
    s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    s.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
    s.bind(LISTEN)
    while True:
        try:
            data, addr = s.recvfrom(4096)
            threading.Thread(target=_serve, args=(data, addr, s), daemon=True).start()
        except Exception:
            pass


if __name__ == "__main__":
    loop()
