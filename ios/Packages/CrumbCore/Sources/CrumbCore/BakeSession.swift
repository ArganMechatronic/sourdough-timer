import Foundation

public enum BakeSyncStatus: String, Codable, Sendable {
    case idle = "idle"
    case syncing = "syncing"
    case synced = "synced"
    case failed = "failed"

    public static func fromCode(_ code: String?) -> BakeSyncStatus {
        switch code {
        case "syncing": return .syncing
        case "synced": return .synced
        case "failed": return .failed
        default: return .idle
        }
    }
}

public struct BakeSession: Codable, Equatable, Identifiable, Sendable {
    public static let defaultBakeId = "bake-1"
    public static let maxConcurrentBakes = 12

    public var id: String
    public var slot: Int
    public var name: String
    public var createdAtMs: Int64
    public var flourGrams: Int
    public var loafCount: Int
    public var bakeStage: BakeStage
    public var ovenPhase: OvenPhase
    public var fridgeStartTimestamp: Int64?
    public var accumulatedPrepMs: Int64
    public var checkedIngredients: Set<String>
    public var status: TimerStatus
    public var startTimestamp: Int64?
    public var pausedElapsedMs: Int64
    public var checkedIds: Set<Int>
    public var triggeredIds: Set<Int>
    public var activeAlertId: Int?
    public var serverUuid: String
    public var parentBakeUuid: String?
    public var batchUuid: String
    public var version: Int
    public var shareWithFamily: Bool
    public var lastUpdatedByName: String
    public var syncStatus: BakeSyncStatus
    public var lastSyncError: String?
    public var flourMix: FlourMixConfig
    public var localPhotoPath: String?
    public var photoSynced: Bool
    public var completedFoldCount: Int
    public var autolyseActualMinutes: Int
    public var bulkActualMinutes: Int
    public var coldProofActualMinutes: Int
    public var bakeActualMinutes: Int
    public var coolingActualMinutes: Int
    public var ambientTempC: Double
    public var ovenClosedDeltaMin: Int
    public var ovenOpenDeltaMin: Int
    public var ovenUpsideDownDeltaMin: Int
    public var tempSamples: [TempSample]
    public var forecastPoints: [HourlyTempForecast]

    public init(
        id: String = BakeSession.defaultBakeId,
        slot: Int = 0,
        name: String = "",
        createdAtMs: Int64 = 0,
        flourGrams: Int = ScalingCalculator.defaultFlourGrams,
        loafCount: Int = ScalingCalculator.defaultLoafCount,
        bakeStage: BakeStage = .preparation,
        ovenPhase: OvenPhase = .closed,
        fridgeStartTimestamp: Int64? = nil,
        accumulatedPrepMs: Int64 = 0,
        checkedIngredients: Set<String> = [],
        status: TimerStatus = .idle,
        startTimestamp: Int64? = nil,
        pausedElapsedMs: Int64 = 0,
        checkedIds: Set<Int> = [],
        triggeredIds: Set<Int> = [],
        activeAlertId: Int? = nil,
        serverUuid: String = "",
        parentBakeUuid: String? = nil,
        batchUuid: String = "",
        version: Int = 1,
        shareWithFamily: Bool = true,
        lastUpdatedByName: String = "",
        syncStatus: BakeSyncStatus = .idle,
        lastSyncError: String? = nil,
        flourMix: FlourMixConfig = .default,
        localPhotoPath: String? = nil,
        photoSynced: Bool = false,
        completedFoldCount: Int = 0,
        autolyseActualMinutes: Int = 0,
        bulkActualMinutes: Int = 0,
        coldProofActualMinutes: Int = 0,
        bakeActualMinutes: Int = 0,
        coolingActualMinutes: Int = 0,
        ambientTempC: Double = ScalingCalculator.defaultAmbientTempC,
        ovenClosedDeltaMin: Int = 0,
        ovenOpenDeltaMin: Int = 0,
        ovenUpsideDownDeltaMin: Int = 0,
        tempSamples: [TempSample] = [],
        forecastPoints: [HourlyTempForecast] = []
    ) {
        self.id = id
        self.slot = slot
        self.name = name
        self.createdAtMs = createdAtMs
        self.flourGrams = flourGrams
        self.loafCount = loafCount
        self.bakeStage = bakeStage
        self.ovenPhase = ovenPhase
        self.fridgeStartTimestamp = fridgeStartTimestamp
        self.accumulatedPrepMs = accumulatedPrepMs
        self.checkedIngredients = checkedIngredients
        self.status = status
        self.startTimestamp = startTimestamp
        self.pausedElapsedMs = pausedElapsedMs
        self.checkedIds = checkedIds
        self.triggeredIds = triggeredIds
        self.activeAlertId = activeAlertId
        self.serverUuid = serverUuid
        self.parentBakeUuid = parentBakeUuid
        self.batchUuid = batchUuid
        self.version = version
        self.shareWithFamily = shareWithFamily
        self.lastUpdatedByName = lastUpdatedByName
        self.syncStatus = syncStatus
        self.lastSyncError = lastSyncError
        self.flourMix = flourMix
        self.localPhotoPath = localPhotoPath
        self.photoSynced = photoSynced
        self.completedFoldCount = completedFoldCount
        self.autolyseActualMinutes = autolyseActualMinutes
        self.bulkActualMinutes = bulkActualMinutes
        self.coldProofActualMinutes = coldProofActualMinutes
        self.bakeActualMinutes = bakeActualMinutes
        self.coolingActualMinutes = coolingActualMinutes
        self.ambientTempC = ambientTempC
        self.ovenClosedDeltaMin = ovenClosedDeltaMin
        self.ovenOpenDeltaMin = ovenOpenDeltaMin
        self.ovenUpsideDownDeltaMin = ovenUpsideDownDeltaMin
        self.tempSamples = tempSamples
        self.forecastPoints = forecastPoints
    }

