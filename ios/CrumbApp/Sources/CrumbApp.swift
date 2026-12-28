import SwiftUI
import CrumbCore

@main
struct CrumbApp: App {
    @State private var store = AppStateStore()

    var body: some Scene {
        WindowGroup {
            ContentView(store: store)
                .task {
                    store.startBackgroundLoops()
                    _ = await BakeNotificationManager.shared.requestAuthorization()
                }
        }
    }
}
