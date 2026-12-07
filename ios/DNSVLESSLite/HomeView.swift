import SwiftUI

struct HomeView: View {
    @ObservedObject var vm: AppViewModel
    @State private var dnsCheckText: String?
    @State private var dnsCheckColor: Color = .muted
    @State private var checkingDns = false
    @State private var operatorDns: [String] = []
    @State private var operatorStatus: [String: String] = [:]
    @State private var selectedOperator: Int?

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 14) {
                SectionHeader(title: "KONEKSI ANDA", subtitle: "Satu ketukan. Tetap sederhana.")

                // Hero connection card
                VStack(spacing: 12) {
                    Text(vm.isActive ? "VPN AKTIF" : "TERPUTUS")
                        .font(.system(size: 11, weight: .bold))
                        .foregroundColor(vm.isActive ? .mint : .muted)
                        .padding(.horizontal, 14).padding(.vertical, 6)
                        .background(.gray.opacity(0.12))
                        .cornerRadius(16)

                    PrimaryButton(title: vm.isActive ? "PUTUSKAN" : "SAMBUNG", primary: !vm.isActive) {
                        vm.toggleConnection()
                    }
                    .frame(width: 132, height: 132)
                    .font(.system(size: 15, weight: .bold))

                    Text(vm.statusText)
                        .font(.system(size: 14, weight: .semibold))
                        .foregroundColor(.text)
                        .frame(maxWidth: .infinity, alignment: .center)

                    Text("VPN aktif tidak selalu berarti internet tersedia.")
                        .font(.system(size: 12)).foregroundColor(.muted)
                        .frame(maxWidth: .infinity, alignment: .center)
                }
                .padding()
                .background(Theme.card)
                .cornerRadius(22)

                // Keepalive card
                VStack(alignment: .leading, spacing: 8) {
                    Text("KEEPALIVE & PING HTTPS").font(.system(size: 11, weight: .bold)).foregroundColor(.blue)
                    Text(vm.keepaliveText).font(.system(size: 13)).foregroundColor(.muted)
                    Text("Hanya berjalan saat tidak ada lalu lintas data. Jika trafik berjalan (unduhan/video), tes dilewati agar kecepatan tidak turun. Tanpa trafik, cek sekitar setiap 30 detik.")
                        .font(.system(size: 12)).foregroundColor(.muted)
                    PrimaryButton(title: "Atur baterai · Tanpa batasan", action: vm.openBatterySettings)
                }
                .padding()
                .background(Theme.card)
                .cornerRadius(22)

                // Selected profile
                VStack(alignment: .leading, spacing: 8) {
                    Text("PROFIL PILIHAN").font(.system(size: 10, weight: .bold)).foregroundColor(.mint)
                    if let entry = vm.store.current {
                        Text(entry.name).font(.system(size: 20, weight: .bold)).foregroundColor(.text)
                        Text(entry.settings.profile.domain).font(.system(size: 13)).foregroundColor(.muted)
                        PrimaryButton(title: "Ganti profil  ›", action: { vm.tab = 1 })
                    } else {
                        Text("Belum ada profil").font(.system(size: 20, weight: .bold)).foregroundColor(.text)
                        Text("Tambahkan akun DNSTT milikmu untuk mulai.").font(.system(size: 14)).foregroundColor(.muted)
                        PrimaryButton(title: "+ Tambah profil", primary: true) { vm.editProfile(nil) }
                    }
                }
                .padding()
                .background(Theme.card)
                .cornerRadius(22)

                // Connection settings
                if let entry = vm.store.current {
                    VStack(alignment: .leading, spacing: 10) {
                        Text("PENGATURAN KONEKSI").font(.system(size: 11, weight: .bold)).foregroundColor(.mint)

                        HStack {
                            TextField("Resolver DNS", text: vm.resolverText)
                                .textFieldStyle(PlainTextFieldStyle())
                                .foregroundColor(.text)
                                .padding(12).background(Theme.bg).cornerRadius(12)
                            TextField("Port", text: vm.resolverPortText)
                                .textFieldStyle(PlainTextFieldStyle())
                                .foregroundColor(.text)
                                .padding(12).background(Theme.bg).cornerRadius(12)
                                .frame(width: 90)
                        }

                        PrimaryButton(title: "Cek DNS resolver (TXT google.com)", action: checkDns)
                        PrimaryButton(title: "Cek DNS bawaan operator", action: checkOperatorDns)

                        if let text = dnsCheckText {
                            Text(text)
                                .font(.system(size: 13))
                                .foregroundColor(dnsCheckColor)
                                .frame(maxWidth: .infinity, alignment: .leading)
                                .padding(12).background(Theme.bg).cornerRadius(12)
                        }
                    }
                    .padding()
                    .background(Theme.card)
                    .cornerRadius(22)
                }
            }
            .padding()
        }
        .onAppear { vm.applyResolver(entry: vm.store.current) }
    }

    private func checkDns() {
        if checkingDns { return }
        checkingDns = true
        dnsCheckText = "Mengirim query TXT ke \(vm.resolverText):\(vm.resolverPortText) …"
        dnsCheckColor = .muted
        let host = vm.resolverText.trimmingCharacters(in: .whitespacesAndNewlines)
        guard let port = Int(vm.resolverPortText.trimmingCharacters(in: .whitespacesAndNewlines)) else {
            dnsCheckText = "Port resolver harus angka"
            dnsCheckColor = .red
            checkingDns = false
            return
        }
        DnsCheck.run(host: host, port: port) { result in
            DispatchQueue.main.async {
                checkingDns = false
                dnsCheckColor = result.ok ? .mint : .red
                dnsCheckText = "Resolver \(host):\(port)\n\(result.detail)"
            }
        }
    }

    private func checkOperatorDns() {
        OperatorDns.detect { servers in
            DispatchQueue.main.async {
                if servers.isEmpty {
                    dnsCheckText = "Tidak ada DNS aktif terdeteksi di jaringan"
                    dnsCheckColor = .amber
                    return
                }
                operatorDns = servers
                operatorStatus = servers.map { _ in "cek…" }
                selectedOperator = 0
                // auto-check each
                for (i, ip) in servers.enumerated() {
                    DnsCheck.run(host: ip, port: 53) { r in
                        DispatchQueue.main.async {
                            operatorStatus[ip] = r.detail
                        }
                    }
                }
            }
        }
    }
}
