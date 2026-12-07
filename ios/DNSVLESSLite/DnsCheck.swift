import Foundation
import Network

/// One-shot DNS TXT probe against a resolver, like dig @resolver google.com TXT +time=3 +tries=1.
/// Supports IPv4 and IPv6 resolvers.
enum DnsCheck {
    struct Result {
        let ok: Bool
        let millis: Int64
        let detail: String
    }

    static func run(host: String, port: Int, onDone: @escaping (Result) -> Void) {
        DispatchQueue.global(qos: .userInitiated).async {
            let result = probe(host: host, port: port)
            onDone(result)
        }
    }

    private static func probe(host: String, port: Int) -> Result {
        let start = Date().timeIntervalSince1970 * 1000
        let h = host.trimmingCharacters(in: .whitespacesAndNewlines)
        let isV6 = h.contains(":")

        let query = makeQuery()
        let buf = [UInt8](repeating: 0, count: 4096)

        do {
            var addr: sockaddr
            var payload = [UInt8]()
            if isV6 {
                var sa6 = sockaddr_in6()
                sa6.sin6_family = UInt16(AF_INET6)
                sa6.sin6_port = UInt16(port).bigEndian
                sa6.sin6_flowinfo = 0
                sa6.sin6_scope_id = 0
                let parsed = inet_pton(AF_INET6, h, &sa6.sin6_addr)
                if parsed != 1 { throw NSError(domain: "dns", code: 1, userInfo: [NSLocalizedDescriptionKey: "Resolver IPv6 tidak valid"]) }
                withUnsafePointer(to: &sa6) { ptr in
                    payload = withUnsafeBytes(of: ptr.pointee) { Array($0) }
                }
                var addrAny = sockaddr()
                withUnsafeMutableBytes(of: &addrAny) { $0.copy(from: payload) }
                addr = addrAny
            } else {
                var sa4 = sockaddr_in()
                sa4.sin_family = UInt16(AF_INET)
                sa4.sin_port = UInt16(port).bigEndian
                sa4.sin_addr.s_addr = inet_addr(h)
                if sa4.sin_addr.s_addr == UInt32(0) && h != "0.0.0.0" { throw NSError(domain: "dns", code: 2, userInfo: [NSLocalizedDescriptionKey: "Resolver tidak ditemukan"]) }
                withUnsafePointer(to: &sa4) { ptr in
                    payload = withUnsafeBytes(of: ptr.pointee) { Array($0) }
                }
                var addrAny = sockaddr()
                withUnsafeMutableBytes(of: &addrAny) { $0.copy(from: payload) }
                addr = addrAny
            }

            var sent = 0
            let sock = Socket(family: isV6 ? .inet6 : .inet)
            sock.connect(to: addr, timeout: 3)
            sent = sock.send(query)
            let received = sock.receive(buf, timeout: 3)
            sock.close()

            let elapsed = Int64(Date().timeIntervalSince1970 * 1000 - start)
            if received <= 0 {
                return Result(ok: false, millis: elapsed, detail: "GAGAL · timeout 3 detik · resolver mati, port 53 diblokir, atau jaringan lambat")
            }
            let id = UInt16(query[0]) << 8 | UInt16(query[1])
            let parsed = try? parse(buf: buf, size: received, id: id)
            if let txt = parsed, !txt.isEmpty {
                let show = txt.count > 100 ? txt.prefix(100) + "…" : txt
                return Result(ok: true, millis: elapsed, detail: "AKTIF · \(elapsed) ms · TXT: \"\(show)\"")
            }
            return Result(ok: true, millis: elapsed, detail: "AKTIF · \(elapsed) ms · resolver merespons (NODATA)")
        } catch {
            let elapsed = Int64(Date().timeIntervalSince1970 * 1000 - start)
            return Result(ok: false, millis: elapsed, detail: "GAGAL · \(error.localizedDescription) · resolver mati, port 53 diblokir, atau jaringan lambat")
        }
    }