    public func displayName(_ lang: AppLanguage, fallbackIndex: Int? = nil) -> String {
        let trimmed = name.trimmingCharacters(in: .whitespacesAndNewlines)
        if !trimmed.isEmpty { return trimmed }
        let idx = fallbackIndex ?? (slot + 1)
        return lang == .fr ? "Pain #\(idx)" : "Bake #\(idx)"
    }

    /// Resets the bake for a brand-new batch, clearing `name` (Done-step bug fix),
    /// lineage (`parentBakeUuid`, `batchUuid`), temperature history, and forecasts.
    public func afterReset(nowMs: Int64 = BakeSession.currentEpochMs()) -> BakeSession {
        var copy = self
        copy.name = ""
        copy.createdAtMs = nowMs
        copy.bakeStage = .preparation
        copy.ovenPhase = .closed
        copy.fridgeStartTimestamp = nil
        copy.accumulatedPrepMs = 0
        copy.checkedIngredients = []
        copy.status = .idle
        copy.startTimestamp = nil
        copy.pausedElapsedMs = 0
        copy.checkedIds = []
        copy.triggeredIds = []
        copy.activeAlertId = nil
        copy.serverUuid = UUID().uuidString.lowercased()
        copy.parentBakeUuid = nil
        copy.batchUuid = ""
        copy.version = 1
        copy.lastUpdatedByName = ""
        copy.syncStatus = .idle
        copy.lastSyncError = nil
        copy.localPhotoPath = nil
        copy.photoSynced = false
        copy.completedFoldCount = 0
        copy.autolyseActualMinutes = 0
        copy.bulkActualMinutes = 0
        copy.coldProofActualMinutes = 0
        copy.bakeActualMinutes = 0
        copy.coolingActualMinutes = 0
        copy.ovenClosedDeltaMin = 0
        copy.ovenOpenDeltaMin = 0
        copy.ovenUpsideDownDeltaMin = 0
        copy.tempSamples = []
        copy.forecastPoints = []
        return copy
    }

    public func currentIngredients() -> ScaledIngredients {
        ScalingCalculator.ingredients(flourGrams: flourGrams, loafCount: loafCount, flourMix: flourMix)
    }

    public func dynamicBulkProjection(
        nowMs: Int64 = BakeSession.currentEpochMs(),
        priorSteps: [FermentationStep]? = nil
    ) -> DynamicBulkProjection {
        let elapsed = bulkRawElapsedMs(nowMs: nowMs)
        return ScalingCalculator.projectDynamicBulk(
            flourGrams: flourGrams,
            loafCount: loafCount,
            flourMix: flourMix,
            currentTempC: ambientTempC,
            elapsedMs: elapsed,
            nowMs: nowMs,
            tempSamples: tempSamples,
            forecastPoints: forecastPoints,
            checkedIds: checkedIds,
            triggeredIds: triggeredIds,
            priorSteps: priorSteps
        )
    }

