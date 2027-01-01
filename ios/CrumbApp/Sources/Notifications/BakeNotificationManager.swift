import Foundation
import UserNotifications
import CrumbCore

@MainActor
final class BakeNotificationManager: NSObject, UNUserNotificationCenterDelegate {
    static let shared = BakeNotificationManager()

    static let bakeAlarmCategoryId = "CRUMB_BAKE_ALARM"
    static let feedReminderCategoryId = "CRUMB_FEED_REMINDER"
    static let ackActionId = "CRUMB_ACTION_DONE"
    static let silenceActionId = "CRUMB_ACTION_SILENCE"
    static let fedActionId = "CRUMB_ACTION_FED"

    static let alarmSuffixes: [String] = [
        "autolyse",
        "bulk-1",
        "bulk-2",
        "bulk-3",
        "bulk-4",
        "bulk-5",
        "bulk-6",
        "bulk-7",
        "shaping",
        "oven-closed",
        "oven-open",
        "oven-final",
        "oven-overtime",
        "cooling"
    ]

    private let center = UNUserNotificationCenter.current()
    private let feedReminderId = "crumb-daily-feed-reminder"

    var onAlarmAction: ((_ actionId: String, _ bakeId: String, _ alertId: Int?) -> Void)?

    private override init() {
        super.init()
        center.delegate = self
        registerCategories(lang: .en)
    }

    static func alarmIdentifiers(forBakeId bakeId: String) -> [String] {
        alarmSuffixes.map { "crumb-\(bakeId)-\($0)" }
    }

    static func overtimeIdentifier(forBakeId bakeId: String) -> String {
        "crumb-\(bakeId)-oven-overtime"
    }

    func registerCategories(lang: AppLanguage) {
        let strings = CrumbStrings.forLang(lang)
        let ackAction = UNNotificationAction(
            identifier: Self.ackActionId,
            title: strings.ackBtn,
            options: []
        )
        let silenceAction = UNNotificationAction(
            identifier: Self.silenceActionId,
            title: strings.silenceBtn,
            options: []
        )
        let bakeCategory = UNNotificationCategory(
            identifier: Self.bakeAlarmCategoryId,
            actions: [ackAction, silenceAction],
            intentIdentifiers: [],
            options: []
        )

        let fedAction = UNNotificationAction(
            identifier: Self.fedActionId,
            title: strings.feedReminderFedAction,
            options: []
        )
        let feedCategory = UNNotificationCategory(
            identifier: Self.feedReminderCategoryId,
            actions: [fedAction],
            intentIdentifiers: [],
            options: []
        )

        center.setNotificationCategories([bakeCategory, feedCategory])
    }

    func requestAuthorization() async -> Bool {
        do {
            return try await center.requestAuthorization(options: [.alert, .sound, .badge])
        } catch {
            return false
        }
    }

