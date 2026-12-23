import SwiftUI

@main
struct DustHunterApp: App {
    @StateObject private var store = DashboardStore()

    var body: some Scene {
        WindowGroup {
            Group {
                if store.isConnected {
                    DashboardView(store: store)
                } else {
                    ConnectionView(store: store)
                }
            }
            .preferredColorScheme(.dark)
        }
    }
}