    public func currentTimings(nowMs: Int64 = BakeSession.currentEpochMs()) -> ScaledTimings {
        let base = ScalingCalculator.timings(
            flourGrams: flourGrams,
            loafCount: loafCount,
            ambientTempC: ambientTempC,
            flourMix: flourMix,
            ovenClosedDeltaMin: ovenClosedDeltaMin,
            ovenOpenDeltaMin: ovenOpenDeltaMin,
            ovenUpsideDownDeltaMin: ovenUpsideDownDeltaMin
        )
        if !tempSamples.isEmpty || !forecastPoints.isEmpty {
            let proj = dynamicBulkProjection(nowMs: nowMs)
            return ScaledTimings(
                flourGrams: base.flourGrams,
                loafCount: base.loafCount,
                singleLoafFlourGrams: base.singleLoafFlourGrams,
                loafWeightRatio: base.loafWeightRatio,
                bulkMinutes: proj.projectedTotalBulkMinutes,
                firstShapingMinutes: base.firstShapingMinutes,
                closedOvenMinutes: base.closedOvenMinutes,
                closedOvenTempC: base.closedOvenTempC,
                openOvenMinutes: base.openOvenMinutes,
                openOvenTempC: base.openOvenTempC,
                upsideDownMinutes: base.upsideDownMinutes,
                upsideDownTempC: base.upsideDownTempC,
                coolingMinutes: base.coolingMinutes,
                ambientTempC: base.ambientTempC
            )
        }
        return base
    }

    public func scaledBulkSteps(
        nowMs: Int64 = BakeSession.currentEpochMs(),
        priorSteps: [FermentationStep]? = nil
    ) -> [FermentationStep] {
        if !tempSamples.isEmpty || !forecastPoints.isEmpty {
            return dynamicBulkProjection(nowMs: nowMs, priorSteps: priorSteps).steps
        }
        return ScalingCalculator.scaledBulkSteps(
            flourGrams: flourGrams,
            loafCount: loafCount,
            ambientTempC: ambientTempC,
            flourMix: flourMix
        )
    }

    public func currentStageDurationMs(nowMs: Int64 = BakeSession.currentEpochMs()) -> Int64 {
        let tm = currentTimings(nowMs: nowMs)
        switch bakeStage {
        case .preparation: return BakeConstants.autolyseDurationMs
        case .bulkFermentation: return tm.bulkDurationMs
        case .firstShaping: return tm.firstShapingDurationMs
        case .coldProof: return 0
        case .baking: return tm.totalBakingDurationMs
        case .completed: return tm.coolingDurationMs
        }
    }

    public func fridgeElapsedMs(nowMs: Int64) -> Int64 {
        guard let fridgeStart = fridgeStartTimestamp else { return 0 }
        return max(0, nowMs - fridgeStart)
    }

    private func bulkRawElapsedMs(nowMs: Int64) -> Int64 {
        guard bakeStage == .bulkFermentation else { return 0 }
        switch status {
        case .idle: return 0
        case .paused: return max(0, pausedElapsedMs)
        case .finished:
            if pausedElapsedMs > 0 { return pausedElapsedMs }
            if let start = startTimestamp, start > 0 { return max(0, nowMs - start) }
            return Int64.max / 2
        case .running:
            guard let start = startTimestamp else { return 0 }
            return max(0, nowMs - start)
        }
    }

    public func currentStageElapsedMs(nowMs: Int64) -> Int64 {
        if bakeStage == .coldProof {
            return fridgeElapsedMs(nowMs: nowMs)
        }
        let duration = currentStageDurationMs(nowMs: nowMs)
        switch status {
        case .idle: return 0
        case .paused: return min(max(0, pausedElapsedMs), duration)
        case .finished: return duration
        case .running:
            guard let start = startTimestamp else { return 0 }
            return max(0, nowMs - start)
        }
    }

    public func effectiveStartTimestamp(nowMs: Int64) -> Int64 {
        switch status {
        case .running:
            return startTimestamp ?? nowMs
        case .paused:
            return nowMs - pausedElapsedMs
        case .finished:
            return startTimestamp ?? nowMs
        case .idle:
            return nowMs
        }
    }

    public func nextPendingScaledStep(nowMs: Int64) -> FermentationStep? {
        guard bakeStage == .bulkFermentation else { return nil }
        let elapsed = currentStageElapsedMs(nowMs: nowMs)
        return scaledBulkSteps(nowMs: nowMs).first(where: { elapsed < $0.offsetMs })
    }