    func scheduleAlarms(for bake: BakeSession, lang: AppLanguage, muted: Bool, nowMs: Int64 = BakeSession.currentEpochMs()) {
        cancelAlarms(forBakeId: bake.id)
        guard let startMs = bake.startTimestamp else { return }

        let allowBakingOvertimeOnly = bake.bakeStage == .baking &&
            bake.status == .finished &&
            !bake.checkedIds.contains(BakeConstants.targetIdOvenUpsideDown)
        guard bake.status == .running || allowBakingOvertimeOnly else { return }

        let strings = CrumbStrings.forLang(lang)
        let timings = bake.currentTimings(nowMs: nowMs)

        switch bake.bakeStage {
        case .preparation:
            let targetId = BakeConstants.targetIdAutolyse
            if !bake.checkedIds.contains(targetId) && !bake.triggeredIds.contains(targetId) {
                let triggerMs = startMs + BakeConstants.autolyseDurationMs
                scheduleOne(
                    id: identifier(bake.id, "autolyse"),
                    title: strings.alertAutolyseTitle,
                    body: bake.displayName(lang),
                    fireAtMs: triggerMs,
                    nowMs: nowMs,
                    muted: muted,
                    timeSensitive: true,
                    bakeId: bake.id,
                    alertId: targetId
                )
            }

        case .bulkFermentation:
            let steps = bake.scaledBulkSteps(nowMs: nowMs)
            for step in steps where !bake.checkedIds.contains(step.id) && !bake.triggeredIds.contains(step.id) {
                let fireMs = startMs + step.offsetMs
                let title = step.id == BakeConstants.finalBulkStepId
                    ? strings.alertFinalTitle
                    : strings.alertStepTitle(step.name(lang))
                scheduleOne(
                    id: identifier(bake.id, "bulk-\(step.id)"),
                    title: title,
                    body: "\(bake.displayName(lang)) • \(step.offsetLabel)",
                    fireAtMs: fireMs,
                    nowMs: nowMs,
                    muted: muted,
                    timeSensitive: true,
                    bakeId: bake.id,
                    alertId: step.id
                )
            }

        case .firstShaping:
            let targetId = BakeConstants.targetIdFirstShaping
            if !bake.checkedIds.contains(targetId) && !bake.triggeredIds.contains(targetId) {
                let fireMs = startMs + timings.firstShapingDurationMs
                scheduleOne(
                    id: identifier(bake.id, "shaping"),
                    title: strings.alertFirstShapingTitle,
                    body: bake.displayName(lang),
                    fireAtMs: fireMs,
                    nowMs: nowMs,
                    muted: muted,
                    timeSensitive: true,
                    bakeId: bake.id,
                    alertId: targetId
                )
            }

        case .coldProof:
            break

        case .baking:
            if bake.status == .running {
                let closedId = BakeConstants.targetIdOvenClosed
                if !bake.checkedIds.contains(closedId) && !bake.triggeredIds.contains(closedId) {
                    scheduleOne(
                        id: identifier(bake.id, "oven-closed"),
                        title: strings.alertOvenClosedTitle,
                        body: "\(bake.displayName(lang)) • \(timings.openOvenTempC)°C",
                        fireAtMs: startMs + timings.ovenPhaseEndOffsetMs(.closed),
                        nowMs: nowMs,
                        muted: muted,
                        timeSensitive: true,
                        bakeId: bake.id,
                        alertId: closedId
                    )
                }

                let openId = BakeConstants.targetIdOvenOpen
                if !bake.checkedIds.contains(openId) && !bake.triggeredIds.contains(openId) {
                    scheduleOne(
                        id: identifier(bake.id, "oven-open"),
                        title: strings.alertOvenOpenTitle,
                        body: "\(bake.displayName(lang)) • \(timings.upsideDownTempC)°C",
                        fireAtMs: startMs + timings.ovenPhaseEndOffsetMs(.open),
                        nowMs: nowMs,
                        muted: muted,
                        timeSensitive: true,
                        bakeId: bake.id,
                        alertId: openId
                    )
                }

                let finalId = BakeConstants.targetIdOvenUpsideDown
                if !bake.checkedIds.contains(finalId) && !bake.triggeredIds.contains(finalId) {
                    scheduleOne(
                        id: identifier(bake.id, "oven-final"),
                        title: strings.alertOvenUpsideDownTitle,
                        body: bake.displayName(lang),
                        fireAtMs: startMs + timings.ovenPhaseEndOffsetMs(.upsideDown),
                        nowMs: nowMs,
                        muted: muted,
                        timeSensitive: true,
                        bakeId: bake.id,
                        alertId: finalId
                    )
                }
            }

            let overtimeId = BakeConstants.targetIdOvenOvertime
            if !bake.checkedIds.contains(BakeConstants.targetIdOvenUpsideDown) &&
                !bake.checkedIds.contains(overtimeId) &&
                !bake.triggeredIds.contains(overtimeId) {
                let overtimeEnd = startMs + timings.totalBakingDurationMs + BakeConstants.ovenOvertimeDelayMs
                scheduleOne(
                    id: Self.overtimeIdentifier(forBakeId: bake.id),
                    title: strings.alertOvenOvertimeTitle,
                    body: strings.ovenOvertimeBannerSub(BakeConstants.ovenOvertimeMinutes),
                    fireAtMs: overtimeEnd,
                    nowMs: nowMs,
                    muted: false,
                    timeSensitive: true,
                    bakeId: bake.id,
                    alertId: overtimeId
                )
            }

        case .completed:
            let targetId = BakeConstants.targetIdCooling
            if !bake.checkedIds.contains(targetId) && !bake.triggeredIds.contains(targetId) {
                let fireMs = startMs + timings.coolingDurationMs
                scheduleOne(
                    id: identifier(bake.id, "cooling"),
                    title: strings.alertCoolingTitle,
                    body: bake.displayName(lang),
                    fireAtMs: fireMs,
                    nowMs: nowMs,
                    muted: muted,
                    timeSensitive: false,
                    bakeId: bake.id,
                    alertId: targetId
                )
            }
        }
    }