    private static func makeQuery() -> [UInt8] {
        // Header: id(2) flags(2) qd(2) an(2) ns(2) ar(2); question: google.com TXT
        var q = [UInt8]()
        let id = UInt16(arc4random_uniform(65536))
        q.append(UInt8((id >> 8) & 0xFF))
        q.append(UInt8(id & 0xFF))
        q.append(0x00) // flags
        q.append(0x01)
        q.append(0x00); q.append(0x01) // qdcount
        q.append(0x00); q.append(0x00) // ancount
        q.append(0x00); q.append(0x00) // nscount
        q.append(0x00); q.append(0x00) // arcount
        // google.com
        q.append(0x06)
        for c in "google".utf8 { q.append(c) }
        q.append(0x03)
        for c in "com".utf8 { q.append(c) }
        q.append(0x00)
        q.append(0x00) // type AAAA? No — TXT = 16
        q.append(0x10)
        q.append(0x00) // class IN
        q.append(0x01)
        return q
    }

    private static func parse(buf: [UInt8], size: Int, id: UInt16) throws -> String {
        if size < 12 { throw NSError(domain: "dns", code: 3) }
        let respId = UInt16(buf[0]) << 8 | UInt16(buf[1])
        if respId != id { throw NSError(domain: "dns", code: 4) }
        if (buf[2] & 0x80) == 0 { throw NSError(domain: "dns", code: 5) }
        let rcode = Int(buf[3] & 0x0F)
        let qd = Int(buf[4]) << 8 | Int(buf[5])
        let an = Int(buf[6]) << 8 | Int(buf[7])
        if rcode != 0 { throw NSError(domain: "dns", code: 6, userInfo: [NSLocalizedDescriptionKey: "RCODE \(rcode)"]) }
        var at = 12
        for _ in 0..<qd {
            at = skipName(buf, at, size) + 4
        }
        if an == 0 { return "" }
        var txt = ""
        for _ in 0..<an {
            at = skipName(buf, at, size)
            if at + 10 > size { throw NSError(domain: "dns", code: 7) }
            let type = Int(buf[at]) << 8 | Int(buf[at + 1])
            let n = Int(buf[at + 8]) << 8 | Int(buf[at + 9])
            at += 10
            if at + n > size { throw NSError(domain: "dns", code: 8) }
            if type == 16 {
                var rec = ""
                var p = at, end = at + n
                while p < end {
                    let len = Int(buf[p]); p += 1
                    if p + len > end { break }
                    rec.append(String(bytes: buf[p..<p + len], encoding: .utf8 ?? "") ?? "")
                    p += len
                }
                if !rec.isEmpty {
                    if !txt.isEmpty { txt += " · " }
                    txt += rec
                }
            }
            at += n
        }
        return txt
    }

    private static func skipName(_ buf: [UInt8], _ at: Int, _ size: Int) -> Int {
        var i = at
        while i < size {
            let len = Int(buf[i])
            if len == 0 { return i + 1 }
            if (len & 0xC0) == 0xC0 { return i + 2 } // pointer
            i += 1 + len
        }
        return i
    }
}

/// Minimal Socket wrapper over POSIX sockets (AF_INET/AF_INET6, UDP).
final class Socket {
    private var fd: Int32 = -1
    private let family: SocketFamily

    init(family: SocketFamily) { self.family = family }

    func connect(to addr: sockaddr, timeout: TimeInterval) {
        fd = socket(family == .inet6 ? AF_INET6 : AF_INET, Int32(SOCK_DGRAM), 0)
        if fd < 0 { return }
        // Send timeout via SO_SNDTIMEO
        var tv = timeval(tv_sec: 3, tv_usec: 0)
        setsockopt(fd, SOL_SOCKET, SO_SNDTIMEO, &tv, socklen_t(MemoryLayout<timeval>.size))
        setsockopt(fd, SOL_SOCKET, SO_RCVTIMEO, &tv, socklen_t(MemoryLayout<timeval>.size))
        _ = connect(fd, &addr, socklen_t(MemoryLayout<sockaddr>.size))
    }

    func send(_ data: [UInt8]) -> Int {
        guard fd >= 0 else { return -1 }
        return data.withUnsafeBytes { raw in
            sendto(fd, raw.baseAddress, raw.count, 0, nil, socklen_t(MemoryLayout<sockaddr>.size))
        }
    }

    func receive(_ buf: [UInt8], timeout: TimeInterval) -> Int {
        guard fd >= 0 else { return -1 }
        return buf.withUnsafeBytes { raw in
            recvfrom(fd, raw.baseAddress, raw.count, 0, nil, nil)
        }
    }

    func close() {
        if fd >= 0 { close(fd); fd = -1 }
    }
}
