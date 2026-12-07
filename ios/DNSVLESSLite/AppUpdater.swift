import Foundation

/// In-app update check against the GitHub release API.
/// On iOS, installation goes through App Store / TestFlight, so this opens the
/// release page rather than installing an APK directly (iOS cannot self-install).
enum AppUpdater {
    static let repo = "bangbung2/dns-vless-lite"

    enum CheckResult {
        case latest(version: String, url: String)
        case same(version: String)
        case error(String)
    }

    static func currentVersion() -> String {
        let v = Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "0"
        return v
    }

    static func check(completion: @escaping (CheckResult) -> Void) {
        DispatchQueue.global(qos: .userInitiated).async {
            let result = performCheck()
            DispatchQueue.main.async { completion(result) }
        }
    }

    private static func performCheck() -> CheckResult {
        guard let url = URL(string: "https://api.github.com/repos/\(repo)/releases/latest") else {
            return .error("Gagal memeriksa update: URL tidak valid")
        }
        var request = URLRequest(url: url)
        request.setValue("dns-vless-lite", forHTTPHeaderField: "User-Agent")
        let sem = DispatchSemaphore(value: 0)
        var result: CheckResult = .error("Gagal menghubungi server update")
        let task = URLSession.shared.dataTask(with: request) { data, response, error in
            if let error = error {
                result = .error("Gagal memeriksa update: \(error.localizedDescription)")
            } else if let http = response as? HTTPURLResponse, http.statusCode == 200, let data = data {
                result = parse(data)
            } else if let http = response as? HTTPURLResponse {
                result = .error("Gagal menghubungi server update (HTTP \(http.statusCode))")
            }
            sem.signal()
        }
        task.resume()
        _ = sem.wait(timeout: .now() + 12)
        return result
    }

    private static func parse(_ data: Data) -> CheckResult {
        guard let obj = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else {
            return .error("Format rilis update tidak dikenal")
        }
        let tag = (obj["tag_name"] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
        let version = tag.hasPrefix("v") ? String(tag.dropFirst()) : tag
        if version.isEmpty { return .error("Format rilis update tidak dikenal") }
        let releaseURL = obj["html_url"] as? String ?? "https://github.com/\(repo)/releases"
        if newer(version, currentVersion()) {
            return .latest(version: version, url: releaseURL)
        }
        return .same(version: version)
    }

    static func newer(_ a: String, _ b: String) -> Bool {
        let pa = a.split(separator: ".").map { Int($0) ?? 0 }
        let pb = b.split(separator: ".").map { Int($0) ?? 0 }
        let n = max(pa.count, pb.count)
        for i in 0..<n {
            let x = i < pa.count ? pa[i] : 0
            let y = i < pb.count ? pb[i] : 0
            if x != y { return x > y }
        }
        return false
    }
}