    public func totalBakePrepMs(nowMs: Int64) -> Int64 {
        switch bakeStage {
        case .completed:
            return accumulatedPrepMs
        case .coldProof:
            return accumulatedPrepMs + fridgeElapsedMs(nowMs: nowMs)
        case .preparation, .bulkFermentation, .firstShaping, .baking:
            let dur = currentStageDurationMs(nowMs: nowMs)
            return accumulatedPrepMs + min(currentStageElapsedMs(nowMs: nowMs), dur)
        }
    }

    public func isScalingLocked() -> Bool {
        status != .idle || (bakeStage != .preparation && bakeStage != .bulkFermentation)
    }

    public func isInProgress() -> Bool {
        switch bakeStage {
        case .coldProof:
            return true
        case .preparation, .bulkFermentation, .firstShaping, .completed:
            return status == .running || status == .paused
        case .baking:
            return status == .running || status == .paused ||
                (status == .finished && startTimestamp != nil && !checkedIds.contains(23))
        }
    }

    public func currentOvenPhase(nowMs: Int64) -> OvenPhase {
        guard bakeStage == .baking else { return ovenPhase }
        guard status != .idle else { return .closed }
        let tm = currentTimings(nowMs: nowMs)
        let elapsed = min(max(0, currentStageElapsedMs(nowMs: nowMs)), tm.totalBakingDurationMs)
        return tm.ovenPhaseAtElapsedMs(elapsed)
    }

    public func ovenOvertimeMs(nowMs: Int64) -> Int64 {
        guard bakeStage == .baking, status == .finished, let start = startTimestamp else { return 0 }
        let endMs = start + currentTimings(nowMs: nowMs).totalBakingDurationMs
        return max(0, nowMs - endMs)
    }

    public static func allocateNextSlot(existing: [BakeSession]) -> Int {
        let used = Set(existing.map(\.slot))
        var candidate = 0
        while used.contains(candidate) {
            candidate += 1
        }
        return candidate
    }

    public static func currentEpochMs() -> Int64 {
        Int64(Date().timeIntervalSince1970 * 1000.0)
    }
}

public enum BakeWorkflow {

    public static func startStageTimer(_ bake: BakeSession, nowMs: Int64) -> BakeSession {
        var next = bake
        if next.bakeStage == .coldProof {
            if next.fridgeStartTimestamp == nil {
                next.fridgeStartTimestamp = nowMs
            }
            next.status = .running
            next.startTimestamp = next.fridgeStartTimestamp
            return next
        }
        if next.bakeStage == .bulkFermentation && next.tempSamples.isEmpty {
            next.tempSamples = [TempSample(elapsedMs: 0, tempC: next.ambientTempC)]
        }
        next.status = .running
        next.startTimestamp = nowMs
        next.pausedElapsedMs = 0
        return next
    }

    public static func pauseStageTimer(_ bake: BakeSession, nowMs: Int64) -> BakeSession {
        guard bake.status == .running else { return bake }
        var next = bake
        let elapsed = min(bake.currentStageElapsedMs(nowMs: nowMs), bake.currentStageDurationMs(nowMs: nowMs))
        next.pausedElapsedMs = elapsed
        next.status = .paused
        return next
    }

    public static func resumeStageTimer(_ bake: BakeSession, nowMs: Int64) -> BakeSession {
        guard bake.status == .paused else { return bake }
        var next = bake
        next.startTimestamp = nowMs - bake.pausedElapsedMs
        next.status = .running
        return next
    }

    public static func recordBulkTemperatureChange(
        _ bake: BakeSession,
        newTempC: Double,
        nowMs: Int64,
        forecastPoints: [HourlyTempForecast]? = nil
    ) -> BakeSession {
        var next = bake
        let clamped = ScalingCalculator.clampAmbientTempC(newTempC)
        next.ambientTempC = clamped
        if let forecastPoints {
            next.forecastPoints = forecastPoints
        }
        if next.bakeStage == .bulkFermentation && (next.status == .running || next.status == .paused) {
            let elapsed = max(0, next.currentStageElapsedMs(nowMs: nowMs))
            var baseSamples = next.tempSamples
            if baseSamples.isEmpty && elapsed > 0 {
                baseSamples = [TempSample(elapsedMs: 0, tempC: bake.ambientTempC)]
            }
            var filtered = baseSamples.filter { $0.elapsedMs != elapsed }
            filtered.append(TempSample(elapsedMs: elapsed, tempC: clamped))
            next.tempSamples = filtered.sorted { $0.elapsedMs < $1.elapsedMs }
        }
        return next
    }