    func cancelAlarms(forBakeId bakeId: String) {
        let knownIds = Self.alarmIdentifiers(forBakeId: bakeId)
        center.removePendingNotificationRequests(withIdentifiers: knownIds)
        center.removeDeliveredNotifications(withIdentifiers: knownIds)
    }

    func cancelOvertimeAlarm(forBakeId bakeId: String) {
        let id = Self.overtimeIdentifier(forBakeId: bakeId)
        center.removePendingNotificationRequests(withIdentifiers: [id])
        center.removeDeliveredNotifications(withIdentifiers: [id])
    }

    func scheduleDailyFeedReminder(enabled: Bool, hour: Int, minute: Int, lang: AppLanguage) {
        center.removePendingNotificationRequests(withIdentifiers: [feedReminderId])
        guard enabled else { return }

        let strings = CrumbStrings.forLang(lang)
        var comps = DateComponents()
        comps.hour = min(max(hour, 0), 23)
        comps.minute = min(max(minute, 0), 59)

        let content = UNMutableNotificationContent()
        content.title = strings.feedReminderNotifTitle
        content.body = strings.feedReminderNotifBody
        content.sound = .default
        content.categoryIdentifier = Self.feedReminderCategoryId

        let trigger = UNCalendarNotificationTrigger(dateMatching: comps, repeats: true)
        let request = UNNotificationRequest(identifier: feedReminderId, content: content, trigger: trigger)
        center.add(request)
    }

    // MARK: - UNUserNotificationCenterDelegate

    nonisolated func userNotificationCenter(
        _ center: UNUserNotificationCenter,
        willPresent notification: UNNotification,
        withCompletionHandler completionHandler: @escaping (UNNotificationPresentationOptions) -> Void
    ) {
        completionHandler([.banner, .list, .sound])
    }

    nonisolated func userNotificationCenter(
        _ center: UNUserNotificationCenter,
        didReceive response: UNNotificationResponse,
        withCompletionHandler completionHandler: @escaping () -> Void
    ) {
        let actionId = response.actionIdentifier
        let userInfo = response.notification.request.content.userInfo
        let bakeId = userInfo["bakeId"] as? String ?? ""
        let alertId = userInfo["alertId"] as? Int
        if actionId == Self.ackActionId || actionId == Self.silenceActionId || actionId == Self.fedActionId {
            Task { @MainActor in
                BakeNotificationManager.shared.onAlarmAction?(actionId, bakeId, alertId)
            }
        }
        completionHandler()
    }

    private func identifier(_ bakeId: String, _ suffix: String) -> String {
        "crumb-\(bakeId)-\(suffix)"
    }

    private func scheduleOne(
        id: String,
        title: String,
        body: String,
        fireAtMs: Int64,
        nowMs: Int64,
        muted: Bool,
        timeSensitive: Bool,
        bakeId: String,
        alertId: Int
    ) {
        let delaySec = TimeInterval(fireAtMs - nowMs) / 1000.0
        guard delaySec > 1.0 else { return }

        let content = UNMutableNotificationContent()
        content.title = title
        content.body = body
        content.sound = muted ? nil : .default
        content.categoryIdentifier = Self.bakeAlarmCategoryId
        content.userInfo = [
            "bakeId": bakeId,
            "alertId": alertId
        ]
        if #available(iOS 15.0, *) {
            content.interruptionLevel = timeSensitive ? .timeSensitive : .active
        }

        let trigger = UNTimeIntervalNotificationTrigger(timeInterval: delaySec, repeats: false)
        let request = UNNotificationRequest(identifier: id, content: content, trigger: trigger)
        center.add(request)
    }
}
