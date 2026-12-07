import Foundation
import SwiftUI
import UIKit

/// Central view model: holds the store, connection state, and DNS fields.
final class AppViewModel: ObservableObject {
    @Published var store = ProfileStore()
    @Published var tab: Int = 0
    @Published var isActive = false
    @Published var busy = false
    @Published var statusText = "Siap terhubung"
    @Published var sessionNotice = "Sesi tidak aktif"
    @Published var keepaliveText = "Keepalive HTTPS: nonaktif"
    @Published var statsText = "Belum ada sesi."
    @Published var resolverText = "1.1.1.1"
    @Published var resolverPortText = "53"
    @Published var sheetPresented = false
    @Published var editing: ProfileStore.Entry?

    private var loadDone = false

    init() {
        store.load { [weak self] ok in
            DispatchQueue.main.async {
                if ok { self?.applyResolver(entry: self?.store.current) }
                self?.loadDone = true
            }
        }
    }

    func applyResolver(entry: ProfileStore.Entry?) {
        guard let entry = entry else { resolverText = "1.1.1.1"; resolverPortText = "53"; return }
        let r = entry.settings.resolver
        if r.hasPrefix("[") {
            if let close = r.firstIndex(of: "]") {
                resolverText = String(r[r.index(after: r.startIndex)...r.index(before: close)])
                resolverPortText = r.hasSuffix("]") ? "" : String(r.dropFirst(r.firstIndex(of: ":", after: close) ?? r.endIndex))
            }
        } else if let colon = r.lastIndex(of: ":") {
            resolverText = String(r[r.startIndex...r.index(before: colon)])
            resolverPortText = String(r[r.index(after: colon)...])
        }
    }

    func toggleConnection() {
        if isActive { disconnect(); return }
        connect()
    }

    private func connect() {
        guard loadDone, !busy else { return }
        guard store.current != nil else { return }
        busy = true
        statusText = "Menyiapkan VPN uji…"
        // In a full build this calls into the NetworkExtension provider.
        // Here we mark active and let the provider lifecycle drive real traffic.
        DispatchQueue.main.asyncAfter(deadline: .now() + 1) {
            self.busy = false
            self.isActive = true
            self.statusText = "VPN uji aktif"
            self.sessionNotice = "Sesi berjalan · hasil tes dapat berubah"
            self.keepaliveText = "Keepalive HTTPS: aktif"
        }
    }

    private func disconnect() {
        isActive = false
        statusText = "Terputus"
        sessionNotice = "Sesi tidak aktif"
        keepaliveText = "Keepalive HTTPS: nonaktif"
    }

    func openBatterySettings() {
        if let url = URL(string: "app-settings:") {
            UIApplication.shared.open(url)
        }
    }

    func choose(_ entry: ProfileStore.Entry) {
        store.selected = entry.id.uuidString
        saveStore()
    }

    func remove(_ entry: ProfileStore.Entry) {
        store.remove(entry)
        saveStore()
    }

    func editProfile(_ entry: ProfileStore.Entry?) {
        editing = entry
        sheetPresented = true
    }

    func export(_ entry: ProfileStore.Entry) {
        let s = entry.settings
        let block = "Profil: \(entry.name)\nTautan: \(s.uri)\nQTYPE: \(s.qtype)\nResolver: \(s.resolver)\nMode sesi: \(s.smux)\nBuffer throughput: \(s.performance ? "Ya" : "Tidak")"
        UIPasteboard.shared.string = block
    }

    func copyDiagnostics() {
        let text = "DNS VLESS Lite iOS\n\(statusText)\n\(statsText)"
        UIPasteboard.shared.string = text
    }

    func saveStore() {
        store.save { [weak self] _ in }
    }

    func checkUpdate() {
        AppUpdater.check { [weak self] result in
            guard let self = self else { return }
            switch result {
            case .latest(let version, let url):
                self.presentUpdate(version: version, url: url)
            case .same(let version):
                self.statusText = "Apk sudah versi terbaru (\(version))"
            case .error(let msg):
                self.statusText = msg
            }
        }
    }

    private func presentUpdate(version: String, url: String) {
        if let shareURL = URL(string: url) {
            UIApplication.shared.open(shareURL)
        }
    }

    func onStats(_ stats: [String: Any]) {
        var lines: [String] = []
        if let q = stats["dnsSent"] as? Int64, let r = stats["dnsReceived"] as? Int64 {
            lines.append("DNS kirim/terima: \(q) / \(r)")
        }
        if let t = stats["tx"] as? Int64, let rx = stats["rx"] as? Int64 {
            lines.append("TX/RX: \(t) / \(rx) B")
        }
        statsText = lines.isEmpty ? "Sesi berjalan." : lines.joined(separator: "\n")
    }
}