    public static func toBulkFermentation(_ bake: BakeSession, nowMs: Int64) -> BakeSession {
        guard bake.bakeStage == .preparation else { return bake }
        let autolyseElapsed = min(max(0, bake.currentStageElapsedMs(nowMs: nowMs)), bake.currentStageDurationMs(nowMs: nowMs))
        var next = bake
        next.accumulatedPrepMs += autolyseElapsed
        next.autolyseActualMinutes = max(0, Int(autolyseElapsed / 60_000))
        next.bakeStage = .bulkFermentation
        next.status = .idle
        next.startTimestamp = nil
        next.pausedElapsedMs = 0
        next.checkedIds = []
        next.triggeredIds = []
        next.activeAlertId = nil
        return next
    }

    public static func toFirstShaping(_ bake: BakeSession, nowMs: Int64) -> BakeSession {
        guard bake.bakeStage == .bulkFermentation else { return bake }
        let stageElapsed = min(max(0, bake.currentStageElapsedMs(nowMs: nowMs)), bake.currentStageDurationMs(nowMs: nowMs))
        let completedFolds = bake.checkedIds.filter { (1...BakeConstants.bulkFoldCount).contains($0) }.count
        var next = bake
        next.accumulatedPrepMs += stageElapsed
        next.completedFoldCount = completedFolds
        next.bulkActualMinutes = max(0, Int(stageElapsed / 60_000))
        next.bakeStage = .firstShaping
        next.status = .idle
        next.startTimestamp = nil
        next.pausedElapsedMs = 0
        next.checkedIds = []
        next.triggeredIds = []
        next.activeAlertId = nil
        return next
    }

    public static func toColdProof(_ bake: BakeSession, nowMs: Int64) -> BakeSession {
        guard bake.bakeStage == .firstShaping else { return bake }
        let stageElapsed = min(max(0, bake.currentStageElapsedMs(nowMs: nowMs)), bake.currentStageDurationMs(nowMs: nowMs))
        var next = bake
        next.accumulatedPrepMs += stageElapsed
        next.bakeStage = .coldProof
        next.fridgeStartTimestamp = nil
        next.status = .idle
        next.startTimestamp = nil
        next.pausedElapsedMs = 0
        next.checkedIds = []
        next.triggeredIds = []
        next.activeAlertId = nil
        return next
    }

    public static func toBaking(_ bake: BakeSession, nowMs: Int64) -> BakeSession {
        guard bake.bakeStage == .coldProof else { return bake }
        let fridgeElapsed = bake.fridgeElapsedMs(nowMs: nowMs)
        var next = bake
        next.accumulatedPrepMs += fridgeElapsed
        next.coldProofActualMinutes = max(0, Int(fridgeElapsed / 60_000))
        next.bakeStage = .baking
        next.ovenPhase = .closed
        next.fridgeStartTimestamp = nil
        next.status = .idle
        next.startTimestamp = nil
        next.pausedElapsedMs = 0
        next.checkedIds = []
        next.triggeredIds = []
        next.activeAlertId = nil
        return next
    }

