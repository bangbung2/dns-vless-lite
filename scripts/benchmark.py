#!/usr/bin/env python3
"""Bounded, certificate-verified A/B download test. Private config on stdin only.
No account values, packet content, destination IPs or error messages are logged.
This tests the desktop core, not Android or a different reference application.
"""
import argparse
import http.client
import json
import queue
import secrets
import socket
import ssl
import struct
import subprocess
import sys
import threading
import time


def readn(sock, length):
    out = b""
    while len(out) < length:
        part = sock.recv(length - len(out))
        if not part:
            raise EOFError()
        out += part
    return out


def trial(binary, label, config, length):
    cfg = dict(config, listen="socks", password=secrets.token_hex(20))
    result = {"build": label, "qtype": cfg.get("qtype"), "requestedBytes": length}
    process = subprocess.Popen([binary], stdin=subprocess.PIPE, stdout=subprocess.PIPE,
                               stderr=subprocess.DEVNULL, text=True)
    events = queue.Queue()
    stats = {}

    def drain():
        for line in process.stdout:
            try:
                event = json.loads(line)
                if event.get("event") == "stats":
                    stats.update(event["stats"])
                events.put(event)
            except (ValueError, KeyError):
                pass
        events.put({"event": "exit"})

    threading.Thread(target=drain, daemon=True).start()
    sock = None
    try:
        process.stdin.write(json.dumps(cfg) + "\n")
        process.stdin.close()
        deadline = time.monotonic() + 12
        while True:
            event = events.get(timeout=max(0.01, deadline - time.monotonic()))
            if event.get("event") == "ready":
                port = event["port"]
                break
            if event.get("event") == "exit":
                raise ConnectionError()
        start = time.monotonic()
        sock = socket.create_connection(("127.0.0.1", port), timeout=25)
        sock.settimeout(25)
        sock.sendall(bytes([5, 1, 2]))
        assert readn(sock, 2) == bytes([5, 2])
        password = cfg["password"].encode()
        sock.sendall(bytes([1, 3]) + b"dns" + bytes([len(password)]) + password)
        assert readn(sock, 2) == bytes([1, 0])
        host = b"speed.cloudflare.com"
        sock.sendall(bytes([5, 1, 0, 3, len(host)]) + host + struct.pack("!H", 443))
        assert readn(sock, 10)[1] == 0
        sock = ssl.create_default_context().wrap_socket(sock, server_hostname=host.decode())
        request = (f"GET /__down?bytes={length} HTTP/1.1\r\n"
                   "Host: speed.cloudflare.com\r\nAccept-Encoding: identity\r\n"
                   "Connection: close\r\n\r\n").encode()
        sock.sendall(request)
        response = http.client.HTTPResponse(sock)
        response.begin()
        if response.status != 200:
            result["httpStatus"] = response.status
            raise ConnectionError()
        body_start = time.monotonic()
        received = 0
        while received < length:
            chunk = response.read(min(65536, length - received))
            if not chunk:
                break
            received += len(chunk)
            if time.monotonic() - start > 60:
                raise TimeoutError()
        elapsed = time.monotonic() - start
        body_elapsed = time.monotonic() - body_start
        result.update(receivedBytes=received, complete=received == length,
                      verifiedTLS=True, totalSeconds=round(elapsed, 3),
                      payloadSeconds=round(body_elapsed, 3),
                      totalMbps=round(received * 8 / elapsed / 1e6, 3),
                      payloadMbps=round(received * 8 / max(body_elapsed, .001) / 1e6, 3),
                      stats=dict(stats))
    except Exception as exc:
        result["failureClass"] = type(exc).__name__
    finally:
        if sock:
            sock.close()
        process.terminate()
        try:
            process.wait(3)
        except subprocess.TimeoutExpired:
            process.kill()
            process.wait()
    return result


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--baseline", required=True)
    parser.add_argument("--candidate", required=True)
    parser.add_argument("--bytes", type=int, default=2097152)
    parser.add_argument("--rounds", type=int, choices=[1, 2, 3], default=2)
    args = parser.parse_args()
    if not 65536 <= args.bytes <= 8388608:
        parser.error("bytes must be between 64 KiB and 8 MiB")
    cfg = json.load(sys.stdin)
    for index in range(args.rounds):
        for binary, label in [(args.baseline, "baseline-0.1.3"),
                              (args.candidate, "candidate-0.1.4")]:
            out = trial(binary, label, cfg, args.bytes)
            out["round"] = index + 1
            print(json.dumps(out), flush=True)


if __name__ == "__main__":
    main()
