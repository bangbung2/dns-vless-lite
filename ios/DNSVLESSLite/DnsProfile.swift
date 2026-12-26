import Foundation

/// Independently implemented profile model. Mirrors the Android DnsProfile parser.
struct DnsProfile: Identifiable, Equatable {
    let id: UUID
    let uuid: String
    let host: String
    let port: Int
    let domain: String
    let resolver: String
    let qtype: String
    let transport: String
    let utls: String

    /// Canonical query types accepted by the tunnel, generated from
    /// core/dns/qtype.go by `go run ./cmd/qtypegen shell`.
    static let queryTypes: [String: Int] = [
        "A": 1, "NS": 2, "MD": 3, "MF": 4, "CNAME": 5, "SOA": 6, "MB": 7, "MG": 8, "MR": 9,
        "NULL": 10, "WKS": 11, "PTR": 12, "HINFO": 13, "MINFO": 14, "MX": 15, "TXT": 16,
        "RP": 17, "AFSDB": 18, "X25": 19, "ISDN": 20, "RT": 21, "NSAP": 22, "NSAP-PTR": 23,
        "SIG": 24, "KEY": 25, "PX": 26, "GPOS": 27, "AAAA": 28, "LOC": 29, "NXT": 30,
        "EID": 31, "NIMLOC": 32, "SRV": 33, "ATMA": 34, "NAPTR": 35, "KX": 36, "CERT": 37,
        "A6": 38, "DNAME": 39, "SINK": 40, "OPT": 41, "APL": 42, "DS": 43, "SSHFP": 44,
        "IPSECKEY": 45, "RRSIG": 46, "NSEC": 47, "DNSKEY": 48, "DHCID": 49, "NSEC3": 50,
        "NSEC3PARAM": 51, "TLSA": 52, "SMIMEA": 53, "HIP": 55, "NINFO": 56, "RKEY": 57,
        "TALINK": 58, "CDS": 59, "CDNSKEY": 60, "OPENPGPKEY": 61, "CSYNC": 62, "ZONEMD": 63,
        "SVCB": 64, "HTTPS": 65, "DSYNC": 66, "HHIT": 67, "BRID": 68, "UNECE": 69, "ISO": 70,
        "SPF": 99, "UINFO": 100, "UID": 101, "GID": 102, "UNSPEC": 103, "NID": 104,
        "L32": 105, "L64": 106, "LP": 107, "EUI48": 108, "EUI64": 109, "TKEY": 249,
        "TSIG": 250, "IXFR": 251, "AXFR": 252, "MAILB": 253, "MAILA": 254, "ANY": 255,
        "URI": 256, "CAA": 257, "AVC": 258, "DOA": 259, "AMTRELAY": 260, "RESINFO": 261,
        "WALLET": 262, "CLA": 263, "IPN": 264, "TA": 32768, "DLV": 32769
    ]
    var queryTypeCode: Int { DnsProfile.queryTypes[qtype] ?? 0 }

    func withQueryType(_ type: String) throws -> DnsProfile {
        let q = type.uppercased()
        if !DnsProfile.queryTypes.containsKey(q) { throw ProfileError.badQueryType }
        return DnsProfile(id: id, uuid: uuid, host: host, port: port, domain: domain, resolver: resolver, qtype: q, transport: transport, utls: utls)
    }
}

enum ProfileError: LocalizedError, Equatable {
    case notDnstt
    case badPath
    case badUuid
    case badHost
    case badPort
    case unsupportedParam(String)
    case duplicateParam(String)
    case notVless
    case badDomain
    case badResolver
    case badResolverPort
    case badQueryType
    case badUtls
    case badTransport
    case invalidEncoding
    case empty

    var errorDescription: String? {
        switch self {
        case .notDnstt: return "Bukan profil dnstt"
        case .badPath: return "Path tidak didukung"
        case .badUuid: return "ID VLESS harus UUID"
        case .badHost: return "Hostname tidak valid"
        case .badPort: return "Port tidak valid"
        case .unsupportedParam(let p): return "Parameter belum didukung: \(p)"
        case .duplicateParam(let p): return "Parameter ganda: \(p)"
        case .notVless: return "Hanya VLESS didukung"
        case .badDomain: return "Domain tidak valid"
        case .badResolver: return "Resolver tidak valid"
        case .badResolverPort: return "Port resolver tidak valid"
        case .badQueryType: return "QTYPE tidak dikenal"
        case .badUtls: return "uTLS tidak dipakai pada model UDP awal"
        case .badTransport: return "Transport ini belum divalidasi"
        case .invalidEncoding: return "Encoding profil tidak valid"
        case .empty: return "Profil kosong"
        }
    }
}

enum DnsProfileParser {
    static func normalize(_ raw: String) -> String {
        raw.trimmingCharacters(in: .whitespacesAndNewlines)
            .replacingOccurrences(of: "\\[([^\\]]+)\\]\\([^)]*\\)",
                                  with: "$1",
                                  options: .regularExpression)
    }