    public static func splitOneLoafToBaking(
        bakes: [BakeSession],
        bakeId: String,
        nowMs: Int64
    ) -> (bakes: [BakeSession], parent: BakeSession, child: BakeSession)? {
        guard bakes.count < BakeSession.maxConcurrentBakes else { return nil }
        guard let source = bakes.first(where: { $0.id == bakeId }) else { return nil }
        guard source.bakeStage == .coldProof, source.loafCount > 1 else { return nil }

        let ensuredParentUuid = source.serverUuid.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
            ? UUID().uuidString.lowercased()
            : source.serverUuid
        let ensuredBatchUuid = source.batchUuid.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
            ? ensuredParentUuid
            : source.batchUuid

        let singleFlour = ScalingCalculator.clampFlourGrams(
            Int((Double(source.flourGrams) / Double(source.loafCount)).rounded())
        )
        let remainingFlour = ScalingCalculator.clampFlourGrams(
            max(ScalingCalculator.minFlourGrams, source.flourGrams - singleFlour)
        )
        let remainingLoaves = max(1, source.loafCount - 1)
        let fridgeElapsed = source.fridgeElapsedMs(nowMs: nowMs)
        let coldProofMin = max(0, Int(fridgeElapsed / 60_000))
        let nextSlot = BakeSession.allocateNextSlot(existing: bakes)
        let childId = "bake-\(UUID().uuidString.lowercased())"

        var updatedSource = source
        updatedSource.serverUuid = ensuredParentUuid
        updatedSource.batchUuid = ensuredBatchUuid
        updatedSource.flourGrams = remainingFlour
        updatedSource.loafCount = remainingLoaves

        let childLoaf = BakeSession(
            id: childId,
            slot: nextSlot,
            name: source.name.trimmingCharacters(in: .whitespacesAndNewlines),
            createdAtMs: nowMs,
            flourGrams: singleFlour,
            loafCount: 1,
            bakeStage: .baking,
            ovenPhase: .closed,
            fridgeStartTimestamp: nil,
            accumulatedPrepMs: source.accumulatedPrepMs + fridgeElapsed,
            checkedIngredients: source.checkedIngredients,
            status: .idle,
            startTimestamp: nil,
            pausedElapsedMs: 0,
            checkedIds: [],
            triggeredIds: [],
            activeAlertId: nil,
            serverUuid: UUID().uuidString.lowercased(),
            parentBakeUuid: ensuredParentUuid,
            batchUuid: ensuredBatchUuid,
            version: 1,
            shareWithFamily: source.shareWithFamily,
            lastUpdatedByName: "",
            syncStatus: .idle,
            lastSyncError: nil,
            flourMix: source.flourMix,
            localPhotoPath: nil,
            photoSynced: false,
            completedFoldCount: source.completedFoldCount,
            autolyseActualMinutes: source.autolyseActualMinutes,
            bulkActualMinutes: source.bulkActualMinutes,
            coldProofActualMinutes: coldProofMin,
            bakeActualMinutes: 0,
            coolingActualMinutes: 0,
            ambientTempC: source.ambientTempC,
            tempSamples: source.tempSamples,
            forecastPoints: source.forecastPoints
        )

        var updatedList = bakes.map { $0.id == source.id ? updatedSource : $0 }
        updatedList.append(childLoaf)
        return (updatedList, updatedSource, childLoaf)
    }

    public static func toCooling(_ bake: BakeSession, nowMs: Int64) -> BakeSession {
        guard bake.bakeStage == .baking else { return bake }
        let bakeElapsed = min(max(0, bake.currentStageElapsedMs(nowMs: nowMs)), bake.currentStageDurationMs(nowMs: nowMs))
        var next = bake
        next.accumulatedPrepMs += bakeElapsed
        next.bakeActualMinutes = max(0, Int(bakeElapsed / 60_000))
        next.bakeStage = .completed
        next.status = .running
        next.startTimestamp = nowMs
        next.pausedElapsedMs = 0
        next.checkedIds = []
        next.triggeredIds = []
        next.activeAlertId = nil
        return next
    }

    public static func toFinished(_ bake: BakeSession, nowMs: Int64) -> BakeSession {
        guard bake.bakeStage == .baking || bake.bakeStage == .completed else { return bake }
        var next = bake
        if bake.bakeStage == .baking {
            let elapsed = min(max(0, bake.currentStageElapsedMs(nowMs: nowMs)), bake.currentStageDurationMs(nowMs: nowMs))
            next.accumulatedPrepMs += elapsed
            next.bakeActualMinutes = max(0, Int(elapsed / 60_000))
        } else {
            let coolingElapsed = min(max(0, bake.currentStageElapsedMs(nowMs: nowMs)), bake.currentStageDurationMs(nowMs: nowMs))
            next.coolingActualMinutes = max(0, Int(coolingElapsed / 60_000))
        }
        next.bakeStage = .completed
        next.status = .finished
        next.startTimestamp = nil
        next.pausedElapsedMs = next.currentStageDurationMs(nowMs: nowMs)
        next.activeAlertId = nil
        return next
    }

