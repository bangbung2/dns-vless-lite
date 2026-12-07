import SwiftUI

@main
struct DNSVLESSLiteApp: App {
    @StateObject private var vm = AppViewModel()

    var body: some Scene {
        WindowGroup {
            ContentView()
                .environmentObject(vm)
                .preferredColorScheme(.dark)
        }
    }
}

struct ContentView: View {
    @EnvironmentObject var vm: AppViewModel

    var body: some View {
        VStack {
            switch vm.tab {
            case 0: HomeView(vm: vm)
            case 1: ProfilesView(vm: vm)
            default: LogsView(vm: vm)
            }
            Spacer(minLength: 8)
            HStack {
                PrimaryButton(title: "Beranda", primary: vm.tab == 0) { vm.tab = 0 }
                PrimaryButton(title: "Profil", primary: vm.tab == 1) { vm.tab = 1 }
                PrimaryButton(title: "Log", primary: vm.tab == 2) { vm.tab = 2 }
            }
            .padding(.horizontal, 12).padding(.bottom, 8)
            .background(Theme.card)
        }
        .background(Theme.bg)
    }
}
