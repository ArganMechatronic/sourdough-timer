import Foundation
import UserNotifications
import CrumbCore

@MainActor
final class BakeNotificationManager {
    static let shared = BakeNotificationManager()

    private let center = UNUserNotificationCenter.current()
    private let feedReminderId = "crumb-daily-feed-reminder"

    private init() {}

    func requestAuthorization() async -> Bool {
        do {
            return try await center.requestAuthorization(options: [.alert, .sound, .badge])
        } catch {
            return false
        }
    }

    func scheduleAlarms(for bake: BakeSession, lang: AppLanguage, muted: Bool, nowMs: Int64 = BakeSession.currentEpochMs()) {
        cancelAlarms(forBakeId: bake.id)
        guard bake.status == .running, let startMs = bake.startTimestamp else { return }

        let timings = bake.currentTimings(nowMs: nowMs)
        switch bake.bakeStage {
        case .preparation:
            let triggerMs = startMs + BakeConstants.autolyseDurationMs
            scheduleOne(
                id: identifier(bake.id, "autolyse"),
                title: lang == .fr ? "Autolyse terminée !" : "Autolyse complete!",
                body: bake.displayName(lang),
                fireAtMs: triggerMs,
                muted: muted,
                timeSensitive: true
            )
        case .bulkFermentation:
            let steps = bake.scaledBulkSteps(nowMs: nowMs)
            for step in steps where !bake.checkedIds.contains(step.id) && !bake.triggeredIds.contains(step.id) {
                let fireMs = startMs + step.offsetMs
                let title = step.id == BakeConstants.finalBulkStepId
                    ? (lang == .fr ? "Fin de fermentation !" : "Bulk fermentation complete!")
                    : (lang == .fr ? "\(step.nameFr) — C'est le moment !" : "\(step.nameEn) — Time to fold!")
                scheduleOne(
                    id: identifier(bake.id, "bulk-\(step.id)"),
                    title: title,
                    body: "\(bake.displayName(lang)) • \(step.offsetLabel)",
                    fireAtMs: fireMs,
                    muted: muted,
                    timeSensitive: true
                )
            }
        case .firstShaping:
            let fireMs = startMs + timings.firstShapingDurationMs
            scheduleOne(
                id: identifier(bake.id, "shaping"),
                title: lang == .fr ? "Façonnage terminé !" : "Shaping rest complete!",
                body: bake.displayName(lang),
                fireAtMs: fireMs,
                muted: muted,
                timeSensitive: true
            )
        case .coldProof:
            break
        case .baking:
            let closedEnd = startMs + timings.ovenPhaseEndOffsetMs(.closed)
            let openEnd = startMs + timings.ovenPhaseEndOffsetMs(.open)
            let upsideEnd = startMs + timings.ovenPhaseEndOffsetMs(.upsideDown)
            let overtimeEnd = upsideEnd + BakeConstants.ovenOvertimeDelayMs

            scheduleOne(
                id: identifier(bake.id, "oven-closed"),
                title: lang == .fr ? "Fin cuisson à couvert !" : "Covered bake complete!",
                body: "\(bake.displayName(lang)) • \(timings.openOvenTempC)°C",
                fireAtMs: closedEnd,
                muted: muted,
                timeSensitive: true
            )
            scheduleOne(
                id: identifier(bake.id, "oven-open"),
                title: lang == .fr ? "Fin cuisson à découvert !" : "Uncovered bake complete!",
                body: "\(bake.displayName(lang)) • \(timings.upsideDownTempC)°C",
                fireAtMs: openEnd,
                muted: muted,
                timeSensitive: true
            )
            scheduleOne(
                id: identifier(bake.id, "oven-final"),
                title: lang == .fr ? "Cuisson finale terminée !" : "Final bake complete!",
                body: bake.displayName(lang),
                fireAtMs: upsideEnd,
                muted: muted,
                timeSensitive: true
            )
            scheduleOne(
                id: identifier(bake.id, "oven-overtime"),
                title: lang == .fr ? "Pain encore au four !" : "Bread still in the oven!",
                body: lang == .fr ? "Sécurité +3 min — sors le pain !" : "Safety check +3m — take bread out!",
                fireAtMs: overtimeEnd,
                muted: false,
                timeSensitive: true
            )
        case .completed:
            let fireMs = startMs + timings.coolingDurationMs
            scheduleOne(
                id: identifier(bake.id, "cooling"),
                title: lang == .fr ? "Pain refroidi — prêt à trancher !" : "Bread cooled — ready to slice!",
                body: bake.displayName(lang),
                fireAtMs: fireMs,
                muted: muted,
                timeSensitive: false
            )
        }
    }

    func cancelAlarms(forBakeId bakeId: String) {
        let prefix = "crumb-\(bakeId)-"
        let center = self.center
        center.getPendingNotificationRequests { requests in
            let ids = requests.map(\.identifier).filter { $0.hasPrefix(prefix) }
            if !ids.isEmpty {
                center.removePendingNotificationRequests(withIdentifiers: ids)
            }
        }
    }

    func scheduleDailyFeedReminder(enabled: Bool, hour: Int, minute: Int, lang: AppLanguage) {
        center.removePendingNotificationRequests(withIdentifiers: [feedReminderId])
        guard enabled else { return }

        var comps = DateComponents()
        comps.hour = min(max(hour, 0), 23)
        comps.minute = min(max(minute, 0), 59)

        let content = UNMutableNotificationContent()
        content.title = lang == .fr ? "Nourrir le levain" : "Feed your sourdough starter"
        content.body = lang == .fr
            ? "C'est l'heure du rafraîchi quotidien de ton levain."
            : "Time for your starter's daily refresh."
        content.sound = .default

        let trigger = UNCalendarNotificationTrigger(dateMatching: comps, repeats: true)
        let request = UNNotificationRequest(identifier: feedReminderId, content: content, trigger: trigger)
        center.add(request)
    }

    private func identifier(_ bakeId: String, _ suffix: String) -> String {
        "crumb-\(bakeId)-\(suffix)"
    }

    private func scheduleOne(
        id: String,
        title: String,
        body: String,
        fireAtMs: Int64,
        muted: Bool,
        timeSensitive: Bool
    ) {
        let nowMs = BakeSession.currentEpochMs()
        let delaySec = TimeInterval(fireAtMs - nowMs) / 1000.0
        guard delaySec > 1.0 else { return }

        let content = UNMutableNotificationContent()
        content.title = title
        content.body = body
        content.sound = muted ? nil : .default
        if #available(iOS 15.0, *) {
            content.interruptionLevel = timeSensitive ? .timeSensitive : .active
        }

        let trigger = UNTimeIntervalNotificationTrigger(timeInterval: delaySec, repeats: false)
        let request = UNNotificationRequest(identifier: id, content: content, trigger: trigger)
        center.add(request)
    }
}
