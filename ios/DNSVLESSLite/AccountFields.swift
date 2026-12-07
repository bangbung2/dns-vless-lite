import Foundation

/// Manual account field validation + resolver formatting.
/// Mirrors the Android AccountFields helpers, including IPv6 support.
enum AccountFields {
    enum Invalid: Error, Equatable {
        case field(String, String)
    }

    static func port(_ value: String, field: String) throws -> Int {
        let raw = value.trimmingCharacters(in: .whitespacesAndNewlines)
        if raw.isEmpty { return 53 }
        guard raw.allSatisfy({ $0.isNumber }), let n = Int(raw), n >= 1, n <= 65535 else {
            throw Invalid.field(field, "Port harus angka 1–65535")
        }
        return n
    }

    static func host(_ input: String, field: String) throws -> String {
        let s = input.trimmingCharacters(in: .whitespacesAndNewlines)
        if s.isEmpty { throw Invalid.field(field, "Kolom ini wajib diisi") }
        if s.contains(":") || s.contains("/") || s.contains("@") || s.contains("?") {
            throw Invalid.field(field, "Isi alamat saja, tanpa https:// atau port")
        }
        let h = s.lowercased()
        if h.isEmpty || h.count > 253 { throw Invalid.field(field, "Alamat domain atau IPv4 tidak valid") }
        for label in h.split(separator: ".", omittingEmptySubsequences: false) {
            if label.isEmpty || label.count > 63 { throw Invalid.field(field, "Alamat domain atau IPv4 tidak valid") }
        }
        return h
    }

    static func dnsHost(_ input: String, field: String) throws -> String {
        let s = input.trimmingCharacters(in: .whitespacesAndNewlines)
        if s.isEmpty { throw Invalid.field(field, "Kolom ini wajib diisi") }
        let t = s.hasPrefix("[") && s.hasSuffix("]") ? String(s.dropFirst().dropLast()) : s
        if t.contains(":") {
            guard IPv6Literal.isValid(t) else { throw Invalid.field(field, "Alamat IPv6 tidak valid") }
            return t
        }
        return try host(t, field: field)
    }

    static func resolver(dns: String, dnsPort: String) throws -> String {
        let dh = try dnsHost(dns, field: "dns")
        let p = try port(dnsPort, field: "dnsPort")
        return dh.contains(":") ? "[\(dh)]:\(p)" : "\(dh):\(p)"
    }

    static func suggestedName(_ raw: String) -> String {
        let normalized = DnsProfileParser.normalize(raw)
        if let range = normalized.range(of: "#"), let frag = normalized[range.lowerBound...].split(separator: "&").first {
            let decoded = frag.replacingOccurrences(of: "%2B", with: "+")
                .replacingOccurrences(of: "%20", with: " ")
            return String(decoded).trimmingCharacters(in: .whitespacesAndNewlines)
        }
        return ""
    }
}