    public static func adjustOvenPhaseMinutes(
        _ bake: BakeSession,
        phase: OvenPhase,
        deltaMin: Int,
        nowMs: Int64
    ) -> BakeSession {
        guard bake.bakeStage == .baking, bake.status != .finished, deltaMin != 0 else { return bake }
        let base = ScalingCalculator.timings(
            flourGrams: bake.flourGrams,
            loafCount: bake.loafCount,
            ambientTempC: bake.ambientTempC,
            flourMix: bake.flourMix
        )
        let current = bake.currentTimings(nowMs: nowMs)
        let currentMin = current.ovenDurationMinutes(phase)
        let baseMin = base.ovenDurationMinutes(phase)

        var minAllowed = ScalingCalculator.minOvenPhaseMinutes
        if bake.status == .running || bake.status == .paused {
            let elapsed = bake.currentStageElapsedMs(nowMs: nowMs)
            let phaseStart = current.ovenPhaseStartOffsetMs(phase)
            if elapsed >= phaseStart {
                let elapsedInPhase = max(0, elapsed - phaseStart)
                let minRem = max(ScalingCalculator.minOvenPhaseMinutes, Int(elapsedInPhase / 60_000) + 1)
                minAllowed = max(minAllowed, minRem)
            }
        }

        let targetMin = min(max(currentMin + deltaMin, minAllowed), ScalingCalculator.maxOvenPhaseMinutes)
        if targetMin == currentMin { return bake }
        let newDelta = targetMin - baseMin

        var next = bake
        switch phase {
        case .closed: next.ovenClosedDeltaMin = newDelta
        case .open: next.ovenOpenDeltaMin = newDelta
        case .upsideDown: next.ovenUpsideDownDeltaMin = newDelta
        }
        return next
    }

    public static func restoreActiveBakes(
        existing: [BakeSession],
        remote: [PersistedBakeRecord],
        nowMs: Int64 = BakeSession.currentEpochMs()
    ) -> [BakeSession] {
        let unfinished = remote.filter { rec in
            let stage = BakeStage.fromCode(rec.bakeStage)
            let status = TimerStatus.fromCode(rec.timerStatus)
            return stage != .completed && (stage != .preparation || status != .idle)
        }
        guard !unfinished.isEmpty else { return existing }

        var existingUuids = Set(
            existing
                .map { $0.serverUuid.trimmingCharacters(in: .whitespacesAndNewlines) }
                .filter { !$0.isEmpty }
        )

        var toImport: [PersistedBakeRecord] = []
        for rec in unfinished {
            let uuid = rec.bakeUuid.trimmingCharacters(in: .whitespacesAndNewlines)
            guard !uuid.isEmpty, !existingUuids.contains(uuid) else { continue }
            existingUuids.insert(uuid)
            toImport.append(rec)
        }
        guard !toImport.isEmpty else { return existing }

        let isSinglePristineBlank: Bool = {
            guard existing.count == 1, let first = existing.first else { return false }
            return first.bakeStage == .preparation &&
                first.status == .idle &&
                first.checkedIngredients.isEmpty &&
                first.checkedIds.isEmpty &&
                first.name.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty &&
                first.accumulatedPrepMs == 0
        }()

        var working = isSinglePristineBlank ? [] : existing
        for rec in toImport {
            if working.count >= BakeSession.maxConcurrentBakes { break }
            let slot = BakeSession.allocateNextSlot(existing: working)
            let session = rec.toBakeSession(slot: slot, nowMs: nowMs)
            working.append(session)
        }
        return working.isEmpty ? existing : working
    }