    private static func decode(_ s: String) throws -> String {
        guard let data = s.data(using: .utf8),
              let out = String(data: data, encoding: .utf8) else { throw ProfileError.invalidEncoding }
        return out.replacingOccurrences(of: "+", with: " ")
    }

    private static func hostname(_ s: String) throws -> String {
        let h = s.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        let trimmed = h.hasSuffix(".") ? String(h.dropLast()) : h
        if trimmed.isEmpty || trimmed.count > 253 { throw ProfileError.badHost }
        for label in trimmed.split(separator: ".", omittingEmptySubsequences: false) {
            if label.isEmpty || label.count > 63 { throw ProfileError.badHost }
        }
        return trimmed
    }

    /// IPv6 literal check (no DNS lookup).
    private static func isIPv6(_ s: String) -> Bool {
        let t = s.trimmingCharacters(in: .whitespacesAndNewlines)
        guard t.contains(":") else { return false }
        return IPv6Literal.isValid(t)
    }

    static func parse(_ raw: String) throws -> DnsProfile {
        let text = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        guard let url = URL(string: text), url.scheme.lowercased() == "dnstt" else { throw ProfileError.notDnstt }
        if let path = url.path, !path.isEmpty, path != "/" { throw ProfileError.badPath }

        let id: String
        if let userInfo = url.user {
            id = (try? decode(userInfo)) ?? userInfo
        } else { id = "" }
        let uuid = id.lowercased()
        guard uuid.allSatisfy({ $0.isHexDigit }) && uuid.count == 36,
              UUID(uuidString: uuid) != nil else { throw ProfileError.badUuid }

        guard let host = url.host, !host.isEmpty else { throw ProfileError.badHost }
        let h = try hostname(host)
        let port = url.port ?? 53
        if port < 1 || port > 65535 { throw ProfileError.badPort }

        var params: [String: String] = [:]
        if let query = url.query {
            for pair in query.split(separator: "&", omittingEmptySubsequences: false) {
                let kv = pair.split(separator: "=", maxSplits: 1, omittingEmptySubsequences: false)
                let k = (try? decode(String(kv[0]))) ?? String(kv[0])
                let v = kv.count > 1 ? ((try? decode(String(kv[1]))) ?? String(kv[1])) : ""
                let key = k.lowercased()
                guard ["protocol","domain","dns","qtype","transport","utls"].contains(key) else { throw ProfileError.unsupportedParam(key) }
                if params[key] != nil { throw ProfileError.duplicateParam(key) }
                params[key] = v
            }
        }
        if (params["protocol"] ?? "vless").lowercased() != "vless" { throw ProfileError.notVless }

        let domain = try hostname(params["domain"] ?? "")
        let dns = params["dns"] ?? "1.1.1.1:53"
        let transport = (params["transport"] ?? "udp").lowercased()
        if transport != "udp" { throw ProfileError.badTransport }

        let dnsHost: String
        let dnsPortText: String
        if let brace = dns.firstIndex(of: "]") {
            if !dns.hasPrefix("[") { throw ProfileError.badResolver }
            dnsHost = String(dns[dns.index(after: dns.startIndex)...dns.index(before: brace)])
            guard let pc = dns.firstIndex(of: ":", after: brace) else { throw ProfileError.badResolver }
            dnsPortText = String(dns[dns.index(after: pc)...])
        } else {
            guard let colon = dns.lastIndex(of: ":"), colon > dns.startIndex, dns.firstIndex(of: ":") == colon else { throw ProfileError.badResolver }
            dnsHost = String(dns[dns.startIndex...dns.index(before: colon)])
            dnsPortText = String(dns[dns.index(after: colon)...])
        }
        if dnsHost.contains(":") {
            guard isIPv6(dnsHost) else { throw ProfileError.badResolver }
        } else {
            try hostname(dnsHost)
        }
        guard let dnsPort = Int(dnsPortText), dnsPort >= 1, dnsPort <= 65535 else { throw ProfileError.badResolverPort }

        let q = (params["qtype"] ?? "NULL").uppercased()
        guard DnsProfile.queryTypes.containsKey(q) else { throw ProfileError.badQueryType }
        let utls = params["utls"] ?? "none"
        if utls.lowercased() != "none" { throw ProfileError.badUtls }

        return DnsProfile(
            id: UUID(), uuid: uuid, host: h, port: port, domain: domain,
            resolver: dns, qtype: q, transport: transport, utls: "none"
        )
    }
}

/// Minimal IPv6 literal validator (no DNS lookups).
enum IPv6Literal {
    static func isValid(_ s: String) -> Bool {
        let t = s.trimmingCharacters(in: .whitespacesAndNewlines)
        if t.contains(":") == false { return false }
        let parts = t.split(separator: ":", omittingEmptySubsequences: false)
        // Allow one "::" compression.
        var compression = 0
        for p in parts {
            if p.isEmpty { compression += 1; if compression > 1 { return false } }
        }
        if compression > 1 { return false }
        for p in parts where !p.isEmpty {
            if p.count > 4 { return false }
            if !p.allSatisfy({ $0.isHexDigit }) { return false }
        }
        return true
    }
}
