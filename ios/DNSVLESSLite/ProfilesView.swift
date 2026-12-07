import SwiftUI

struct ProfilesView: View {
    @ObservedObject var vm: AppViewModel
    @State private var showAdd = false
    @State private var showImport = false

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 14) {
                SectionHeader(title: "PROFIL", subtitle: "Akun DNSTT tersimpan terenkripsi")

                PrimaryButton(title: "+ Tambah profil DNSTT", primary: true, action: { showAdd = true })
                PrimaryButton(title: "Impor profil", action: { showImport = true })

                ForEach(vm.store.entries) { entry in
                    VStack(alignment: .leading, spacing: 10) {
                        HStack {
                            VStack(alignment: .leading, spacing: 4) {
                                Text(entry.name)
                                    .font(.system(size: 16, weight: .bold))
                                    .foregroundColor(.text)
                                Text(entry.settings.profile.domain)
                                    .font(.system(size: 12))
                                    .foregroundColor(.muted)
                            }
                            Spacer()
                            if vm.store.selected == entry.id.uuidString {
                                Text("●").foregroundColor(.mint).font(.system(size: 14))
                            }
                        }
                        HStack(spacing: 8) {
                            PrimaryButton(title: "Pilih", primary: true, action: { vm.choose(entry) })
                            PrimaryButton(title: "Edit", action: { showAdd = true; vm.editing = entry })
                            PrimaryButton(title: "Export", action: { vm.export(entry) })
                            PrimaryButton(title: "Hapus", action: { vm.remove(entry) })
                        }
                    }
                    .padding()
                    .background(Theme.card)
                    .cornerRadius(16)
                }

                if vm.store.entries.isEmpty {
                    Text("Belum ada profil. Tambahkan atau impor dari backup.")
                        .font(.system(size: 13)).foregroundColor(.muted)
                        .frame(maxWidth: .infinity, alignment: .center)
                        .padding()
                }
            }
            .padding()
        }
        .sheet(isPresented: $showAdd) {
            ProfileEditView(vm: vm, entry: vm.editing)
        }
        .sheet(isPresented: $showImport) {
            ImportView(vm: vm)
        }
    }
}

struct ProfileEditView: View {
    @ObservedObject var vm: AppViewModel
    let entry: ProfileStore.Entry?
    @State private var name = ""
    @State private var uuid = ""
    @State private var server = ""
    @State private var serverPort = "53"
    @State private var domain = ""
    @State private var dns = "1.1.1.1"
    @State private var dnsPort = "53"
    @State private var qtype = "NULL"
    @State private var mode = "2"
    @State private var error: String?

    private let qtypes = ["NULL","TXT","SPF","URI","CAA","DNSKEY","AAAA"]