    public static func resolveAlarmTarget(
        bake: BakeSession,
        alertId: Int,
        strings: CrumbStrings,
        nowMs: Int64 = BakeSession.currentEpochMs()
    ) -> BakeAlarmTarget? {
        let timings = bake.currentTimings(nowMs: nowMs)
        let baseStart = bake.effectiveStartTimestamp(nowMs: nowMs)

        switch alertId {
        case 1...BakeConstants.finalBulkStepId:
            let steps = bake.scaledBulkSteps(nowMs: nowMs)
            guard let step = steps.first(where: { $0.id == alertId }) else { return nil }
            let scheduledAt = baseStart + step.offsetMs
            let clock = TimeFormatting.formatClock(scheduledAt)
            let title = step.id == BakeConstants.finalBulkStepId
                ? strings.alertFinalTitle
                : strings.alertStepTitle(step.name(strings.lang))
            let subtitle = strings.alertSub(offset: step.offsetLabel, clock: clock)
            return BakeAlarmTarget(
                id: step.id,
                kind: .bulkStep(step),
                isFinalInStage: step.id == BakeConstants.finalBulkStepId,
                offsetMs: step.offsetMs,
                scheduledAtMs: scheduledAt,
                title: title,
                subtitle: subtitle
            )

        case BakeConstants.targetIdAutolyse:
            let minutes = BakeConstants.autolyseMinutes
            let offsetMs = Int64(minutes) * 60_000
            let scheduledAt = baseStart + offsetMs
            let clock = TimeFormatting.formatClock(scheduledAt)
            return BakeAlarmTarget(
                id: alertId,
                kind: .autolyse(durationMinutes: minutes),
                isFinalInStage: true,
                offsetMs: offsetMs,
                scheduledAtMs: scheduledAt,
                title: strings.alertAutolyseTitle,
                subtitle: strings.alertAutolyseSub(minutes: minutes, clock: clock)
            )

        case BakeConstants.targetIdFirstShaping:
            let minutes = timings.firstShapingMinutes
            let offsetMs = Int64(minutes) * 60_000
            let scheduledAt = baseStart + offsetMs
            let clock = TimeFormatting.formatClock(scheduledAt)
            return BakeAlarmTarget(
                id: alertId,
                kind: .firstShaping(durationMinutes: minutes),
                isFinalInStage: true,
                offsetMs: offsetMs,
                scheduledAtMs: scheduledAt,
                title: strings.alertFirstShapingTitle,
                subtitle: strings.alertFirstShapingSub(minutes: minutes, clock: clock)
            )

        case BakeConstants.targetIdOvenClosed:
            let minutes = timings.closedOvenMinutes
            let tempC = timings.closedOvenTempC
            let offsetMs = timings.ovenPhaseEndOffsetMs(.closed)
            let scheduledAt = baseStart + offsetMs
            let clock = TimeFormatting.formatClock(scheduledAt)
            return BakeAlarmTarget(
                id: alertId,
                kind: .ovenPhase(phase: .closed, durationMinutes: minutes, tempC: tempC),
                isFinalInStage: false,
                offsetMs: offsetMs,
                scheduledAtMs: scheduledAt,
                title: strings.alertOvenClosedTitle,
                subtitle: strings.alertOvenPhaseSub(minutes: minutes, tempC: tempC, clock: clock)
            )

        case BakeConstants.targetIdOvenOpen:
            let minutes = timings.openOvenMinutes
            let tempC = timings.openOvenTempC
            let offsetMs = timings.ovenPhaseEndOffsetMs(.open)
            let scheduledAt = baseStart + offsetMs
            let clock = TimeFormatting.formatClock(scheduledAt)
            return BakeAlarmTarget(
                id: alertId,
                kind: .ovenPhase(phase: .open, durationMinutes: minutes, tempC: tempC),
                isFinalInStage: false,
                offsetMs: offsetMs,
                scheduledAtMs: scheduledAt,
                title: strings.alertOvenOpenTitle,
                subtitle: strings.alertOvenPhaseSub(minutes: minutes, tempC: tempC, clock: clock)
            )

        case BakeConstants.targetIdOvenUpsideDown:
            let minutes = timings.upsideDownMinutes
            let tempC = timings.upsideDownTempC
            let offsetMs = timings.ovenPhaseEndOffsetMs(.upsideDown)
            let scheduledAt = baseStart + offsetMs
            let clock = TimeFormatting.formatClock(scheduledAt)
            return BakeAlarmTarget(
                id: alertId,
                kind: .ovenPhase(phase: .upsideDown, durationMinutes: minutes, tempC: tempC),
                isFinalInStage: true,
                offsetMs: offsetMs,
                scheduledAtMs: scheduledAt,
                title: strings.alertOvenUpsideDownTitle,
                subtitle: strings.alertOvenPhaseSub(minutes: minutes, tempC: tempC, clock: clock)
            )

        case BakeConstants.targetIdOvenOvertime:
            let minutes = BakeConstants.ovenOvertimeMinutes
            let offsetMs = timings.totalBakingDurationMs + Int64(minutes) * 60_000
            let scheduledAt = baseStart + offsetMs
            let clock = TimeFormatting.formatClock(scheduledAt)
            return BakeAlarmTarget(
                id: alertId,
                kind: .ovenOvertime(overtimeMinutes: minutes),
                isFinalInStage: true,
                offsetMs: offsetMs,
                scheduledAtMs: scheduledAt,
                title: strings.alertOvenOvertimeTitle,
                subtitle: strings.alertOvenOvertimeSub(minutes: minutes, clock: clock)
            )

        case BakeConstants.targetIdCooling:
            let minutes = timings.coolingMinutes
            let offsetMs = Int64(minutes) * 60_000
            let scheduledAt = baseStart + offsetMs
            let clock = TimeFormatting.formatClock(scheduledAt)
            return BakeAlarmTarget(
                id: alertId,
                kind: .cooling(durationMinutes: minutes),
                isFinalInStage: true,
                offsetMs: offsetMs,
                scheduledAtMs: scheduledAt,
                title: strings.alertCoolingTitle,
                subtitle: strings.alertCoolingSub(minutes: minutes, clock: clock)
            )

        default:
            return nil
        }
    }
}
