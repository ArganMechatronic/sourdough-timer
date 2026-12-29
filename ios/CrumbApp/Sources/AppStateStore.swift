import Foundation
import Observation
import CrumbCore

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
    var activeTab: AppTab = .recipe
    var nowMs: Int64 = BakeSession.currentEpochMs()
    var stats: BakeStatsResponse?
    var isLoadingStats: Bool = false
    var statsError: String?
    var leaderboard: LeaderboardResponse?
    var selectedLeaderboardPeriod: String = "all"
    var selectedUserStats: UserStatsResponse?
    var familyBakes: [PersistedBakeRecord] = []
    var statusBanner: String?
    var isSyncing: Bool = false
    var healthStatus: ServerHealthStatus?

    private let apiClient: CrumbApiClient
    private let ambientTempService = AmbientTempService()
    private let googleAuthService = GoogleAuthService()
    private let storageUrl: URL
    private var tickTask: Task<Void, Never>?
    private var familyPollTask: Task<Void, Never>?
    private var lastBulkAutoTempCheckMsByBakeId: [String: Int64] = [:]

    init(
        apiClient: CrumbApiClient = CrumbApiClient(),
        storageUrl: URL? = nil,
        defaultPreferredLanguages: [String] = Locale.preferredLanguages
    ) {
        self.apiClient = apiClient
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

    func startBackgroundLoops() {
        if tickTask == nil {
            tickTask = Task { [weak self] in
                while !Task.isCancelled {
                    try? await Task.sleep(for: .seconds(1))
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
                    if self.state.authToken != nil, self.state.currentFamily != nil {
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
    }

    private func onTick() {
        nowMs = BakeSession.currentEpochMs()
        for bake in state.bakes where bake.bakeStage == .bulkFermentation && bake.status == .running {
            let lastCheck = lastBulkAutoTempCheckMsByBakeId[bake.id] ?? 0
            if lastCheck == 0 {
                lastBulkAutoTempCheckMsByBakeId[bake.id] = nowMs
            } else if nowMs - lastCheck >= 15 * 60_000 {
                lastBulkAutoTempCheckMsByBakeId[bake.id] = nowMs
                let bakeId = bake.id
                Task { await refreshBulkTemperature(forBakeId: bakeId) }
            }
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

    // MARK: - Multi-bake Management

    func selectBake(_ bakeId: String) {
        guard state.bakes.contains(where: { $0.id == bakeId }) else { return }
        state.activeBakeId = bakeId
        persist()
    }

    func addNewBake() {
        guard state.bakes.count < BakeSession.maxConcurrentBakes else { return }
        let slot = BakeSession.allocateNextSlot(existing: state.bakes)
        let newBake = BakeSession(
            id: "bake-\(UUID().uuidString.lowercased())",
            slot: slot,
            createdAtMs: nowMs,
            serverUuid: UUID().uuidString.lowercased()
        )
        state.bakes.append(newBake)
        state.activeBakeId = newBake.id
        persist()
    }

    func removeBake(_ bakeId: String) {
        guard state.bakes.count > 1 else { return }
        BakeNotificationManager.shared.cancelAlarms(forBakeId: bakeId)
        lastBulkAutoTempCheckMsByBakeId.removeValue(forKey: bakeId)
        state.bakes.removeAll { $0.id == bakeId }
        if !state.bakes.contains(where: { $0.id == state.activeBakeId }) {
            state.activeBakeId = state.bakes.first?.id ?? BakeSession.defaultBakeId
        }
        persist()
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

    func adjustAmbientTemp(delta: Double) {
        let now = BakeSession.currentEpochMs()
        updateActiveBake { bake in
            let next = BakeWorkflow.recordBulkTemperatureChange(
                bake,
                newTempC: bake.ambientTempC + delta,
                nowMs: now
            )
            scheduleNotifications(for: next)
            return next
        }
    }

    func detectAmbientTemperature() async {
        await refreshBulkTemperature(forBakeId: activeBake.id, showToast: true)
    }

    func refreshBulkTemperature(forBakeId bakeId: String, showToast: Bool = false) async {
        guard let reading = await ambientTempService.fetchLocalKitchenForecast() else {
            if showToast {
                statusBanner = state.lang == .fr
                    ? "Météo locale indisponible. Ajustez manuellement."
                    : "Local weather unavailable. Adjust manually."
            }
            return
        }
        let now = BakeSession.currentEpochMs()
        updateBake(bakeId) { bake in
            var next = BakeWorkflow.recordBulkTemperatureChange(
                bake,
                newTempC: reading.estimatedKitchenTempC,
                nowMs: now
            )
            next.forecastPoints = reading.forecastPoints
            scheduleNotifications(for: next)
            return next
        }
        if showToast {
            statusBanner = state.lang == .fr
                ? String(format: "Extérieur %.1f°C • cuisine estimée %.1f°C", reading.outdoorTempC, reading.estimatedKitchenTempC)
                : String(format: "Outside %.1f°C • est. kitchen %.1f°C", reading.outdoorTempC, reading.estimatedKitchenTempC)
        }
    }

    // MARK: - Stage Transitions & Timers

    func startOrResumeTimer() {
        let now = BakeSession.currentEpochMs()
        nowMs = now
        let current = activeBake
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
        if current.bakeStage == .bulkFermentation && current.status == .idle {
            lastBulkAutoTempCheckMsByBakeId[current.id] = now
            Task { await refreshBulkTemperature(forBakeId: current.id) }
        }
    }

    func pauseTimer() {
        let now = BakeSession.currentEpochMs()
        nowMs = now
        updateActiveBake { bake in
            let next = BakeWorkflow.pauseStageTimer(bake, nowMs: now)
            BakeNotificationManager.shared.cancelAlarms(forBakeId: next.id)
            return next
        }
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
                justChecked = true
            }
            next.completedFoldCount = next.checkedIds.filter { (1...BakeConstants.bulkFoldCount).contains($0) }.count
            scheduleNotifications(for: next)
            return next
        }
        if justChecked && current.bakeStage == .bulkFermentation && current.status == .running {
            Task { await refreshBulkTemperature(forBakeId: current.id) }
        }
    }

    func proceedToBulk() {
        let now = BakeSession.currentEpochMs()
        updateActiveBake { bake in
            let next = BakeWorkflow.toBulkFermentation(bake, nowMs: now)
            BakeNotificationManager.shared.cancelAlarms(forBakeId: next.id)
            return next
        }
    }

    func proceedToFirstShaping() {
        let now = BakeSession.currentEpochMs()
        updateActiveBake { bake in
            let next = BakeWorkflow.toFirstShaping(bake, nowMs: now)
            BakeNotificationManager.shared.cancelAlarms(forBakeId: next.id)
            return next
        }
    }

    func proceedToColdProof() {
        let now = BakeSession.currentEpochMs()
        updateActiveBake { bake in
            let next = BakeWorkflow.toColdProof(bake, nowMs: now)
            BakeNotificationManager.shared.cancelAlarms(forBakeId: next.id)
            return next
        }
    }

    func startColdProofChronometer() {
        let now = BakeSession.currentEpochMs()
        nowMs = now
        updateActiveBake { bake in
            BakeWorkflow.startStageTimer(bake, nowMs: now)
        }
    }

    func proceedToBaking() {
        let now = BakeSession.currentEpochMs()
        updateActiveBake { bake in
            let next = BakeWorkflow.toBaking(bake, nowMs: now)
            BakeNotificationManager.shared.cancelAlarms(forBakeId: next.id)
            return next
        }
    }

    func splitOneLoafToBaking() {
        let now = BakeSession.currentEpochMs()
        nowMs = now
        guard let split = BakeWorkflow.splitOneLoafToBaking(bakes: state.bakes, bakeId: activeBake.id, nowMs: now) else {
            return
        }
        state.bakes = split.bakes
        state.activeBakeId = split.child.id
        persist()
        statusBanner = state.lang == .fr
            ? "1 pain prêt au four • \(split.parent.loafCount) reste(nt) au frigo."
            : "1 loaf ready for oven • \(split.parent.loafCount) stay(s) in fridge."

        Task {
            await syncSpecificBakes([split.parent, split.child])
        }
    }

    func adjustOvenPhase(_ phase: OvenPhase, deltaMin: Int) {
        let now = BakeSession.currentEpochMs()
        updateActiveBake { bake in
            let next = BakeWorkflow.adjustOvenPhaseMinutes(bake, phase: phase, deltaMin: deltaMin, nowMs: now)
            scheduleNotifications(for: next)
            return next
        }
    }

    func moveToCooling() {
        let now = BakeSession.currentEpochMs()
        updateActiveBake { bake in
            let next = BakeWorkflow.toCooling(bake, nowMs: now)
            scheduleNotifications(for: next)
            return next
        }
    }

    func finishBake() {
        let now = BakeSession.currentEpochMs()
        updateActiveBake { bake in
            let next = BakeWorkflow.toFinished(bake, nowMs: now)
            BakeNotificationManager.shared.cancelAlarms(forBakeId: next.id)
            return next
        }
    }

    func updateBakeName(_ name: String) {
        updateActiveBake { bake in
            var next = bake
            next.name = name
            return next
        }
    }

    /// Done-step bug fix: clears bake name (`name = ""`) and starts a fresh batch.
    func startNewBakeAfterCompletion() {
        let now = BakeSession.currentEpochMs()
        updateActiveBake { bake in
            BakeNotificationManager.shared.cancelAlarms(forBakeId: bake.id)
            return bake.afterReset(nowMs: now)
        }
        activeTab = .recipe
    }

    func resetActiveBake() {
        startNewBakeAfterCompletion()
    }

    // MARK: - Settings

    func setLanguage(_ lang: AppLanguage) {
        state.lang = lang
        persist()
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
        persist()
    }

    func setFeedReminder(enabled: Bool, hour: Int, minute: Int) {
        state.feedReminderEnabled = enabled
        state.feedReminderHour = hour
        state.feedReminderMinute = minute
        persist()
        BakeNotificationManager.shared.scheduleDailyFeedReminder(
            enabled: enabled,
            hour: hour,
            minute: minute,
            lang: state.lang
        )
    }

    // MARK: - Server Sync, Stats, Auth & Family

    func checkServerHealth() async {
        do {
            healthStatus = try await apiClient.checkHealth(baseUrl: state.serverBaseUrl)
        } catch {
            healthStatus = nil
        }
    }

    func syncActiveBake() async {
        await syncSpecificBakes([activeBake])
    }

    func syncAllBakes() async {
        await syncSpecificBakes(state.bakes)
    }

    private func syncSpecificBakes(_ targets: [BakeSession]) async {
        guard !targets.isEmpty else { return }
        isSyncing = true
        defer { isSyncing = false }

        let now = BakeSession.currentEpochMs()
        let payloads = targets.map {
            BakeSyncPayload.from(bake: $0, lang: state.lang, nowMs: now, includeExpectedVersion: false)
        }

        do {
            let response = try await apiClient.syncBakes(
                baseUrl: state.serverBaseUrl,
                payloads: payloads,
                token: state.authToken
            )
            let byUuid = Dictionary(uniqueKeysWithValues: response.bakes.map { ($0.bakeUuid, $0) })
            for target in targets {
                updateBake(target.id) { b in
                    var next = b
                    next.syncStatus = .synced
                    next.lastSyncError = nil
                    if let remote = byUuid[b.serverUuid] ?? byUuid[target.serverUuid] {
                        next.version = remote.version
                        next.serverUuid = remote.bakeUuid
                        next.batchUuid = remote.batchUuid
                    }
                    return next
                }
            }
            statusBanner = state.lang == .fr
                ? "\(response.syncedCount) cuisson(s) synchronisée(s)."
                : "Synced \(response.syncedCount) bake(s)."
        } catch {
            statusBanner = state.lang == .fr
                ? "Synchronisation hors ligne : \(error.localizedDescription)"
                : "Sync offline: \(error.localizedDescription)"
        }
    }

    func fetchStats() async {
        isLoadingStats = true
        statsError = nil
        defer { isLoadingStats = false }
        do {
            stats = try await apiClient.fetchStats(
                baseUrl: state.serverBaseUrl,
                limit: 12,
                token: state.authToken
            )
        } catch {
            statsError = error.localizedDescription
        }
    }

    func signInWithGoogle() async {
        do {
            let idToken = try await googleAuthService.signInAndGetIdToken()
            let authResp = try await apiClient.exchangeGoogleToken(
                baseUrl: state.serverBaseUrl,
                idToken: idToken
            )
            state.authToken = authResp.token
            state.currentUser = authResp.user
            persist()
            await refreshFamilyAndLeaderboard()
        } catch {
            statusBanner = error.localizedDescription
        }
    }

    func signOut() async {
        if let token = state.authToken {
            try? await apiClient.logout(baseUrl: state.serverBaseUrl, token: token)
        }
        state.authToken = nil
        state.currentUser = nil
        state.currentFamily = nil
        familyBakes = []
        persist()
    }

    func updateProfile(displayName: String, leaderboardOptIn: Bool) async {
        guard let token = state.authToken else { return }
        do {
            let updated = try await apiClient.updateMe(
                baseUrl: state.serverBaseUrl,
                token: token,
                displayName: displayName,
                leaderboardOptIn: leaderboardOptIn
            )
            state.currentUser = updated
            persist()
        } catch {
            statusBanner = error.localizedDescription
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
        selectedLeaderboardPeriod = period
        do {
            leaderboard = try await apiClient.fetchLeaderboard(
                baseUrl: state.serverBaseUrl,
                period: period,
                token: state.authToken
            )
        } catch {
            // Keep existing leaderboard if offline
        }
    }

    func loadUserStats(userUuid: String) async {
        do {
            selectedUserStats = try await apiClient.fetchUserStats(
                baseUrl: state.serverBaseUrl,
                userUuid: userUuid,
                token: state.authToken
            )
        } catch {
            statusBanner = error.localizedDescription
        }
    }

    func createFamily(name: String) async {
        guard let token = state.authToken else { return }
        do {
            state.currentFamily = try await apiClient.createFamily(
                baseUrl: state.serverBaseUrl,
                name: name,
                token: token
            )
            persist()
            await refreshFamilyBakes(silent: true)
        } catch {
            statusBanner = error.localizedDescription
        }
    }

    func joinFamily(inviteCode: String) async {
        guard let token = state.authToken else { return }
        do {
            state.currentFamily = try await apiClient.joinFamily(
                baseUrl: state.serverBaseUrl,
                inviteCode: inviteCode,
                token: token
            )
            persist()
            await refreshFamilyBakes(silent: true)
        } catch {
            statusBanner = error.localizedDescription
        }
    }

    func leaveFamily() async {
        guard let token = state.authToken else { return }
        do {
            try await apiClient.leaveFamily(baseUrl: state.serverBaseUrl, token: token)
            state.currentFamily = nil
            familyBakes = []
            persist()
        } catch {
            statusBanner = error.localizedDescription
        }
    }

    func refreshFamilyBakes(silent: Bool = false) async {
        guard let token = state.authToken, state.currentFamily != nil else { return }
        do {
            let response = try await apiClient.fetchFamilyBakes(baseUrl: state.serverBaseUrl, token: token)
            familyBakes = response.bakes
            mergeRemoteFamilyBakes(response.bakes)
        } catch {
            if !silent {
                statusBanner = error.localizedDescription
            }
        }
    }

    /// Version-aware merge: updates any matching local `BakeSession` when `remote.version > local.version`
    /// and reschedules local notifications cleanly.
    func mergeRemoteFamilyBakes(_ remoteBakes: [PersistedBakeRecord]) {
        var didChange = false
        for remote in remoteBakes {
            if let idx = state.bakes.firstIndex(where: { $0.serverUuid == remote.bakeUuid }) {
                let local = state.bakes[idx]
                if remote.version > local.version {
                    var merged = remote.toBakeSession(slot: local.slot)
                    merged.id = local.id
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
        do {
            let resp = try await apiClient.sendFamilyAction(
                baseUrl: state.serverBaseUrl,
                bakeUuid: bake.bakeUuid,
                actionRequest: request,
                token: token
            )
            mergeRemoteFamilyBakes([resp.bake])
            await refreshFamilyBakes(silent: true)
        } catch let CrumbApiError.versionConflict(latest) {
            if let latest {
                mergeRemoteFamilyBakes([latest])
            }
            await refreshFamilyBakes(silent: true)
            statusBanner = state.lang == .fr
                ? "Mise à jour familiale reçue — état synchronisé."
                : "Updated by family — synced latest state."
        } catch {
            statusBanner = error.localizedDescription
        }
    }
}
