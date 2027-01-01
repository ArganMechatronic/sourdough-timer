import Foundation
import Observation
import AudioToolbox
import UIKit
import CrumbCore

enum AppRoute: String, Codable, Sendable {
    case timeline
    case stats
    case social
}

struct PersistedAppState: Codable {
    var lang: AppLanguage = .en
    var themeMode: ThemeMode = .system
    var christmasMode: Bool = false
    var muted: Bool = false
    var feedReminderEnabled: Bool = true
    var feedReminderHour: Int = 9
    var feedReminderMinute: Int = 0
    var serverBaseUrl: String = "http://127.0.0.1:8765"
    var bakes: [BakeSession] = [BakeSession()]
    var activeBakeId: String = BakeSession.defaultBakeId
    var authToken: String? = nil
    var currentUser: CrumbUser? = nil
    var currentFamily: FamilyInfo? = nil

    enum CodingKeys: String, CodingKey {
        case lang
        case themeMode
        case christmasMode
        case muted
        case feedReminderEnabled
        case feedReminderHour
        case feedReminderMinute
        case serverBaseUrl
        case bakes
        case activeBakeId
        case authToken
        case currentUser
        case currentFamily
    }

    init(
        lang: AppLanguage = .en,
        themeMode: ThemeMode = .system,
        christmasMode: Bool = false,
        muted: Bool = false,
        feedReminderEnabled: Bool = true,
        feedReminderHour: Int = 9,
        feedReminderMinute: Int = 0,
        serverBaseUrl: String = "http://127.0.0.1:8765",
        bakes: [BakeSession] = [BakeSession()],
        activeBakeId: String = BakeSession.defaultBakeId,
        authToken: String? = nil,
        currentUser: CrumbUser? = nil,
        currentFamily: FamilyInfo? = nil
    ) {
        self.lang = lang
        self.themeMode = themeMode
        self.christmasMode = christmasMode
        self.muted = muted
        self.feedReminderEnabled = feedReminderEnabled
        self.feedReminderHour = feedReminderHour
        self.feedReminderMinute = feedReminderMinute
        self.serverBaseUrl = serverBaseUrl
        self.bakes = bakes
        self.activeBakeId = activeBakeId
        self.authToken = authToken
        self.currentUser = currentUser
        self.currentFamily = currentFamily
    }

    init(from decoder: Decoder) throws {
        let container = try decoder.container(keyedBy: CodingKeys.self)
        self.lang = try container.decodeIfPresent(AppLanguage.self, forKey: .lang) ?? .en
        self.themeMode = try container.decodeIfPresent(ThemeMode.self, forKey: .themeMode) ?? .system
        self.christmasMode = try container.decodeIfPresent(Bool.self, forKey: .christmasMode) ?? false
        self.muted = try container.decodeIfPresent(Bool.self, forKey: .muted) ?? false
        self.feedReminderEnabled = try container.decodeIfPresent(Bool.self, forKey: .feedReminderEnabled) ?? true
        self.feedReminderHour = try container.decodeIfPresent(Int.self, forKey: .feedReminderHour) ?? 9
        self.feedReminderMinute = try container.decodeIfPresent(Int.self, forKey: .feedReminderMinute) ?? 0
        self.serverBaseUrl = try container.decodeIfPresent(String.self, forKey: .serverBaseUrl) ?? "http://127.0.0.1:8765"
        self.bakes = try container.decodeIfPresent([BakeSession].self, forKey: .bakes) ?? [BakeSession()]
        self.activeBakeId = try container.decodeIfPresent(String.self, forKey: .activeBakeId) ?? BakeSession.defaultBakeId
        self.authToken = try container.decodeIfPresent(String.self, forKey: .authToken)
        self.currentUser = try container.decodeIfPresent(CrumbUser.self, forKey: .currentUser)
        self.currentFamily = try container.decodeIfPresent(FamilyInfo.self, forKey: .currentFamily)
    }
}

@MainActor
@Observable
final class AppStateStore {
    var state: PersistedAppState
    var activeRoute: AppRoute = .timeline
    var nowMs: Int64 = BakeSession.currentEpochMs()

    // Stats state
    var stats: BakeStatsResponse?
    var isLoadingStats: Bool = false
    var statsError: String?

    // Social / Leaderboard / Inspected user / Family state
    var leaderboard: LeaderboardResponse?
    var isLoadingLeaderboard: Bool = false
    var leaderboardError: String?
    var selectedLeaderboardPeriod: String = "all"

    var inspectedUserStats: UserStatsResponse?
    var isLoadingInspectedUserStats: Bool = false
    var inspectedUserStatsError: String?
    var inspectedUserStatsForbidden: Bool = false

    var familyBakes: [PersistedBakeRecord] = []
    var isLoadingFamilyBakes: Bool = false
    var familyBakesError: String?

    // Busy & feedback flags
    var isDetectingTemp: Bool = false
    var authBusy: Bool = false
    var familyActionBusy: Bool = false
    var isSyncing: Bool = false
    var isCheckingHealth: Bool = false
    var healthStatus: ServerHealthStatus?
    var healthError: String?
    var toastMessage: String?

    private let apiClient: CrumbApiClient
    private let photoStorageService: PhotoStorageService
    private let ambientTempService = AmbientTempService()
    private let googleAuthService = GoogleAuthService()
    private let storageUrl: URL
    private let enableAudioFeedback: Bool
    private var tickTask: Task<Void, Never>?
    private var familyPollTask: Task<Void, Never>?
    private var toastClearTask: Task<Void, Never>?
    private var lastBulkAutoTempCheckMsByBakeId: [String: Int64] = [:]

    init(
        apiClient: CrumbApiClient = CrumbApiClient(),
        photoStorageService: PhotoStorageService = .shared,
        storageUrl: URL? = nil,
        defaultPreferredLanguages: [String] = Locale.preferredLanguages,
        enableAudioFeedback: Bool = true
    ) {
        self.apiClient = apiClient
        self.photoStorageService = photoStorageService
        self.enableAudioFeedback = enableAudioFeedback

        if let storageUrl {
            self.storageUrl = storageUrl
        } else {
            let support = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask).first
                ?? FileManager.default.temporaryDirectory
            let dir = support.appendingPathComponent("Crumb", isDirectory: true)
            try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
            self.storageUrl = dir.appendingPathComponent("crumb_state.json")
        }

