import SwiftUI
import CrumbCore

@main
struct CrumbApp: App {
    @State private var store = AppStateStore()

    var body: some Scene {
        WindowGroup {
            ContentView(store: store)
                .task {
                    BakeNotificationManager.shared.registerCategories(lang: store.state.lang)
                    BakeNotificationManager.shared.onAlarmAction = { actionId, bakeId, _ in
                        let targetId = bakeId.isEmpty ? nil : bakeId
                        switch actionId {
                        case BakeNotificationManager.ackActionId:
                            store.acknowledgeActiveAlert(bakeId: targetId)
                        case BakeNotificationManager.silenceActionId:
                            store.silenceActiveAlert(bakeId: targetId)
                        case BakeNotificationManager.fedActionId:
                            store.showToast(store.strings.feedReminderFedAction)
                        default:
                            break
                        }
                    }
                    store.startBackgroundLoops()
                    _ = await BakeNotificationManager.shared.requestAuthorization()
                }
        }
    }
}
