import Foundation
import CryptoKit
import Security

/// Encrypted profile storage. Mirrors the Android Vault (AES-GCM) but uses the
/// iOS Keychain for the master key so the profile payload never touches disk unencrypted.
final class ProfileStore {
    struct Entry: Identifiable, Equatable {
        let id: UUID
        var name: String
        var settings: Settings
    }

    struct Settings: Equatable {
        let uri: String
        let qtype: String
        let resolver: String
        let smux: Int
        let performance: Bool
        let profile: DnsProfile
    }

    private static let account = "dns-vless-lite-profiles"
    private var entries: [Entry] = []
    var selected: String?

    init() {}

    var current: Entry? {
        guard let sel = selected else { return entries.first }
        return entries.first { $0.id.uuidString == sel }
    }

    func load(completion: @escaping (Bool) -> Void) {
        DispatchQueue.global(qos: .userInitiated).async {
            let payload = KeychainStore.read(account: Self.account) ?? ""
            if payload.isEmpty { completion(true); return }
            do {
                let data = Data(payload.utf8)
                let key = Self.masterKey()
                let decrypted = try AES.GCM.open(data, using: .authenticated(key: key, nonceSize: 12))
                let json = String(decrypted)
                let entries = try Self.decode(json)
                self.entries = entries
                completion(true)
            } catch {
                completion(false)
            }
        }
    }

    func save(completion: @escaping (Bool) -> Void) {
        DispatchQueue.global(qos: .userInitiated).async {
            do {
                let json = try Self.encode(self.entries)
                let key = Self.masterKey()
                let sealed = try AES.GCM.seal(json.data(using: .utf8)!, using: .authenticated(key: key, nonceSize: 12))
                KeychainStore.write(account: Self.account, data: sealed)
                completion(true)
            } catch {
                completion(false)
            }
        }
    }

    func add(_ entry: Entry) { entries.append(entry); selected = entry.id.uuidString }
    func remove(_ entry: Entry) {
        entries.removeAll { $0.id == entry.id }
        if selected == entry.id.uuidString { selected = entries.first?.id.uuidString }
    }
    func update(_ entry: Entry) {
        if let i = entries.firstIndex(where: { $0.id == entry.id }) { entries[i] = entry }
    }

    // MARK: - codec
    private struct WireEntry: Codable {
        let id: String
        var name: String
        let uri: String
        let qtype: String
        let resolver: String
        let smux: Int
        let performance: Bool
    }

    private static func decode(_ json: String) throws -> [Entry] {
        let wire = try JSONDecoder().decode([WireEntry].self, from: json.data(using: .utf8)!)
        return wire.map { w in
            let p = try DnsProfileParser.parse(w.uri)
            return Entry(id: UUID(uuidString: w.id) ?? UUID(), name: w.name,
                         settings: Settings(uri: w.uri, qtype: w.qtype, resolver: w.resolver,
                                            smux: w.smux, performance: w.performance, profile: p))
        }
    }

    private static func encode(_ list: [Entry]) throws -> String {
        let wire: [WireEntry] = list.map { e in
            WireEntry(id: e.id.uuidString, name: e.name, uri: e.settings.uri,
                      qtype: e.settings.qtype, resolver: e.settings.resolver,
                      smux: e.settings.smux, performance: e.settings.performance)
        }
        return String(data: try JSONEncoder().encode(wire), encoding: .utf8)!
    }

    // MARK: - master key (Keychain-backed random 32 bytes)
    private static func masterKey() -> SymmetricKey {
        if let data = KeychainStore.read(account: account + "-key"), data.count == 32 {
            return SymmetricKey(data: data)
        }
        let key = SymmetricKey(data: RandomNumberGenerator.generate(32))
        KeychainStore.write(account: account + "-key", data: key.data)
        return key
    }
}

/// Thin Keychain wrapper. Falls back to in-memory if Keychain is unavailable.
enum KeychainStore {
    private static var cache: [String: Data] = [:]

    static func read(account: String) -> Data? {
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrAccount as String: account,
            kSecReturnData as String: true,
            kSecMatchLimit as String: kSecMatchLimitOne
        ]
        var result: AnyObject?
        if SecItemCopyMatching(query as CFDictionary, &result) == errSecSuccess, let data = result as? Data {
            return data
        }
        return cache[account]
    }

    static func write(account: String, data: Data) {
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrAccount as String: account
        ]
        SecItemDelete(query as CFDictionary)
        let attributes: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrAccount as String: account,
            kSecValueData as String: data
        ]
        if SecItemAdd(attributes as CFDictionary, nil) != errSecSuccess {
            cache[account] = data
        }
    }

    static func clear(account: String) {
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrAccount as String: account
        ]
        SecItemDelete(query as CFDictionary)
        cache[account] = nil
    }
}

enum RandomNumberGenerator {
    static func generate(_ count: Int) -> Data {
        var data = Data(count: count)
        _ = data.withUnsafeMutableBytes { _ in SecRandomCopyBytes(kSecRandomDefault, count, &data) }
        return data
    }
}