    var body: some View {
        NavigationView {
            ScrollView {
                VStack(spacing: 12) {
                    TextField("Nama profil", text: $name).textFieldStyle(PlainTextFieldStyle()).padding(12).background(Theme.bg).cornerRadius(12)
                    TextField("UUID VLESS", text: $uuid).textFieldStyle(PlainTextFieldStyle()).padding(12).background(Theme.bg).cornerRadius(12)
                    HStack {
                        TextField("Server", text: $server).textFieldStyle(PlainTextFieldStyle()).padding(12).background(Theme.bg).cornerRadius(12)
                        TextField("Port", text: $serverPort).textFieldStyle(PlainTextFieldStyle()).padding(12).background(Theme.bg).cornerRadius(12).frame(width: 90)
                    }
                    TextField("Domain tunnel", text: $domain).textFieldStyle(PlainTextFieldStyle()).padding(12).background(Theme.bg).cornerRadius(12)
                    HStack {
                        TextField("Resolver DNS", text: $dns).textFieldStyle(PlainTextFieldStyle()).padding(12).background(Theme.bg).cornerRadius(12)
                        TextField("Port", text: $dnsPort).textFieldStyle(PlainTextFieldStyle()).padding(12).background(Theme.bg).cornerRadius(12).frame(width: 90)
                    }
                    Picker("QTYPE", selection: $qtype) {
                        ForEach(qtypes, id: \.self) { Text($0).foregroundColor(.text) }
                    }.pickerStyle(MenuPickerStyle()).padding(12).background(Theme.bg).cornerRadius(12)
                    Picker("Mode sesi", selection: $mode) {
                        Text("1").foregroundColor(.text).tag("1")
                        Text("2").foregroundColor(.text).tag("2")
                    }.pickerStyle(MenuPickerStyle()).padding(12).background(Theme.bg).cornerRadius(12)

                    if let error = error {
                        Text(error).font(.system(size: 13)).foregroundColor(.red).frame(maxWidth: .infinity, alignment: .leading)
                    }

                    PrimaryButton(title: "Simpan", primary: true) { save() }
                }
                .padding()
            }
            .background(Theme.bg)
            .navigationTitle(entry == nil ? "Tambah akun" : "Edit akun")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .navigationBarTrailing) { Button("Batal") { vm.sheetPresented = false } } }
        }
        .onAppear {
            if let e = entry {
                name = e.name
                uuid = e.settings.profile.uuid
                server = e.settings.profile.host
                serverPort = String(e.settings.profile.port)
                domain = e.settings.profile.domain
                dns = e.settings.profile.resolver
                dnsPort = "53"
                qtype = e.settings.qtype
                mode = String(e.settings.smux)
            }
        }
    }

    private func save() {
        do {
            let resolved = try AccountFields.resolver(dns: dns, dnsPort: dnsPort)
            let uri = "dnstt://\(uuid)@\(server):\(serverPort)?protocol=vless&domain=\(domain.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? "")&dns=\(resolved.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? "")&qtype=\(qtype)&transport=udp&utls=none"
            let profile = try DnsProfileParser.parse(uri)
            let settings = ProfileStore.Settings(uri: uri, qtype: qtype, resolver: resolved,
                                                 smux: Int(mode) ?? 2, performance: false, profile: profile)
            let id = entry?.id ?? UUID()
            let newEntry = ProfileStore.Entry(id: id, name: name.isEmpty ? "Profil" : name, settings: settings)
            if let e = entry { vm.store.update(newEntry) } else { vm.store.add(newEntry) }
            vm.saveStore()
            vm.sheetPresented = false
        } catch {
            error = error as? ProfileError != nil ? (error as! ProfileError).errorDescription : "Periksa kolom akun dan QTYPE"
        }
    }
}

struct ImportView: View {
    @ObservedObject var vm: AppViewModel
    @State private var text = ""
    @State private var error: String?

    var body: some View {
        NavigationView {
            ScrollView {
                VStack(spacing: 12) {
                    Text("Tempel blok backup hasil Export, atau tautan dnstt://")
                        .font(.system(size: 13)).foregroundColor(.muted)
                    TextEditor(text: $text)
                        .foregroundColor(.text)
                        .frame(minHeight: 180)
                        .padding(12).background(Theme.bg).cornerRadius(12)

                    if let error = error {
                        Text(error).font(.system(size: 13)).foregroundColor(.red)
                    }

                    PrimaryButton(title: "Impor", primary: true) { importProfile() }
                }
                .padding()
            }
            .background(Theme.bg)
            .navigationTitle("Impor profil")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .navigationBarTrailing) { Button("Batal") { vm.sheetPresented = false } } }
        }
    }

    private func importProfile() {
        let raw = text.trimmingCharacters(in: .whitespacesAndNewlines)
        if raw.isEmpty { error = "Tempel blok backup atau tautan dulu"; return }
        do {
            let link = extractLink(raw)
            let normalized = DnsProfileParser.normalize(link)
            let p = try DnsProfileParser.parse(normalized)
            let name = extractName(raw) ?? "Profil impor"
            let settings = ProfileStore.Settings(uri: normalized, qtype: p.qtype, resolver: p.resolver,
                                                 smux: 2, performance: false, profile: p)
            let entry = ProfileStore.Entry(id: UUID(), name: name, settings: settings)
            vm.store.add(entry)
            vm.saveStore()
            vm.sheetPresented = false
        } catch {
            error = (error as? ProfileError)?.errorDescription ?? "Format profil tidak valid"
        }
    }

    private func extractLink(_ raw: String) -> String {
        if let range = raw.range(of: "dnstt://") {
            let sub = raw[range.lowerBound...]
            let end = sub.firstIndex { $0.isWhitespace } ?? sub.endIndex
            return String(sub[sub.startIndex...end])
        }
        return raw
    }

    private func extractName(_ raw: String) -> String? {
        for line in raw.split(separator: "\n") {
            if line.hasPrefix("Profil:") {
                return String(line.dropFirst("Profil:".count)).trimmingCharacters(in: .whitespacesAndNewlines)
            }
        }
        return nil
    }
}