        if let data = try? Data(contentsOf: self.storageUrl),
           let decoded = try? JSONDecoder().decode(PersistedAppState.self, from: data) {
            var fixed = decoded
            if fixed.bakes.isEmpty {
                fixed.bakes = [BakeSession()]
                fixed.activeBakeId = BakeSession.defaultBakeId
            }
            self.state = fixed
        } else {
            self.state = PersistedAppState(
                lang: AppLanguage.fromLocale(preferredLanguages: defaultPreferredLanguages)
            )
        }
    }

    var strings: CrumbStrings { CrumbStrings.forLang(state.lang) }

    var activeBake: BakeSession {
        state.bakes.first(where: { $0.id == state.activeBakeId }) ?? state.bakes.first ?? BakeSession()
    }

    var isSignedIn: Bool {
        let token = state.authToken?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        return !token.isEmpty && state.currentUser != nil
    }

    func findBake(_ bakeId: String?) -> BakeSession? {
        guard let bakeId, !bakeId.isEmpty else { return activeBake }
        return state.bakes.first(where: { $0.id == bakeId })
    }

    func firstAlertingBake() -> BakeSession? {
        state.bakes.first(where: { $0.activeAlertId != nil })
    }

    func activeAlertTarget(for bake: BakeSession) -> BakeAlarmTarget? {
        guard let alertId = bake.activeAlertId else { return nil }
        return BakeWorkflow.resolveAlarmTarget(bake: bake, alertId: alertId, strings: strings, nowMs: nowMs)
    }

    func showToast(_ message: String) {
        toastClearTask?.cancel()
        toastMessage = message
        toastClearTask = Task { [weak self] in
            try? await Task.sleep(for: .seconds(3.5))
            guard let self, !Task.isCancelled else { return }
            if self.toastMessage == message {
                self.toastMessage = nil
            }
        }
    }

    func dismissToast() {
        toastClearTask?.cancel()
        toastClearTask = nil
        toastMessage = nil
    }

    func startBackgroundLoops() {
        if tickTask == nil {
            tickTask = Task { [weak self] in
                while !Task.isCancelled {
                    try? await Task.sleep(for: .milliseconds(500))
                    guard let self else { break }
                    self.onTick()
                }
            }
        }
        if familyPollTask == nil {
            familyPollTask = Task { [weak self] in
                while !Task.isCancelled {
                    try? await Task.sleep(for: .seconds(5))
                    guard let self else { break }
                    if self.isSignedIn, self.state.currentFamily != nil {
                        await self.refreshFamilyBakes(silent: true)
                    }
                }
            }
        }
    }

    func stopBackgroundLoops() {
        tickTask?.cancel()
        tickTask = nil
        familyPollTask?.cancel()
        familyPollTask = nil
        toastClearTask?.cancel()
        toastClearTask = nil
    }

    func onTick() {
        let now = BakeSession.currentEpochMs()
        nowMs = now
        checkForegroundTriggers(nowMs: now)

        for bake in state.bakes where bake.bakeStage == .bulkFermentation && bake.status == .running {
            let lastCheck = lastBulkAutoTempCheckMsByBakeId[bake.id] ?? 0
            if lastCheck == 0 {
                lastBulkAutoTempCheckMsByBakeId[bake.id] = now
            } else if now - lastCheck >= 15 * 60_000 {
                lastBulkAutoTempCheckMsByBakeId[bake.id] = now
                let bakeId = bake.id
                Task { await refreshBulkTemperature(forBakeId: bakeId) }
            }
        }
    }

    func checkForegroundTriggers(nowMs now: Int64) {
        self.nowMs = now
        for bake in state.bakes {
            checkForegroundTriggers(forBake: bake, nowMs: now)
        }
    }

    private func checkForegroundTriggers(forBake bake: BakeSession, nowMs now: Int64) {
        guard let startMs = bake.startTimestamp else { return }

        if bake.bakeStage == .baking && bake.status == .finished {
            let timings = bake.currentTimings(nowMs: now)
            let overtimeId = BakeConstants.targetIdOvenOvertime
            let overtimeTriggerAt = startMs + timings.totalBakingDurationMs + BakeConstants.ovenOvertimeDelayMs
            if now >= overtimeTriggerAt,
               !bake.checkedIds.contains(BakeConstants.targetIdOvenUpsideDown),
               !bake.checkedIds.contains(overtimeId),
               !bake.triggeredIds.contains(overtimeId) {
                updateBake(bake.id) { b in
                    guard b.bakeStage == .baking,
                          !b.checkedIds.contains(BakeConstants.targetIdOvenUpsideDown),
                          !b.triggeredIds.contains(overtimeId) else { return b }
                    var next = b
                    next.triggeredIds.insert(overtimeId)
                    next.activeAlertId = overtimeId
                    return next
                }
                playAlertChimeAndHaptic(isOvertime: true)
            }
            return
        }

        guard bake.status == .running else { return }

        switch bake.bakeStage {
        case .preparation:
            let stageDurationMs = BakeConstants.autolyseDurationMs
            let elapsed = bake.currentStageElapsedMs(nowMs: now)
            let targetId = BakeConstants.targetIdAutolyse
            guard elapsed >= stageDurationMs, !bake.triggeredIds.contains(targetId) else { return }

            let shouldNotify = !bake.checkedIds.contains(targetId)
            updateBake(bake.id) { b in
                guard b.status == .running, b.bakeStage == .preparation else { return b }
                var next = b
                next.status = .finished
                next.pausedElapsedMs = stageDurationMs
                next.triggeredIds.insert(targetId)
                if !next.checkedIds.contains(targetId) {
                    next.activeAlertId = targetId
                }
                return next
            }
            if shouldNotify {
                playAlertChimeAndHaptic(isOvertime: false)
            }

        case .bulkFermentation:
            let steps = bake.scaledBulkSteps(nowMs: now)
            let stageDurationMs = bake.currentTimings(nowMs: now).bulkDurationMs
            let elapsed = bake.currentStageElapsedMs(nowMs: now)
            let newlyDue = steps.filter { elapsed >= $0.offsetMs && !bake.triggeredIds.contains($0.id) }
            guard !newlyDue.isEmpty || elapsed >= stageDurationMs else { return }

            let latestDue = newlyDue.last
            let shouldNotify = latestDue.map { !bake.checkedIds.contains($0.id) } ?? false
            updateBake(bake.id) { b in
                guard b.status == .running, b.bakeStage == .bulkFermentation else { return b }
                var next = b
                next.triggeredIds.formUnion(newlyDue.map(\.id))
                if let latestDue, !next.checkedIds.contains(latestDue.id) {
                    next.activeAlertId = latestDue.id
                }
                if elapsed >= stageDurationMs {
                    next.status = .finished
                    next.pausedElapsedMs = stageDurationMs
                }
                return next
            }
            if shouldNotify {
                playAlertChimeAndHaptic(isOvertime: false)
            }

        case .firstShaping:
            let stageDurationMs = bake.currentStageDurationMs(nowMs: now)
            let elapsed = bake.currentStageElapsedMs(nowMs: now)
            let targetId = BakeConstants.targetIdFirstShaping
            guard elapsed >= stageDurationMs, !bake.triggeredIds.contains(targetId) else { return }

            let shouldNotify = !bake.checkedIds.contains(targetId)
            updateBake(bake.id) { b in
                guard b.status == .running, b.bakeStage == .firstShaping else { return b }
                var next = b
                next.status = .finished
                next.pausedElapsedMs = stageDurationMs
                next.triggeredIds.insert(targetId)
                if !next.checkedIds.contains(targetId) {
                    next.activeAlertId = targetId
                }
                return next
            }
            if shouldNotify {
                playAlertChimeAndHaptic(isOvertime: false)
            }

        case .baking:
            let timings = bake.currentTimings(nowMs: now)
            let stageDurationMs = timings.totalBakingDurationMs
            let elapsed = bake.currentStageElapsedMs(nowMs: now)
            let newlyDuePhases = OvenPhase.allCases.filter { phase in
                let targetId = BakeConstants.phaseTargetId(phase)
                return elapsed >= timings.ovenPhaseEndOffsetMs(phase) && !bake.triggeredIds.contains(targetId)
            }
            let livePhase = timings.ovenPhaseAtElapsedMs(elapsed)

            if newlyDuePhases.isEmpty && elapsed < stageDurationMs {
                if bake.ovenPhase != livePhase {
                    updateBake(bake.id) { b in
                        guard b.status == .running, b.bakeStage == .baking else { return b }
                        var next = b
                        next.ovenPhase = livePhase
                        return next
                    }
                }
                return
            }

            let latestPhase = newlyDuePhases.last
            let latestTargetId = latestPhase.map { BakeConstants.phaseTargetId($0) }
            let shouldNotify = latestTargetId.map { !bake.checkedIds.contains($0) } ?? false

            updateBake(bake.id) { b in
                guard b.status == .running, b.bakeStage == .baking else { return b }
                var next = b
                next.triggeredIds.formUnion(newlyDuePhases.map { BakeConstants.phaseTargetId($0) })
                if let latestTargetId, !next.checkedIds.contains(latestTargetId) {
                    next.activeAlertId = latestTargetId
                }
                if elapsed >= stageDurationMs {
                    next.ovenPhase = .upsideDown
                    next.status = .finished
                    next.pausedElapsedMs = stageDurationMs
                } else {
                    next.ovenPhase = livePhase
                }
                return next
            }
            if shouldNotify {
                playAlertChimeAndHaptic(isOvertime: false)
            }

        case .completed:
            let stageDurationMs = bake.currentStageDurationMs(nowMs: now)
            let elapsed = bake.currentStageElapsedMs(nowMs: now)
            let targetId = BakeConstants.targetIdCooling
            guard elapsed >= stageDurationMs, !bake.triggeredIds.contains(targetId) else { return }

            let shouldNotify = !bake.checkedIds.contains(targetId)
            updateBake(bake.id) { b in
                guard b.status == .running, b.bakeStage == .completed else { return b }
                var next = b
                next.status = .finished
                next.pausedElapsedMs = stageDurationMs
                next.triggeredIds.insert(targetId)
                if !next.checkedIds.contains(targetId) {
                    next.activeAlertId = targetId
                }
                return next
            }
            if shouldNotify {
                playAlertChimeAndHaptic(isOvertime: false)
            }

        case .coldProof:
            break
        }
    }

    private func playAlertChimeAndHaptic(isOvertime: Bool) {
        guard enableAudioFeedback else { return }
        if !state.muted || isOvertime {
            AudioServicesPlaySystemSound(1005)
            let generator = UINotificationFeedbackGenerator()
            generator.notificationOccurred(isOvertime ? .warning : .success)
        }
    }

    func persist() {
        do {
            let data = try JSONEncoder().encode(state)
            try data.write(to: storageUrl, options: [.atomic])
        } catch {
            // Keep UI responsive; ignore transient disk errors
        }
    }

    private func updateBake(_ bakeId: String, _ transform: (BakeSession) -> BakeSession) {
        state.bakes = state.bakes.map { $0.id == bakeId ? transform($0) : $0 }
        persist()
    }

    private func updateActiveBake(_ transform: (BakeSession) -> BakeSession) {
        updateBake(activeBake.id, transform)
    }

    private func scheduleNotifications(for bake: BakeSession) {
        BakeNotificationManager.shared.scheduleAlarms(
            for: bake,
            lang: state.lang,
            muted: state.muted,
            nowMs: nowMs
        )
    }

    // MARK: - Alert Ack & Silence

    func acknowledgeActiveAlert(bakeId: String? = nil) {
        let alertingBake = bakeId.flatMap { findBake($0) }
            ?? (activeBake.activeAlertId != nil ? activeBake : firstAlertingBake())
        guard let bake = alertingBake, let alertId = bake.activeAlertId else { return }

        if alertId == BakeConstants.targetIdOvenUpsideDown || alertId == BakeConstants.targetIdOvenOvertime {
            BakeNotificationManager.shared.cancelOvertimeAlarm(forBakeId: bake.id)
        }

        let now = BakeSession.currentEpochMs()
        updateBake(bake.id) { b in
            var next = b
            next.checkedIds.insert(alertId)
            next.activeAlertId = nil
            if (1...BakeConstants.bulkFoldCount).contains(alertId) {
                next.completedFoldCount = next.checkedIds.filter { (1...BakeConstants.bulkFoldCount).contains($0) }.count
            }
            return next
        }

        if bake.bakeStage == .bulkFermentation,
           bake.status == .running,
           (1...BakeConstants.bulkFoldCount).contains(alertId) {
            lastBulkAutoTempCheckMsByBakeId[bake.id] = now
            let targetId = bake.id
            Task { await refreshBulkTemperature(forBakeId: targetId) }
        }

        syncIfSharedWithFamily(bakeId: bake.id)
        showToast(strings.toastStepAck)
    }

    func silenceActiveAlert(bakeId: String? = nil) {
        let alertingBake = bakeId.flatMap { findBake($0) }
            ?? (activeBake.activeAlertId != nil ? activeBake : firstAlertingBake())
        guard let bake = alertingBake, bake.activeAlertId != nil else { return }

        updateBake(bake.id) { b in
            var next = b
            next.activeAlertId = nil
            return next
        }
        syncIfSharedWithFamily(bakeId: bake.id)
        showToast(strings.toastSilenced)
    }

    // MARK: - Multi-bake Management

    func selectBake(_ bakeId: String) {
        guard state.bakes.contains(where: { $0.id == bakeId }) else { return }
        state.activeBakeId = bakeId
        persist()
    }

    func addNewBake() {
        guard state.bakes.count < BakeSession.maxConcurrentBakes else {
            showToast(strings.toastMaxBakes)
            return
        }
        let template = activeBake
        let slot = BakeSession.allocateNextSlot(existing: state.bakes)
        let newBake = BakeSession(
            id: "bake-\(UUID().uuidString.lowercased())",
            slot: slot,
            createdAtMs: nowMs,
            flourGrams: template.flourGrams,
            loafCount: template.loafCount,
            serverUuid: UUID().uuidString.lowercased(),
            flourMix: template.flourMix
        )
        state.bakes.append(newBake)
        state.activeBakeId = newBake.id
        persist()
        showToast(strings.toastBakeAdded(newBake.displayName(state.lang, fallbackIndex: slot + 1)))
    }

    func removeBake(_ bakeId: String) {
        guard state.bakes.count > 1,
              let targetBake = state.bakes.first(where: { $0.id == bakeId }) else { return }
        let removedName = targetBake.displayName(state.lang)
        let removedPhotoPath = targetBake.localPhotoPath

        BakeNotificationManager.shared.cancelAlarms(forBakeId: bakeId)
        lastBulkAutoTempCheckMsByBakeId.removeValue(forKey: bakeId)
        state.bakes.removeAll { $0.id == bakeId }
        if !state.bakes.contains(where: { $0.id == state.activeBakeId }) {
            state.activeBakeId = state.bakes.first?.id ?? BakeSession.defaultBakeId
        }
        persist()
        photoStorageService.deletePhoto(at: removedPhotoPath)
        showToast(strings.toastBakeRemoved(removedName))
    }

    // MARK: - Recipe & Scaling

    func setFlourGrams(_ grams: Int) {
        updateActiveBake { bake in
            guard !bake.isScalingLocked() else { return bake }
            var next = bake
            next.flourGrams = ScalingCalculator.clampFlourGrams(grams)
            return next
        }
    }

    func adjustFlourGrams(_ delta: Int) {
        setFlourGrams(activeBake.flourGrams + delta)
    }

    func setLoafCount(_ count: Int) {
        updateActiveBake { bake in
            guard !bake.isScalingLocked() else { return bake }
            var next = bake
            next.loafCount = ScalingCalculator.clampLoafCount(count)
            return next
        }
    }

    func selectFlourPreset(_ preset: FlourMixPreset) {
        updateActiveBake { bake in
            guard !bake.isScalingLocked() else { return bake }
            var next = bake
            next.flourMix = preset.toConfig()
            return next
        }
    }

    func adjustFlourPct(_ target: FlourAdjustTarget, delta: Int) {
        updateActiveBake { bake in
            guard !bake.isScalingLocked() else { return bake }
            var next = bake
            next.flourMix = next.flourMix.adjustFlourPct(target: target, deltaPct: delta)
            return next
        }
    }

    func adjustSeedPct(_ seed: SeedType, delta: Int) {
        updateActiveBake { bake in
            guard !bake.isScalingLocked() else { return bake }
            var next = bake
            next.flourMix = next.flourMix.adjustSeedPct(sku: seed.sku, deltaPct: delta)
            return next
        }
    }

    func adjustHydration(_ delta: Double) {
        updateActiveBake { bake in
            guard !bake.isScalingLocked() else { return bake }
            var next = bake
            next.flourMix = next.flourMix.adjustHydration(delta)
            return next
        }
    }

    func toggleIngredient(_ id: String) {
        updateActiveBake { bake in
            var next = bake
            if next.checkedIngredients.contains(id) {
                next.checkedIngredients.remove(id)
            } else {
                next.checkedIngredients.insert(id)
            }
            return next
        }
    }

    private func canEditTemperature(_ bake: BakeSession) -> Bool {
        !bake.isScalingLocked() || (bake.bakeStage == .bulkFermentation && bake.status != .finished)
    }

    func setAmbientTemp(_ tempC: Double) {
        let now = BakeSession.currentEpochMs()
        let bakeId = activeBake.id
        updateBake(bakeId) { bake in
            guard canEditTemperature(bake) else { return bake }
            let next = BakeWorkflow.recordBulkTemperatureChange(
                bake,
                newTempC: tempC,
                nowMs: now
            )
            if next.bakeStage == .bulkFermentation && next.status == .running {
                scheduleNotifications(for: next)
            }
            return next
        }
        syncIfSharedWithFamily(bakeId: bakeId)
    }

    func adjustAmbientTemp(delta: Double) {
        setAmbientTemp(activeBake.ambientTempC + delta)
    }

    func detectAmbientTemperature() async {
        guard canEditTemperature(activeBake), !isDetectingTemp else { return }
        isDetectingTemp = true
        defer { isDetectingTemp = false }
        await refreshBulkTemperature(forBakeId: activeBake.id, showToast: true)
    }

    func refreshBulkTemperature(forBakeId bakeId: String, showToast shouldShowToast: Bool = false) async {
        guard let reading = await ambientTempService.fetchLocalKitchenForecast() else {
            if shouldShowToast {
                showToast(strings.toastTempUnavailable)
            }
            return
        }
        let now = BakeSession.currentEpochMs()
        updateBake(bakeId) { bake in
            guard canEditTemperature(bake) else { return bake }
            let next = BakeWorkflow.recordBulkTemperatureChange(
                bake,
                newTempC: reading.estimatedKitchenTempC,
                nowMs: now,
                forecastPoints: reading.forecastPoints
            )
            if next.bakeStage == .bulkFermentation && next.status == .running {
                scheduleNotifications(for: next)
            }
            return next
        }
        syncIfSharedWithFamily(bakeId: bakeId)
        if shouldShowToast {
            let outdoorStr = Self.formatTempC(reading.outdoorTempC)
            let kitchenStr = Self.formatTempC(reading.estimatedKitchenTempC)
            showToast(strings.toastTempFromWeather(outdoor: outdoorStr, kitchen: kitchenStr))
        }
    }

    private static func formatTempC(_ tempC: Double) -> String {
        let rounded = (tempC * 10.0).rounded() / 10.0
        if rounded.truncatingRemainder(dividingBy: 1.0) == 0 {
            return "\(Int(rounded))°C"
        }
        return String(format: "%.1f°C", rounded)
    }

    // MARK: - Stage Transitions & Timers

    func startOrResumeTimer() {
        let now = BakeSession.currentEpochMs()
        nowMs = now
        let current = activeBake
        let previousStatus = current.status
        updateActiveBake { bake in
            let next: BakeSession
            switch bake.status {
            case .idle:
                next = BakeWorkflow.startStageTimer(bake, nowMs: now)
            case .paused:
                next = BakeWorkflow.resumeStageTimer(bake, nowMs: now)
            case .running, .finished:
                next = bake
            }
            scheduleNotifications(for: next)
            return next
        }
        if previousStatus == .idle {
            showToast(current.bakeStage == .bulkFermentation ? strings.toastStarted : strings.toastStageStarted)
            if current.bakeStage == .bulkFermentation {
                lastBulkAutoTempCheckMsByBakeId[current.id] = now
                let bakeId = current.id
                Task { await refreshBulkTemperature(forBakeId: bakeId) }
            }
        } else if previousStatus == .paused {
            showToast(strings.toastResumed)
        }
        syncIfSharedWithFamily(bakeId: current.id)
    }

    func pauseTimer() {
        let now = BakeSession.currentEpochMs()
        nowMs = now
        let bakeId = activeBake.id
        updateBake(bakeId) { bake in
            let next = BakeWorkflow.pauseStageTimer(bake, nowMs: now)
            BakeNotificationManager.shared.cancelAlarms(forBakeId: next.id)
            return next
        }
        showToast(strings.toastPaused)
        syncIfSharedWithFamily(bakeId: bakeId)
    }

    func resetAutolyseTimer() {
        let bakeId = activeBake.id
        guard activeBake.bakeStage == .preparation else { return }
        BakeNotificationManager.shared.cancelAlarms(forBakeId: bakeId)
        updateBake(bakeId) { bake in
            guard bake.bakeStage == .preparation else { return bake }
            var next = bake
            next.status = .idle
            next.startTimestamp = nil
            next.pausedElapsedMs = 0
            next.checkedIds = []
            next.triggeredIds = []
            next.activeAlertId = nil
            return next
        }
        syncIfSharedWithFamily(bakeId: bakeId)
    }

    func toggleBulkStep(_ stepId: Int) {
        let now = BakeSession.currentEpochMs()
        nowMs = now
        let current = activeBake
        var justChecked = false
        updateActiveBake { bake in
            var next = bake
            if next.checkedIds.contains(stepId) {
                next.checkedIds.remove(stepId)
            } else {
                next.checkedIds.insert(stepId)
                if next.activeAlertId == stepId {
                    next.activeAlertId = nil
                }
                justChecked = true
            }
            next.completedFoldCount = next.checkedIds.filter { (1...BakeConstants.bulkFoldCount).contains($0) }.count
            if next.status == .running {
                scheduleNotifications(for: next)
            }
            return next
        }
        if justChecked && current.bakeStage == .bulkFermentation && current.status == .running {
            lastBulkAutoTempCheckMsByBakeId[current.id] = now
            let bakeId = current.id
            Task { await refreshBulkTemperature(forBakeId: bakeId) }
        }
        syncIfSharedWithFamily(bakeId: current.id)
    }

    func proceedToBulk() {
        let now = BakeSession.currentEpochMs()
        let bakeId = activeBake.id
        updateBake(bakeId) { bake in
            let next = BakeWorkflow.toBulkFermentation(bake, nowMs: now)
            BakeNotificationManager.shared.cancelAlarms(forBakeId: next.id)
            return next
        }
        syncIfSharedWithFamily(bakeId: bakeId)
    }

    func proceedToFirstShaping() {
        let now = BakeSession.currentEpochMs()
        let bakeId = activeBake.id
        updateBake(bakeId) { bake in
            let next = BakeWorkflow.toFirstShaping(bake, nowMs: now)
            BakeNotificationManager.shared.cancelAlarms(forBakeId: next.id)
            return next
        }
        syncIfSharedWithFamily(bakeId: bakeId)
    }

    func proceedToColdProof() {
        let now = BakeSession.currentEpochMs()
        let bakeId = activeBake.id
        updateBake(bakeId) { bake in
            let next = BakeWorkflow.toColdProof(bake, nowMs: now)
            BakeNotificationManager.shared.cancelAlarms(forBakeId: next.id)
            return next
        }
        syncIfSharedWithFamily(bakeId: bakeId)
    }

    func startColdProofChronometer() {
        let now = BakeSession.currentEpochMs()
        nowMs = now
        let bakeId = activeBake.id
        updateBake(bakeId) { bake in
            BakeWorkflow.startStageTimer(bake, nowMs: now)
        }
        syncIfSharedWithFamily(bakeId: bakeId)
    }

    func proceedToBaking() {
        let now = BakeSession.currentEpochMs()
        let bakeId = activeBake.id
        updateBake(bakeId) { bake in
            let next = BakeWorkflow.toBaking(bake, nowMs: now)
            BakeNotificationManager.shared.cancelAlarms(forBakeId: next.id)
            return next
        }
        syncIfSharedWithFamily(bakeId: bakeId)
    }

    func splitOneLoafToBaking() {
        let now = BakeSession.currentEpochMs()
        nowMs = now
        guard state.bakes.count < BakeSession.maxConcurrentBakes else {
            showToast(strings.toastMaxBakes)
            return
        }
        guard let split = BakeWorkflow.splitOneLoafToBaking(bakes: state.bakes, bakeId: activeBake.id, nowMs: now) else {
            return
        }
        state.bakes = split.bakes
        state.activeBakeId = split.child.id
        persist()
        showToast(strings.toastLoafSplitToOven(remaining: split.parent.loafCount))

        Task {
            await syncSpecificBakes([split.parent, split.child], showToast: false)
        }
    }

    func adjustOvenPhase(_ phase: OvenPhase, deltaMin: Int) {
        let now = BakeSession.currentEpochMs()
        let bakeId = activeBake.id
        updateBake(bakeId) { bake in
            let next = BakeWorkflow.adjustOvenPhaseMinutes(bake, phase: phase, deltaMin: deltaMin, nowMs: now)
            if next.status == .running {
                scheduleNotifications(for: next)
            }
            return next
        }
        syncIfSharedWithFamily(bakeId: bakeId)
    }

    func moveToCooling() {
        let now = BakeSession.currentEpochMs()
        let bakeId = activeBake.id
        updateBake(bakeId) { bake in
            let next = BakeWorkflow.toCooling(bake, nowMs: now)
            scheduleNotifications(for: next)
            return next
        }
        showToast(strings.toastStageStarted)
        syncIfSharedWithFamily(bakeId: bakeId)
    }

    func finishBake() {
        let now = BakeSession.currentEpochMs()
        let bakeId = activeBake.id
        updateBake(bakeId) { bake in
            let next = BakeWorkflow.toFinished(bake, nowMs: now)
            BakeNotificationManager.shared.cancelAlarms(forBakeId: next.id)
            return next
        }
        syncIfSharedWithFamily(bakeId: bakeId)
    }

    func updateBakeName(_ name: String) {
        updateActiveBake { bake in
            var next = bake
            next.name = name
            return next
        }
    }

    // MARK: - Loaf Photos

    func attachLoafPhoto(imageData: Data) {
        let bake = activeBake
        let ensuredUuid = ensureServerUuid(forBakeId: bake.id)
        let oldPath = bake.localPhotoPath
        guard let savedPath = photoStorageService.savePhoto(data: imageData, bakeUuid: ensuredUuid) else {
            showToast(strings.toastPhotoError)
            return
        }
        updateBake(bake.id) { b in
            var next = b
            next.localPhotoPath = savedPath
            next.photoSynced = false
            return next
        }
        if let oldPath, !oldPath.isEmpty, oldPath != savedPath {
            photoStorageService.deletePhoto(at: oldPath)
        }
        showToast(strings.toastPhotoAttached)
    }

    func attachLoafPhoto(image: UIImage) {
        let bake = activeBake
        let ensuredUuid = ensureServerUuid(forBakeId: bake.id)
        let oldPath = bake.localPhotoPath
        guard let savedPath = photoStorageService.savePhoto(image: image, bakeUuid: ensuredUuid) else {
            showToast(strings.toastPhotoError)
            return
        }
        updateBake(bake.id) { b in
            var next = b
            next.localPhotoPath = savedPath
            next.photoSynced = false
            return next
        }
        if let oldPath, !oldPath.isEmpty, oldPath != savedPath {
            photoStorageService.deletePhoto(at: oldPath)
        }
        showToast(strings.toastPhotoAttached)
    }

    func clearLoafPhoto() {
        let bake = activeBake
        let oldPath = bake.localPhotoPath
        updateBake(bake.id) { b in
            var next = b
            next.localPhotoPath = nil
            next.photoSynced = false
            return next
        }
        photoStorageService.deletePhoto(at: oldPath)
        showToast(strings.toastPhotoRemoved)
    }

    func loadLocalPhotoImage(at path: String?) -> UIImage? {
        photoStorageService.loadImage(at: path)
    }

    func fetchBakePhotoBytes(pathOrUrl: String) async throws -> Data {
        try await apiClient.fetchBakePhotoBytes(
            baseUrl: state.serverBaseUrl,
            pathOrUrl: pathOrUrl,
            token: state.authToken
        )
    }

    /// Done-step bug fix: clears bake name (`name = ""`), deletes local photo, and returns to `.timeline`.
    func startNewBakeAfterCompletion() {
        let now = BakeSession.currentEpochMs()
        let bake = activeBake
        let oldPhotoPath = bake.localPhotoPath
        BakeNotificationManager.shared.cancelAlarms(forBakeId: bake.id)
        lastBulkAutoTempCheckMsByBakeId.removeValue(forKey: bake.id)
        updateBake(bake.id) { b in
            b.afterReset(nowMs: now)
        }
        photoStorageService.deletePhoto(at: oldPhotoPath)
        activeRoute = .timeline
    }

    func resetActiveBake() {
        startNewBakeAfterCompletion()
        showToast(strings.toastReset)
    }

    // MARK: - Settings

    func setLanguage(_ lang: AppLanguage) {
        state.lang = lang
        persist()
        BakeNotificationManager.shared.registerCategories(lang: lang)
        BakeNotificationManager.shared.scheduleDailyFeedReminder(
            enabled: state.feedReminderEnabled,
            hour: state.feedReminderHour,
            minute: state.feedReminderMinute,
            lang: lang
        )
    }

    func setThemeMode(_ mode: ThemeMode) {
        state.themeMode = mode
        persist()
    }

    func setChristmasMode(_ enabled: Bool) {
        state.christmasMode = enabled
        persist()
    }

    func setMuted(_ muted: Bool) {
        state.muted = muted
        persist()
        scheduleNotifications(for: activeBake)
    }

    func setServerBaseUrl(_ rawUrl: String) {
        state.serverBaseUrl = CrumbApiClient.normalizeBaseUrl(rawUrl)
        healthStatus = nil
        healthError = nil
        persist()
        showToast(strings.toastServerSaved)
    }

    func setFeedReminder(enabled: Bool, hour: Int, minute: Int) {
        let safeHour = min(max(hour, 0), 23)
        let safeMinute = min(max(minute, 0), 59)
        state.feedReminderEnabled = enabled
        state.feedReminderHour = safeHour
        state.feedReminderMinute = safeMinute
        persist()
        BakeNotificationManager.shared.scheduleDailyFeedReminder(
            enabled: enabled,
            hour: safeHour,
            minute: safeMinute,
            lang: state.lang
        )
        if enabled {
            let hhmm = String(format: "%02d:%02d", safeHour, safeMinute)
            showToast(strings.toastFeedReminderSaved(hhmm))
        } else {
            showToast(strings.toastFeedReminderDisabled)
        }
    }

    // MARK: - Server Sync, Restore & Stats

    func checkServerHealth(customUrl: String? = nil) async {
        let url = customUrl.map(CrumbApiClient.normalizeBaseUrl) ?? state.serverBaseUrl
        isCheckingHealth = true
        healthError = nil
        defer { isCheckingHealth = false }
        do {
            healthStatus = try await apiClient.checkHealth(baseUrl: url)
        } catch {
            healthStatus = nil
            healthError = describeError(error)
        }
    }

    func syncActiveBake() async {
        await syncSpecificBakes([activeBake], showToast: true)
    }

    func syncAllBakes() async {
        await syncSpecificBakes(state.bakes, showToast: true)
    }

    @discardableResult
    private func ensureServerUuid(forBakeId bakeId: String) -> String {
        if let existing = findBake(bakeId)?.serverUuid.trimmingCharacters(in: .whitespacesAndNewlines),
           !existing.isEmpty {
            return existing
        }
        let generated = UUID().uuidString.lowercased()
        updateBake(bakeId) { b in
            var next = b
            if next.serverUuid.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                next.serverUuid = generated
            }
            return next
        }
        return generated
    }

    func syncSpecificBakes(_ targets: [BakeSession], showToast shouldShowToast: Bool = true) async {
        guard !targets.isEmpty else { return }
        isSyncing = true
        defer { isSyncing = false }

        let ensuredTargets = targets.map { t -> BakeSession in
            let uuid = ensureServerUuid(forBakeId: t.id)
            var copy = findBake(t.id) ?? t
            copy.serverUuid = uuid
            return copy
        }

        for target in ensuredTargets {
            updateBake(target.id) { b in
                var next = b
                next.syncStatus = .syncing
                next.lastSyncError = nil
                return next
            }
        }

        let now = BakeSession.currentEpochMs()
        let payloads = ensuredTargets.map {
            BakeSyncPayload.from(bake: $0, lang: state.lang, nowMs: now, includeExpectedVersion: false)
        }

        do {
            let response = try await apiClient.syncBakes(
                baseUrl: state.serverBaseUrl,
                payloads: payloads,
                token: state.authToken
            )
            let byUuid = Dictionary(uniqueKeysWithValues: response.bakes.map { ($0.bakeUuid, $0) })
            var firstPhotoError: String?

            for target in ensuredTargets {
                let remote = byUuid[target.serverUuid]
                var photoSynced = target.photoSynced
                var syncStatus: BakeSyncStatus = .synced
                var syncErr: String? = nil

                if let photoPath = target.localPhotoPath?.trimmingCharacters(in: .whitespacesAndNewlines),
                   !photoPath.isEmpty,
                   !photoSynced {
                    if let photoData = photoStorageService.loadData(at: photoPath) {
                        do {
                            _ = try await apiClient.uploadBakePhoto(
                                baseUrl: state.serverBaseUrl,
                                bakeUuid: remote?.bakeUuid ?? target.serverUuid,
                                photoData: photoData,
                                mimeType: "image/jpeg",
                                caption: target.name,
                                token: state.authToken
                            )
                            photoSynced = true
                        } catch {
                            let errDesc = describeError(error)
                            syncStatus = .failed
                            syncErr = errDesc
                            if firstPhotoError == nil { firstPhotoError = errDesc }
                        }
                    } else {
                        syncStatus = .failed
                        syncErr = strings.photoUploadFailed
                        if firstPhotoError == nil { firstPhotoError = strings.photoUploadFailed }
                    }
                }

                updateBake(target.id) { b in
                    var next = b
                    next.syncStatus = syncStatus
                    next.lastSyncError = syncErr
                    next.photoSynced = photoSynced
                    if let remote {
                        next.version = remote.version
                        next.serverUuid = remote.bakeUuid
                        next.batchUuid = remote.batchUuid
                    }
                    return next
                }
            }

            if shouldShowToast {
                if let firstPhotoError {
                    showToast(strings.toastSyncFailed(firstPhotoError))
                } else {
                    showToast(strings.toastSyncSuccess(response.syncedCount))
                }
            }
        } catch {
            let errDesc = describeError(error)
            for target in ensuredTargets {
                updateBake(target.id) { b in
                    var next = b
                    next.syncStatus = .failed
                    next.lastSyncError = errDesc
                    return next
                }
            }
            if shouldShowToast {
                showToast(strings.toastSyncFailed(errDesc))
            }
        }
    }

    private func syncIfSharedWithFamily(bakeId: String) {
        guard isSignedIn,
              state.currentFamily != nil,
              let bake = findBake(bakeId),
              bake.shareWithFamily else {
            return
        }
        Task {
            await syncSpecificBakes([bake], showToast: false)
        }
    }

    func restoreActiveBakesFromServer(overrideUrl: String? = nil) async {
        let url = overrideUrl.map(CrumbApiClient.normalizeBaseUrl) ?? state.serverBaseUrl
        let now = BakeSession.currentEpochMs()
        do {
            let remoteBakes = try await apiClient.listBakes(baseUrl: url, token: state.authToken)
            let beforeUuids = Set(
                state.bakes
                    .map { $0.serverUuid.trimmingCharacters(in: .whitespacesAndNewlines) }
                    .filter { !$0.isEmpty }
            )
            let restoredList = BakeWorkflow.restoreActiveBakes(
                existing: state.bakes,
                remote: remoteBakes,
                nowMs: now
            )
            let added = restoredList.filter { b in
                let uuid = b.serverUuid.trimmingCharacters(in: .whitespacesAndNewlines)
                return !uuid.isEmpty && !beforeUuids.contains(uuid)
            }
            if !added.isEmpty {
                state.bakes = restoredList
                state.activeBakeId = added[0].id
                for b in restoredList where b.status == .running {
                    scheduleNotifications(for: b)
                }
                persist()
                showToast(strings.toastRestoredBakes(added.count))
            } else {
                showToast(strings.toastRestoreNoneFound)
            }
        } catch {
            showToast(strings.toastRestoreFailed(describeError(error)))
        }
    }

    func fetchStats(limit: Int = 12) async {
        isLoadingStats = true
        statsError = nil
        defer { isLoadingStats = false }
        do {
            stats = try await apiClient.fetchStats(
                baseUrl: state.serverBaseUrl,
                limit: limit,
                token: state.authToken
            )
        } catch {
            statsError = describeError(error)
        }
    }

    // MARK: - Auth, Leaderboard & Family Sharing

    func toggleShareWithFamily(_ shared: Bool? = nil) {
        let bake = activeBake
        let nextValue = shared ?? !bake.shareWithFamily
        updateBake(bake.id) { b in
            var next = b
            next.shareWithFamily = nextValue
            return next
        }
        if isSignedIn && state.currentFamily != nil {
            if let updatedBake = findBake(bake.id) {
                Task {
                    await syncSpecificBakes([updatedBake], showToast: false)
                }
            }
        }
    }

    func signInWithGoogle() async {
        authBusy = true
        defer { authBusy = false }
        do {
            let idToken = try await googleAuthService.signInAndGetIdToken()
            let authResp = try await apiClient.exchangeGoogleToken(
                baseUrl: state.serverBaseUrl,
                idToken: idToken
            )
            state.authToken = authResp.token
            state.currentUser = authResp.user
            persist()
            let name = authResp.user.displayName.isEmpty ? (authResp.user.email ?? "Baker") : authResp.user.displayName
            showToast(strings.toastSignedIn(name))
            await refreshFamilyAndLeaderboard()
        } catch {
            showToast(strings.toastAuthFailed(describeError(error)))
        }
    }

    func signInLocal(
        displayName: String,
        email: String? = nil,
        leaderboardOptIn: Bool = true
    ) async {
        authBusy = true
        defer { authBusy = false }
        do {
            let authResp = try await apiClient.signInLocal(
                baseUrl: state.serverBaseUrl,
                displayName: displayName,
                email: email,
                leaderboardOptIn: leaderboardOptIn
            )
            state.authToken = authResp.token
            state.currentUser = authResp.user
            persist()
            let name = authResp.user.displayName.isEmpty ? (authResp.user.email ?? "Baker") : authResp.user.displayName
            showToast(strings.toastSignedIn(name))
            await refreshFamilyAndLeaderboard()
        } catch {
            showToast(strings.toastAuthFailed(describeError(error)))
        }
    }

    func signOut() async {
        authBusy = true
        defer { authBusy = false }
        if let token = state.authToken {
            try? await apiClient.logout(baseUrl: state.serverBaseUrl, token: token)
        }
        state.authToken = nil
        state.currentUser = nil
        state.currentFamily = nil
        familyBakes = []
        familyBakesError = nil
        persist()
        showToast(strings.toastSignedOut)
    }

    func updateProfile(displayName: String?, leaderboardOptIn: Bool?) async {
        guard let token = state.authToken else { return }
        authBusy = true
        defer { authBusy = false }
        do {
            let updated = try await apiClient.updateMe(
                baseUrl: state.serverBaseUrl,
                token: token,
                displayName: displayName,
                leaderboardOptIn: leaderboardOptIn
            )
            state.currentUser = updated
            persist()
            await fetchLeaderboard(period: selectedLeaderboardPeriod)
        } catch {
            showToast(strings.toastAuthFailed(describeError(error)))
        }
    }

    func refreshFamilyAndLeaderboard() async {
        await fetchLeaderboard(period: selectedLeaderboardPeriod)
        guard let token = state.authToken else { return }
        if let fam = try? await apiClient.getCurrentFamily(baseUrl: state.serverBaseUrl, token: token) {
            state.currentFamily = fam
            persist()
            await refreshFamilyBakes(silent: true)
        }
    }

    func fetchLeaderboard(period: String) async {
        let safePeriod = ["7d", "30d", "all"].contains(period.lowercased()) ? period.lowercased() : "all"
        selectedLeaderboardPeriod = safePeriod
        isLoadingLeaderboard = true
        leaderboardError = nil
        defer { isLoadingLeaderboard = false }
        do {
            leaderboard = try await apiClient.fetchLeaderboard(
                baseUrl: state.serverBaseUrl,
                period: safePeriod,
                token: state.authToken
            )
        } catch {
            leaderboardError = describeError(error)
        }
    }

    func loadUserStats(userUuid: String) async {
        isLoadingInspectedUserStats = true
        inspectedUserStatsError = nil
        inspectedUserStatsForbidden = false
        inspectedUserStats = nil
        defer { isLoadingInspectedUserStats = false }
        do {
            inspectedUserStats = try await apiClient.fetchUserStats(
                baseUrl: state.serverBaseUrl,
                userUuid: userUuid,
                token: state.authToken
            )
        } catch let CrumbApiError.forbidden(msg) {
            inspectedUserStatsForbidden = true
            inspectedUserStatsError = msg.isEmpty ? strings.bakerStatsPrivate : msg
        } catch {
            inspectedUserStatsError = describeError(error)
        }
    }

    func clearInspectedUserStats() {
        inspectedUserStats = nil
        inspectedUserStatsError = nil
        inspectedUserStatsForbidden = false
    }

    func createFamily(name: String) async {
        guard let token = state.authToken else { return }
        let cleanName = name.trimmingCharacters(in: .whitespacesAndNewlines)
        familyActionBusy = true
        defer { familyActionBusy = false }
        do {
            let fam = try await apiClient.createFamily(
                baseUrl: state.serverBaseUrl,
                name: cleanName.isEmpty ? "Kitchen" : cleanName,
                token: token
            )
            state.currentFamily = fam
            persist()
            showToast(strings.toastFamilyCreated(fam.name))
            await refreshFamilyBakes(silent: true)
        } catch {
            showToast(strings.toastFamilyError(describeError(error)))
        }
    }

    func joinFamily(inviteCode: String) async {
        guard let token = state.authToken else { return }
        let cleanCode = inviteCode.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
        guard !cleanCode.isEmpty else { return }
        familyActionBusy = true
        defer { familyActionBusy = false }
        do {
            let fam = try await apiClient.joinFamily(
                baseUrl: state.serverBaseUrl,
                inviteCode: cleanCode,
                token: token
            )
            state.currentFamily = fam
            persist()
            showToast(strings.toastFamilyJoined(fam.name))
            await refreshFamilyBakes(silent: true)
        } catch {
            showToast(strings.toastFamilyError(describeError(error)))
        }
    }

    func leaveFamily() async {
        guard let token = state.authToken else { return }
        familyActionBusy = true
        defer { familyActionBusy = false }
        do {
            try await apiClient.leaveFamily(baseUrl: state.serverBaseUrl, token: token)
            state.currentFamily = nil
            familyBakes = []
            familyBakesError = nil
            persist()
            showToast(strings.toastFamilyLeft)
        } catch {
            showToast(strings.toastFamilyError(describeError(error)))
        }
    }

    func refreshFamilyBakes(silent: Bool = false) async {
        guard let token = state.authToken, state.currentFamily != nil else { return }
        if !silent && familyBakes.isEmpty {
            isLoadingFamilyBakes = true
        }
        defer { isLoadingFamilyBakes = false }
        do {
            let response = try await apiClient.fetchFamilyBakes(baseUrl: state.serverBaseUrl, token: token)
            familyBakes = response.bakes
            familyBakesError = nil
            mergeRemoteFamilyBakes(response.bakes, force: false)
        } catch {
            if !silent || familyBakes.isEmpty {
                familyBakesError = describeError(error)
            }
            if !silent {
                showToast(strings.toastFamilyError(describeError(error)))
            }
        }
    }

    /// Version-aware merge: updates matching local `BakeSession` when `remote.version > local.version`
    /// or `force == true`, and reschedules local notifications cleanly.
    func mergeRemoteFamilyBakes(_ remoteBakes: [PersistedBakeRecord], force: Bool = false) {
        var didChange = false
        let now = BakeSession.currentEpochMs()
        for remote in remoteBakes {
            if let idx = state.bakes.firstIndex(where: { $0.serverUuid == remote.bakeUuid }) {
                let local = state.bakes[idx]
                if force || remote.version > local.version {
                    var merged = remote.toBakeSession(slot: local.slot, nowMs: now)
                    merged.id = local.id
                    merged.localPhotoPath = local.localPhotoPath
                    merged.photoSynced = local.photoSynced || remote.photoCount > 0
                    merged.tempSamples = remote.tempSamples.isEmpty ? local.tempSamples : remote.tempSamples
                    merged.forecastPoints = remote.forecastPoints.isEmpty ? local.forecastPoints : remote.forecastPoints
                    if let activeAlertId = local.activeAlertId,
                       (local.bakeStage != merged.bakeStage || merged.checkedIds.contains(activeAlertId)) {
                        merged.activeAlertId = nil
                    } else {
                        merged.activeAlertId = local.activeAlertId
                    }
                    state.bakes[idx] = merged
                    scheduleNotifications(for: merged)
                    didChange = true
                }
            }
        }
        if didChange {
            persist()
        }
    }

    func sendFamilyAction(bake: PersistedBakeRecord, request: FamilyActionRequest) async {
        guard let token = state.authToken else { return }
        familyActionBusy = true
        defer { familyActionBusy = false }
        do {
            let resp = try await apiClient.sendFamilyAction(
                baseUrl: state.serverBaseUrl,
                bakeUuid: bake.bakeUuid,
                actionRequest: request,
                token: token
            )
            var updatedRecords = [resp.bake]
            if let parentBake = resp.parentBake {
                updatedRecords.append(parentBake)
            }
            mergeRemoteFamilyBakes(updatedRecords, force: true)
            await refreshFamilyBakes(silent: true)
        } catch let CrumbApiError.versionConflict(latest) {
            if let latest {
                mergeRemoteFamilyBakes([latest], force: true)
            }
            await refreshFamilyBakes(silent: true)
            showToast(strings.familyConflictResolved)
        } catch {
            showToast(strings.toastFamilyError(describeError(error)))
        }
    }

    private func describeError(_ error: Error) -> String {
        if let apiError = error as? CrumbApiError {
            switch apiError {
            case .invalidUrl:
                return "Invalid server URL"
            case .invalidResponse:
                return "Invalid server response"
            case .unauthorized(let msg):
                return msg.isEmpty ? "Unauthorized" : msg
            case .forbidden(let msg):
                return msg.isEmpty ? "Forbidden" : msg
            case .notFound(let msg):
                return msg.isEmpty ? "Not found" : msg
            case .versionConflict:
                return strings.familyConflictResolved
            case .httpError(let code, let msg):
                return msg.isEmpty ? "HTTP \(code)" : msg
            case .offline(let msg):
                return msg.isEmpty ? "Offline" : msg
            case .decodingError(let msg):
                return msg
            }
        }
        return error.localizedDescription
    }
}
