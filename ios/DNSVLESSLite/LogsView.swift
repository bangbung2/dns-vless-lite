import SwiftUI

struct LogsView: View {
    @ObservedObject var vm: AppViewModel

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 14) {
                SectionHeader(title: "Log & diagnostik", subtitle: "Status, diperbarui otomatis")

                VStack(alignment: .leading, spacing: 8) {
                    Text("STATUS VPN").font(.system(size: 10, weight: .bold)).foregroundColor(.blue)
                    Text(vm.statusText).font(.system(size: 16, weight: .bold)).foregroundColor(.text)
                    Text(vm.sessionNotice).font(.system(size: 12)).foregroundColor(.muted)
                    PrimaryButton(title: "Salin semua diagnostik", primary: true) { vm.copyDiagnostics() }
                    PrimaryButton(title: "Cek update apk", action: vm.checkUpdate)
                }
                .padding()
                .background(Theme.card)
                .cornerRadius(22)

                VStack(alignment: .leading, spacing: 8) {
                    Text("ARTI WARNA").font(.system(size: 10, weight: .bold)).foregroundColor(.muted)
                    legend("● OK — pemeriksaan berhasil", .mint)
                    legend("● TUNGGU / PERINGATAN — proses atau perlu diperiksa", .amber)
                    legend("● GAGAL — pemeriksaan atau koneksi gagal", .red)
                    legend("● INFO — konfigurasi dan statistik", .blue)
                }
                .padding()
                .background(Theme.card)
                .cornerRadius(22)

                VStack(alignment: .leading, spacing: 8) {
                    Text("DETAIL TEKNIS").font(.system(size: 11, weight: .bold)).foregroundColor(.blue)
                    Text(vm.statsText)
                        .font(.system(size: 13)).foregroundColor(.text)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .padding(12).background(Theme.bg).cornerRadius(12)
                        .fixedSize(horizontal: false, vertical: true)
                }
                .padding()
                .background(Theme.card)
                .cornerRadius(22)
            }
            .padding()
        }
    }

    private func legend(_ text: String, _ color: Color) -> some View {
        HStack {
            Text("●").foregroundColor(color).font(.system(size: 12))
            Text(text).font(.system(size: 13)).foregroundColor(.text)
        }
    }
}
