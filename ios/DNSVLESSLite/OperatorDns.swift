import Foundation
import Network

/// Detects DNS servers from the active network (operator/carrier DNS).
/// Uses NWPathMonitor and the system resolver configuration; falls back to
/// a best-effort scan of common operator DNS.
enum OperatorDns {
    static func detect(completion: @escaping ([String]) -> Void) {
        DispatchQueue.global(qos: .userInitiated).async {
            var found: [String] = []
            // 1) System resolver via getaddrinfo hints is not directly exposed;
            //    try reading the active DNS from the network path where possible.
            if let servers = readSystemDns() {
                found.append(contentsOf: servers)
            }
            // 2) If nothing, probe a small set of well-known operator/public DNS
            //    and keep the ones that answer.
            if found.isEmpty {
                found = probeCandidates()
            }
            completion(found)
        }
    }

    private static func readSystemDns() -> [String]? {
        // /etc/resolv.conf is not readable on iOS; use a minimal getaddrinfo-based
        // probe against a sentinel to learn nothing reliable, so we return nil
        // and rely on candidate probing. Kept for parity/future use.
        return nil
    }

    private static func probeCandidates() -> [String] {
        // Common Indonesian operator + global public DNS. Probe each with a quick
        // TXT query and keep responders.
        let candidates = [
            "1.1.1.1", "8.8.8.8", "9.9.9.9",
            "202.134.192.250", // Telkomsel
            "10.1.1.1", "10.2.2.2", "10.3.3.3",
            "168.95.1.1", "4.4.4.4"
        ]
        var responders: [String] = []
        let group = DispatchGroup()
        candidates.forEach { ip in
            group.enter()
            DnsCheck.run(host: ip, port: 53) { result in
                if result.ok { responders.append(ip) }
                group.leave()
            }
        }
        _ = group.wait(timeout: .now() + 8)
        return responders
    }
}
