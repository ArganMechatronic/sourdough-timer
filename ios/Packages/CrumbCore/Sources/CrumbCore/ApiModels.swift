import Foundation

public struct BakeIngredientPayload: Codable, Equatable, Sendable {
    public let sku: String
    public let category: String
    public let name: String
    public let grams: Double
    public let bakersPct: Double
    public let flourSharePct: Double?
    public let brandOrOrigin: String
    public let lotOrSkuNote: String

    enum CodingKeys: String, CodingKey {
        case sku, category, name, grams
        case bakersPct = "bakers_pct"
        case flourSharePct = "flour_share_pct"
        case brandOrOrigin = "brand_or_origin"
        case lotOrSkuNote = "lot_or_sku_note"
    }

    public init(
        sku: String,
        category: String,
        name: String,
        grams: Double,
        bakersPct: Double,
        flourSharePct: Double? = nil,
        brandOrOrigin: String = "",
        lotOrSkuNote: String = ""
    ) {
        self.sku = sku
        self.category = category
        self.name = name
        self.grams = grams
        self.bakersPct = bakersPct
        self.flourSharePct = flourSharePct
        self.brandOrOrigin = brandOrOrigin
        self.lotOrSkuNote = lotOrSkuNote
    }
}

public struct BakeSyncPayload: Codable, Equatable, Sendable {
    public let bakeUuid: String
    public let breadCooked: String
    public let date: String
    public let weightGrams: Int
    public let prepTimeMinutes: Int
    public let loafCount: Int
    public let flourGrams: Int
    public let slot: Int
    public let bakeStage: String
    public let ovenPhase: String
    public let timerStatus: String
    public let accumulatedPrepMs: Int64
    public let fridgeStartMs: Int64?
    public let stageStartMs: Int64?
    public let pausedElapsedMs: Int64
    public let checkedSteps: [Int]
    public let checkedIngredients: [String]
    public let notes: String
    public let presetId: String
    public let hydrationPct: Double
    public let waterGrams: Int
    public let saltGrams: Int
    public let starterGrams: Int
    public let totalSeedGrams: Int
    public let foldCount: Int
    public let completedFoldCount: Int
    public let autolyseMinutes: Int
    public let bulkMinutes: Int
    public let coldProofMinutes: Int
    public let bakeMinutes: Int
    public let coolingMinutes: Int
    public let ambientTempC: Double?
    public let outcome: String
    public let ingredients: [BakeIngredientPayload]
    // v4 extensions
    public let parentBakeUuid: String?
    public let batchUuid: String
    public let shareWithFamily: Bool
    public let expectedVersion: Int?
    public let ovenClosedDeltaMin: Int
    public let ovenOpenDeltaMin: Int
    public let ovenUpsideDownDeltaMin: Int
    public let tempSamples: [TempSample]
    public let forecastPoints: [HourlyTempForecast]

    enum CodingKeys: String, CodingKey {
        case bakeUuid = "bake_uuid"
        case breadCooked = "bread_cooked"
        case date
        case weightGrams = "weight_grams"
        case prepTimeMinutes = "prep_time_minutes"
        case loafCount = "loaf_count"
        case flourGrams = "flour_grams"
        case slot
        case bakeStage = "bake_stage"
        case ovenPhase = "oven_phase"
        case timerStatus = "timer_status"
        case accumulatedPrepMs = "accumulated_prep_ms"
        case fridgeStartMs = "fridge_start_ms"
        case stageStartMs = "stage_start_ms"
        case pausedElapsedMs = "paused_elapsed_ms"
        case checkedSteps = "checked_steps"
        case checkedIngredients = "checked_ingredients"
        case notes
        case presetId = "preset_id"
        case hydrationPct = "hydration_pct"
        case waterGrams = "water_grams"
        case saltGrams = "salt_grams"
        case starterGrams = "starter_grams"
        case totalSeedGrams = "total_seed_grams"
        case foldCount = "fold_count"
        case completedFoldCount = "completed_fold_count"
        case autolyseMinutes = "autolyse_minutes"
        case bulkMinutes = "bulk_minutes"
        case coldProofMinutes = "cold_proof_minutes"
        case bakeMinutes = "bake_minutes"
        case coolingMinutes = "cooling_minutes"
        case ambientTempC = "ambient_temp_c"
        case outcome
        case ingredients
        case parentBakeUuid = "parent_bake_uuid"
        case batchUuid = "batch_uuid"
        case shareWithFamily = "share_with_family"
        case expectedVersion = "expected_version"
        case ovenClosedDeltaMin = "oven_closed_delta_min"
        case ovenOpenDeltaMin = "oven_open_delta_min"
        case ovenUpsideDownDeltaMin = "oven_upside_down_delta_min"
        case tempSamples = "temp_samples"
        case forecastPoints = "forecast_points"
    }

    public static func from(
        bake: BakeSession,
        lang: AppLanguage,
        nowMs: Int64 = BakeSession.currentEpochMs(),
        includeExpectedVersion: Bool = false
    ) -> BakeSyncPayload {
        let ing = bake.currentIngredients()
        let uuid = bake.serverUuid.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
            ? UUID().uuidString.lowercased()
            : bake.serverUuid.trimmingCharacters(in: .whitespacesAndNewlines)
        let batchUuid = bake.batchUuid.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
            ? uuid
            : bake.batchUuid.trimmingCharacters(in: .whitespacesAndNewlines)
        let trimmedName = bake.name.trimmingCharacters(in: .whitespacesAndNewlines)
        let breadName = trimmedName.isEmpty
            ? (lang == .fr ? "Pain au levain • \(bake.flourGrams)g" : "Country Sourdough • \(bake.flourGrams)g")
            : trimmedName
        let prepMin = max(0, Int(bake.totalBakePrepMs(nowMs: nowMs) / 60_000))
        let liveFoldCount: Int = {
            if bake.completedFoldCount > 0 { return bake.completedFoldCount }
            if bake.bakeStage == .bulkFermentation {
                return bake.checkedIds.filter { (1...BakeConstants.bulkFoldCount).contains($0) }.count
            }
            return 0
        }()
        let autolyseMin = bake.autolyseActualMinutes > 0
            ? bake.autolyseActualMinutes
            : (bake.bakeStage == .preparation ? max(0, Int(bake.currentStageElapsedMs(nowMs: nowMs) / 60_000)) : 0)
        let bulkMin = bake.bulkActualMinutes > 0
            ? bake.bulkActualMinutes
            : (bake.bakeStage == .bulkFermentation ? max(0, Int(bake.currentStageElapsedMs(nowMs: nowMs) / 60_000)) : 0)
        let coldProofMin = bake.coldProofActualMinutes > 0
            ? bake.coldProofActualMinutes
            : (bake.bakeStage == .coldProof ? max(0, Int(bake.fridgeElapsedMs(nowMs: nowMs) / 60_000)) : 0)
        let bakeMin = bake.bakeActualMinutes > 0
            ? bake.bakeActualMinutes
            : (bake.bakeStage == .baking ? max(0, Int(bake.currentStageElapsedMs(nowMs: nowMs) / 60_000)) : 0)
        let coolingMin = bake.coolingActualMinutes > 0
            ? bake.coolingActualMinutes
            : (bake.bakeStage == .completed ? max(0, Int(bake.currentStageElapsedMs(nowMs: nowMs) / 60_000)) : 0)

        let isoFormatter = ISO8601DateFormatter()
        isoFormatter.formatOptions = [.withInternetDateTime]
        let isoDate = isoFormatter.string(from: Date(timeIntervalSince1970: TimeInterval(nowMs) / 1000.0))

        return BakeSyncPayload(
            bakeUuid: uuid,
            breadCooked: breadName,
            date: isoDate,
            weightGrams: max(1, ing.totalDoughWeightGrams),
            prepTimeMinutes: prepMin,
            loafCount: max(1, bake.loafCount),
            flourGrams: ScalingCalculator.clampFlourGrams(bake.flourGrams),
            slot: max(0, bake.slot),
            bakeStage: bake.bakeStage.code,
            ovenPhase: bake.ovenPhase.code,
            timerStatus: bake.status.code,
            accumulatedPrepMs: max(0, bake.accumulatedPrepMs),
            fridgeStartMs: bake.fridgeStartTimestamp,
            stageStartMs: bake.startTimestamp,
            pausedElapsedMs: max(0, bake.pausedElapsedMs),
            checkedSteps: bake.checkedIds.sorted(),
            checkedIngredients: bake.checkedIngredients.sorted(),
            notes: "",
            presetId: ing.flourMix.presetId,
            hydrationPct: ing.hydrationPct,
            waterGrams: ing.waterNominalGrams,
            saltGrams: ing.saltGrams,
            starterGrams: ing.activeStarterGrams,
            totalSeedGrams: ing.totalSeedGrams,
            foldCount: BakeConstants.bulkFoldCount,
            completedFoldCount: liveFoldCount,
            autolyseMinutes: autolyseMin,
            bulkMinutes: bulkMin,
            coldProofMinutes: coldProofMin,
            bakeMinutes: bakeMin,
            coolingMinutes: coolingMin,
            ambientTempC: ScalingCalculator.clampAmbientTempC(bake.ambientTempC),
            outcome: "unknown",
            ingredients: ScalingCalculator.buildIngredientPayloads(
                flourGrams: bake.flourGrams,
                loafCount: bake.loafCount,
                flourMix: bake.flourMix
            ),
            parentBakeUuid: bake.parentBakeUuid,
            batchUuid: batchUuid,
            shareWithFamily: bake.shareWithFamily,
            expectedVersion: includeExpectedVersion ? bake.version : nil,
            ovenClosedDeltaMin: bake.ovenClosedDeltaMin,
            ovenOpenDeltaMin: bake.ovenOpenDeltaMin,
            ovenUpsideDownDeltaMin: bake.ovenUpsideDownDeltaMin,
            tempSamples: bake.tempSamples,
            forecastPoints: bake.forecastPoints
        )
    }
}

public struct PersistedBakeRecord: Codable, Equatable, Identifiable, Sendable {
    public let id: Int
    public let bakeUuid: String
    public let breadCooked: String
    public let date: String
    public let weightGrams: Int
    public let prepTimeMinutes: Int
    public let loafCount: Int
    public let createdAt: String
    public let flourGrams: Int
    public let slot: Int
    public let bakeStage: String
    public let ovenPhase: String
    public let timerStatus: String
    public let accumulatedPrepMs: Int64
    public let fridgeStartMs: Int64?
    public let stageStartMs: Int64?
    public let pausedElapsedMs: Int64
    public let checkedSteps: [Int]
    public let checkedIngredients: [String]
    public let notes: String
    public let updatedAt: String
    public let presetId: String
    public let hydrationPct: Double
    public let waterGrams: Int
    public let saltGrams: Int
    public let starterGrams: Int
    public let totalSeedGrams: Int
    public let foldCount: Int
    public let completedFoldCount: Int
    public let autolyseMinutes: Int
    public let bulkMinutes: Int
    public let coldProofMinutes: Int
    public let bakeMinutes: Int
    public let coolingMinutes: Int
    public let ambientTempC: Double?
    public let outcome: String
    public let ingredients: [BakeIngredientPayload]
    public let photoCount: Int
    public let primaryPhotoUrl: String?
    // v4 fields
    public let parentBakeUuid: String?
    public let batchUuid: String
    public let userUuid: String?
    public let familyId: Int?
    public let shareWithFamily: Bool
    public let version: Int
    public let lastUpdatedByName: String
    public let ovenClosedDeltaMin: Int
    public let ovenOpenDeltaMin: Int
    public let ovenUpsideDownDeltaMin: Int
    public let tempSamples: [TempSample]
    public let forecastPoints: [HourlyTempForecast]

    enum CodingKeys: String, CodingKey {
        case id
        case bakeUuid = "bake_uuid"
        case breadCooked = "bread_cooked"
        case date
        case weightGrams = "weight_grams"
        case prepTimeMinutes = "prep_time_minutes"
        case loafCount = "loaf_count"
        case createdAt = "created_at"
        case flourGrams = "flour_grams"
        case slot
        case bakeStage = "bake_stage"
        case ovenPhase = "oven_phase"
        case timerStatus = "timer_status"
        case accumulatedPrepMs = "accumulated_prep_ms"
        case fridgeStartMs = "fridge_start_ms"
        case stageStartMs = "stage_start_ms"
        case pausedElapsedMs = "paused_elapsed_ms"
        case checkedSteps = "checked_steps"
        case checkedIngredients = "checked_ingredients"
        case notes
        case updatedAt = "updated_at"
        case presetId = "preset_id"
        case hydrationPct = "hydration_pct"
        case waterGrams = "water_grams"
        case saltGrams = "salt_grams"
        case starterGrams = "starter_grams"
        case totalSeedGrams = "total_seed_grams"
        case foldCount = "fold_count"
        case completedFoldCount = "completed_fold_count"
        case autolyseMinutes = "autolyse_minutes"
        case bulkMinutes = "bulk_minutes"
        case coldProofMinutes = "cold_proof_minutes"
        case bakeMinutes = "bake_minutes"
        case coolingMinutes = "cooling_minutes"
        case ambientTempC = "ambient_temp_c"
        case outcome
        case ingredients
        case photoCount = "photo_count"
        case primaryPhotoUrl = "primary_photo_url"
        case parentBakeUuid = "parent_bake_uuid"
        case batchUuid = "batch_uuid"
        case userUuid = "user_uuid"
        case familyId = "family_id"
        case shareWithFamily = "share_with_family"
        case version
        case lastUpdatedByName = "last_updated_by_name"
        case ovenClosedDeltaMin = "oven_closed_delta_min"
        case ovenOpenDeltaMin = "oven_open_delta_min"
        case ovenUpsideDownDeltaMin = "oven_upside_down_delta_min"
        case tempSamples = "temp_samples"
        case forecastPoints = "forecast_points"
    }

    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decode(Int.self, forKey: .id)
        bakeUuid = try c.decode(String.self, forKey: .bakeUuid)
        breadCooked = try c.decode(String.self, forKey: .breadCooked)
        date = try c.decode(String.self, forKey: .date)
        weightGrams = try c.decode(Int.self, forKey: .weightGrams)
        prepTimeMinutes = try c.decode(Int.self, forKey: .prepTimeMinutes)
        loafCount = try c.decode(Int.self, forKey: .loafCount)
        createdAt = try c.decode(String.self, forKey: .createdAt)
        flourGrams = try c.decodeIfPresent(Int.self, forKey: .flourGrams) ?? ScalingCalculator.defaultFlourGrams
        slot = try c.decodeIfPresent(Int.self, forKey: .slot) ?? 0
        bakeStage = try c.decodeIfPresent(String.self, forKey: .bakeStage) ?? BakeStage.completed.code
        ovenPhase = try c.decodeIfPresent(String.self, forKey: .ovenPhase) ?? OvenPhase.closed.code
        timerStatus = try c.decodeIfPresent(String.self, forKey: .timerStatus) ?? TimerStatus.finished.code
        accumulatedPrepMs = try c.decodeIfPresent(Int64.self, forKey: .accumulatedPrepMs) ?? 0
        fridgeStartMs = try c.decodeIfPresent(Int64.self, forKey: .fridgeStartMs)
        stageStartMs = try c.decodeIfPresent(Int64.self, forKey: .stageStartMs)
        pausedElapsedMs = try c.decodeIfPresent(Int64.self, forKey: .pausedElapsedMs) ?? 0
        checkedSteps = try c.decodeIfPresent([Int].self, forKey: .checkedSteps) ?? []
        checkedIngredients = try c.decodeIfPresent([String].self, forKey: .checkedIngredients) ?? []
        notes = try c.decodeIfPresent(String.self, forKey: .notes) ?? ""
        updatedAt = try c.decodeIfPresent(String.self, forKey: .updatedAt) ?? ""
        presetId = try c.decodeIfPresent(String.self, forKey: .presetId) ?? FlourMixPreset.classicCountry.id
        hydrationPct = try c.decodeIfPresent(Double.self, forKey: .hydrationPct) ?? 72.0
        waterGrams = try c.decodeIfPresent(Int.self, forKey: .waterGrams) ?? 360
        saltGrams = try c.decodeIfPresent(Int.self, forKey: .saltGrams) ?? 11
        starterGrams = try c.decodeIfPresent(Int.self, forKey: .starterGrams) ?? 100
        totalSeedGrams = try c.decodeIfPresent(Int.self, forKey: .totalSeedGrams) ?? 0
        foldCount = try c.decodeIfPresent(Int.self, forKey: .foldCount) ?? BakeConstants.bulkFoldCount
        completedFoldCount = try c.decodeIfPresent(Int.self, forKey: .completedFoldCount) ?? 0
        autolyseMinutes = try c.decodeIfPresent(Int.self, forKey: .autolyseMinutes) ?? 0
        bulkMinutes = try c.decodeIfPresent(Int.self, forKey: .bulkMinutes) ?? 300
        coldProofMinutes = try c.decodeIfPresent(Int.self, forKey: .coldProofMinutes) ?? 0
        bakeMinutes = try c.decodeIfPresent(Int.self, forKey: .bakeMinutes) ?? 50
        coolingMinutes = try c.decodeIfPresent(Int.self, forKey: .coolingMinutes) ?? 60
        ambientTempC = try c.decodeIfPresent(Double.self, forKey: .ambientTempC)
        outcome = try c.decodeIfPresent(String.self, forKey: .outcome) ?? "unknown"
        ingredients = try c.decodeIfPresent([BakeIngredientPayload].self, forKey: .ingredients) ?? []
        photoCount = try c.decodeIfPresent(Int.self, forKey: .photoCount) ?? 0
        primaryPhotoUrl = try c.decodeIfPresent(String.self, forKey: .primaryPhotoUrl)
        parentBakeUuid = try c.decodeIfPresent(String.self, forKey: .parentBakeUuid)
        batchUuid = try c.decodeIfPresent(String.self, forKey: .batchUuid) ?? bakeUuid
        userUuid = try c.decodeIfPresent(String.self, forKey: .userUuid)
        familyId = try c.decodeIfPresent(Int.self, forKey: .familyId)
        shareWithFamily = try c.decodeIfPresent(Bool.self, forKey: .shareWithFamily) ?? true
        version = try c.decodeIfPresent(Int.self, forKey: .version) ?? 1
        lastUpdatedByName = try c.decodeIfPresent(String.self, forKey: .lastUpdatedByName) ?? ""
        ovenClosedDeltaMin = try c.decodeIfPresent(Int.self, forKey: .ovenClosedDeltaMin) ?? 0
        ovenOpenDeltaMin = try c.decodeIfPresent(Int.self, forKey: .ovenOpenDeltaMin) ?? 0
        ovenUpsideDownDeltaMin = try c.decodeIfPresent(Int.self, forKey: .ovenUpsideDownDeltaMin) ?? 0
        tempSamples = try c.decodeIfPresent([TempSample].self, forKey: .tempSamples) ?? []
        forecastPoints = try c.decodeIfPresent([HourlyTempForecast].self, forKey: .forecastPoints) ?? []
    }

    public func toBakeSession(slot overrideSlot: Int? = nil) -> BakeSession {
        let resolvedMix = reconstructFlourMix()
        return BakeSession(
            id: "bake-\(bakeUuid)",
            slot: overrideSlot ?? slot,
            name: breadCooked,
            createdAtMs: BakeSession.currentEpochMs(),
            flourGrams: ScalingCalculator.clampFlourGrams(flourGrams),
            loafCount: ScalingCalculator.clampLoafCount(loafCount),
            bakeStage: BakeStage.fromCode(bakeStage),
            ovenPhase: OvenPhase.fromCode(ovenPhase),
            fridgeStartTimestamp: fridgeStartMs,
            accumulatedPrepMs: accumulatedPrepMs,
            checkedIngredients: Set(checkedIngredients),
            status: TimerStatus.fromCode(timerStatus),
            startTimestamp: stageStartMs,
            pausedElapsedMs: pausedElapsedMs,
            checkedIds: Set(checkedSteps),
            triggeredIds: Set(checkedSteps),
            activeAlertId: nil,
            serverUuid: bakeUuid,
            parentBakeUuid: parentBakeUuid,
            batchUuid: batchUuid.isEmpty ? bakeUuid : batchUuid,
            version: version,
            shareWithFamily: shareWithFamily,
            lastUpdatedByName: lastUpdatedByName,
            syncStatus: .synced,
            lastSyncError: nil,
            flourMix: resolvedMix,
            localPhotoPath: nil,
            photoSynced: photoCount > 0,
            completedFoldCount: completedFoldCount,
            autolyseActualMinutes: autolyseMinutes,
            bulkActualMinutes: bulkMinutes,
            coldProofActualMinutes: coldProofMinutes,
            bakeActualMinutes: bakeMinutes,
            coolingActualMinutes: coolingMinutes,
            ambientTempC: ScalingCalculator.clampAmbientTempC(ambientTempC ?? ScalingCalculator.defaultAmbientTempC),
            ovenClosedDeltaMin: ovenClosedDeltaMin,
            ovenOpenDeltaMin: ovenOpenDeltaMin,
            ovenUpsideDownDeltaMin: ovenUpsideDownDeltaMin,
            tempSamples: tempSamples,
            forecastPoints: forecastPoints
        )
    }

    private func reconstructFlourMix() -> FlourMixConfig {
        let flours = ingredients.filter { $0.category == "flour" }
        let seeds = ingredients.filter { $0.category == "seed" }.map {
            SeedAddition(sku: $0.sku, bakerPct: Int($0.bakersPct.rounded()))
        }
        if let preset = FlourMixPreset.fromId(presetId), flours.isEmpty && seeds.isEmpty {
            var cfg = preset.toConfig()
            cfg.hydrationPct = FlourMixConfig.clampHydration(hydrationPct)
            return cfg.normalized()
        }
        let white = Int((flours.first(where: { $0.sku == IngredientSkus.flourWheatWhite })?.flourSharePct ?? 46).rounded())
        let whole = Int((flours.first(where: { $0.sku == IngredientSkus.flourWheatWholemeal })?.flourSharePct ?? 46).rounded())
        let rye = Int((flours.first(where: { $0.sku == IngredientSkus.flourRyeDark })?.flourSharePct ?? 8).rounded())
        return FlourMixConfig(
            presetId: presetId,
            whiteWheatPct: flours.isEmpty ? 46 : white,
            wholemealPct: flours.isEmpty ? 46 : whole,
            ryePct: flours.isEmpty ? 8 : rye,
            seeds: seeds,
            hydrationPct: hydrationPct,
            basePresetHydrationPct: hydrationPct,
            hydrationCustomized: true
        ).normalized()
    }
}

public struct ServerHealthStatus: Codable, Equatable, Sendable {
    public let status: String
    public let schemaVersion: Int
    public let authConfigured: Bool?

    enum CodingKeys: String, CodingKey {
        case status
        case schemaVersion = "schema_version"
        case authConfigured = "auth_configured"
    }
}

public struct BakeListResponse: Codable, Equatable, Sendable {
    public let bakes: [PersistedBakeRecord]
}

public struct BatchSyncResponse: Codable, Equatable, Sendable {
    public let bakes: [PersistedBakeRecord]
    public let syncedCount: Int

    enum CodingKeys: String, CodingKey {
        case bakes
        case syncedCount = "synced_count"
    }
}

public struct UploadedPhotoRecord: Codable, Equatable, Sendable {
    public let id: Int
    public let photoUuid: String
    public let bakeUuid: String
    public let mimeType: String
    public let fileSizeBytes: Int
    public let sha256Hex: String
    public let widthPx: Int?
    public let heightPx: Int?
    public let caption: String
    public let isPrimary: Bool
    public let url: String
    public let createdAt: String

    enum CodingKeys: String, CodingKey {
        case id
        case photoUuid = "photo_uuid"
        case bakeUuid = "bake_uuid"
        case mimeType = "mime_type"
        case fileSizeBytes = "file_size_bytes"
        case sha256Hex = "sha256_hex"
        case widthPx = "width_px"
        case heightPx = "height_px"
        case caption
        case isPrimary = "is_primary"
        case url
        case createdAt = "created_at"
    }
}

// MARK: - Expanded v4 Stats

public struct FlourMixTotals: Codable, Equatable, Sendable {
    public let whiteWheatGrams: Double
    public let wholemealGrams: Double
    public let ryeGrams: Double
    public let speltGrams: Double
    public let seedGrams: Double

    enum CodingKeys: String, CodingKey {
        case whiteWheatGrams = "white_wheat_grams"
        case wholemealGrams = "wholemeal_grams"
        case ryeGrams = "rye_grams"
        case speltGrams = "spelt_grams"
        case seedGrams = "seed_grams"
    }
}

public struct PresetStat: Codable, Equatable, Identifiable, Sendable {
    public var id: String { presetId }
    public let presetId: String
    public let bakeCount: Int
    public let totalFlourGrams: Int

    enum CodingKeys: String, CodingKey {
        case presetId = "preset_id"
        case bakeCount = "bake_count"
        case totalFlourGrams = "total_flour_grams"
    }
}

public struct SeedStat: Codable, Equatable, Identifiable, Sendable {
    public var id: String { sku }
    public let sku: String
    public let nameEn: String
    public let nameFr: String
    public let totalGrams: Double
    public let bakeCount: Int

    enum CodingKeys: String, CodingKey {
        case sku
        case nameEn = "name_en"
        case nameFr = "name_fr"
        case totalGrams = "total_grams"
        case bakeCount = "bake_count"
    }
}

public struct RecentBakeStat: Codable, Equatable, Identifiable, Sendable {
    public var id: String { bakeUuid }
    public let bakeUuid: String
    public let breadCooked: String
    public let cookedDate: String
    public let flourGrams: Int
    public let weightGrams: Int
    public let hydrationPct: Double
    public let loafCount: Int
    public let prepTimeMinutes: Int
    public let presetId: String
    public let bakeStage: String
    public let hasPhoto: Bool
    public let primaryPhotoUrl: String?

    enum CodingKeys: String, CodingKey {
        case bakeUuid = "bake_uuid"
        case breadCooked = "bread_cooked"
        case cookedDate = "cooked_date"
        case flourGrams = "flour_grams"
        case weightGrams = "weight_grams"
        case hydrationPct = "hydration_pct"
        case loafCount = "loaf_count"
        case prepTimeMinutes = "prep_time_minutes"
        case presetId = "preset_id"
        case bakeStage = "bake_stage"
        case hasPhoto = "has_photo"
        case primaryPhotoUrl = "primary_photo_url"
    }
}

public struct CadenceStats: Codable, Equatable, Sendable {
    public let bakesLast7Days: Int
    public let bakesLast30Days: Int
    public let loavesLast30Days: Int
    public let currentWeeklyStreak: Int
    public let longestWeeklyStreak: Int

    enum CodingKeys: String, CodingKey {
        case bakesLast7Days = "bakes_last_7_days"
        case bakesLast30Days = "bakes_last_30_days"
        case loavesLast30Days = "loaves_last_30_days"
        case currentWeeklyStreak = "current_weekly_streak"
        case longestWeeklyStreak = "longest_weekly_streak"
    }
}

public struct WeeklyLoafOutput: Codable, Equatable, Identifiable, Sendable {
    public var id: String { week }
    public let week: String
    public let loaves: Int
    public let flourGrams: Int

    enum CodingKeys: String, CodingKey {
        case week, loaves
        case flourGrams = "flour_grams"
    }
}

public struct FermentationVelocityPoint: Codable, Equatable, Identifiable, Sendable {
    public var id: String { bakeUuid }
    public let bakeUuid: String
    public let cookedDate: String
    public let ambientTempC: Double?
    public let bulkMinutes: Int
    public let hydrationPct: Double
    public let presetId: String

    enum CodingKeys: String, CodingKey {
        case bakeUuid = "bake_uuid"
        case cookedDate = "cooked_date"
        case ambientTempC = "ambient_temp_c"
        case bulkMinutes = "bulk_minutes"
        case hydrationPct = "hydration_pct"
        case presetId = "preset_id"
    }
}

public struct ColdProofDistribution: Codable, Equatable, Sendable {
    public let under8h: Int
    public let optimal8_16h: Int
    public let optimal16_24h: Int
    public let over24h: Int

    enum CodingKeys: String, CodingKey {
        case under8h = "under_8h"
        case optimal8_16h = "optimal_8_16h"
        case optimal16_24h = "optimal_16_24h"
        case over24h = "over_24h"
    }
}

public struct SingleVsMultiLoafStats: Codable, Equatable, Sendable {
    public let singleLoafBatches: Int
    public let multiLoafBatches: Int
    public let totalBatches: Int

    enum CodingKeys: String, CodingKey {
        case singleLoafBatches = "single_loaf_batches"
        case multiLoafBatches = "multi_loaf_batches"
        case totalBatches = "total_batches"
    }
}

public struct HydrationSweetSpot: Codable, Equatable, Sendable {
    public let minPct: Double
    public let maxPct: Double
    public let avgPct: Double
    public let mostCommonPct: Double

    enum CodingKeys: String, CodingKey {
        case minPct = "min_pct"
        case maxPct = "max_pct"
        case avgPct = "avg_pct"
        case mostCommonPct = "most_common_pct"
    }
}

public struct OutcomeStat: Codable, Equatable, Identifiable, Sendable {
    public var id: String { outcome }
    public let outcome: String
    public let count: Int
}

public struct BakeStatsResponse: Codable, Equatable, Sendable {
    public let totalBakes: Int
    public let completedBakes: Int
    public let activeBakes: Int
    public let totalLoaves: Int
    public let totalFlourGrams: Int
    public let totalDoughWeightGrams: Int
    public let avgFlourGrams: Double
    public let avgHydrationPct: Double
    public let avgPrepTimeMinutes: Double
    public let totalPhotos: Int
    public let flourMixTotals: FlourMixTotals
    public let presetBreakdown: [PresetStat]
    public let seedBreakdown: [SeedStat]
    public let recentSeries: [RecentBakeStat]
    // v4 expanded insights
    public let totalBatches: Int?
    public let completedLoaves: Int?
    public let avgBulkMinutes: Double?
    public let avgAmbientTempC: Double?
    public let avgColdProofMinutes: Double?
    public let avgBakeMinutes: Double?
    public let cadence: CadenceStats?
    public let weeklyLoafOutput: [WeeklyLoafOutput]?
    public let fermentationVelocityPoints: [FermentationVelocityPoint]?
    public let coldProofDistribution: ColdProofDistribution?
    public let singleVsMultiLoaf: SingleVsMultiLoafStats?
    public let hydrationSweetSpot: HydrationSweetSpot?
    public let outcomeBreakdown: [OutcomeStat]?

    enum CodingKeys: String, CodingKey {
        case totalBakes = "total_bakes"
        case completedBakes = "completed_bakes"
        case activeBakes = "active_bakes"
        case totalLoaves = "total_loaves"
        case totalFlourGrams = "total_flour_grams"
        case totalDoughWeightGrams = "total_dough_weight_grams"
        case avgFlourGrams = "avg_flour_grams"
        case avgHydrationPct = "avg_hydration_pct"
        case avgPrepTimeMinutes = "avg_prep_time_minutes"
        case totalPhotos = "total_photos"
        case flourMixTotals = "flour_mix_totals"
        case presetBreakdown = "preset_breakdown"
        case seedBreakdown = "seed_breakdown"
        case recentSeries = "recent_series"
        case totalBatches = "total_batches"
        case completedLoaves = "completed_loaves"
        case avgBulkMinutes = "avg_bulk_minutes"
        case avgAmbientTempC = "avg_ambient_temp_c"
        case avgColdProofMinutes = "avg_cold_proof_minutes"
        case avgBakeMinutes = "avg_bake_minutes"
        case cadence
        case weeklyLoafOutput = "weekly_loaf_output"
        case fermentationVelocityPoints = "fermentation_velocity_points"
        case coldProofDistribution = "cold_proof_distribution"
        case singleVsMultiLoaf = "single_vs_multi_loaf"
        case hydrationSweetSpot = "hydration_sweet_spot"
        case outcomeBreakdown = "outcome_breakdown"
    }
}

// MARK: - Auth, Leaderboard, User Stats & Family Sharing

public struct CrumbUser: Codable, Equatable, Identifiable, Sendable {
    public var id: String { userUuid }
    public let userUuid: String
    public let email: String?
    public let displayName: String
    public let avatarUrl: String
    public let leaderboardOptIn: Bool
    public let familyId: Int?
    public let familyName: String?

    enum CodingKeys: String, CodingKey {
        case userUuid = "user_uuid"
        case email
        case displayName = "display_name"
        case avatarUrl = "avatar_url"
        case leaderboardOptIn = "leaderboard_opt_in"
        case familyId = "family_id"
        case familyName = "family_name"
    }
}

public struct AuthSessionResponse: Codable, Equatable, Sendable {
    public let token: String
    public let expiresAt: String
    public let user: CrumbUser

    enum CodingKeys: String, CodingKey {
        case token
        case expiresAt = "expires_at"
        case user
    }
}

public struct UserEnvelope: Codable, Equatable, Sendable {
    public let user: CrumbUser
}

public struct LeaderboardEntry: Codable, Equatable, Identifiable, Sendable {
    public var id: String { userUuid }
    public let rank: Int
    public let userUuid: String
    public let displayName: String
    public let avatarUrl: String
    public let totalLoaves: Int
    public let totalBatches: Int
    public let totalFlourGrams: Int
    public let currentWeeklyStreak: Int
    public let avgHydrationPct: Double

    enum CodingKeys: String, CodingKey {
        case rank
        case userUuid = "user_uuid"
        case displayName = "display_name"
        case avatarUrl = "avatar_url"
        case totalLoaves = "total_loaves"
        case totalBatches = "total_batches"
        case totalFlourGrams = "total_flour_grams"
        case currentWeeklyStreak = "current_weekly_streak"
        case avgHydrationPct = "avg_hydration_pct"
    }
}

public struct LeaderboardResponse: Codable, Equatable, Sendable {
    public let period: String
    public let entries: [LeaderboardEntry]
    public let myRank: Int?

    enum CodingKeys: String, CodingKey {
        case period, entries
        case myRank = "my_rank"
    }
}

public struct UserStatsResponse: Codable, Equatable, Identifiable, Sendable {
    public var id: String { user.userUuid }
    public let user: CrumbUser
    public let stats: BakeStatsResponse
}

public struct FamilyMember: Codable, Equatable, Identifiable, Sendable {
    public var id: String { userUuid }
    public let userUuid: String
    public let displayName: String
    public let avatarUrl: String?
    public let role: String
    public let joinedAt: String?

    enum CodingKeys: String, CodingKey {
        case userUuid = "user_uuid"
        case displayName = "display_name"
        case avatarUrl = "avatar_url"
        case role
        case joinedAt = "joined_at"
    }
}

public struct FamilyInfo: Codable, Equatable, Identifiable, Sendable {
    public let id: Int
    public let familyUuid: String
    public let name: String
    public let inviteCode: String
    public let role: String?
    public let members: [FamilyMember]

    enum CodingKeys: String, CodingKey {
        case id
        case familyUuid = "family_uuid"
        case name
        case inviteCode = "invite_code"
        case role
        case members
    }
}

public struct FamilyEnvelope: Codable, Equatable, Sendable {
    public let family: FamilyInfo?
}

public struct FamilyBakesResponse: Codable, Equatable, Sendable {
    public let family: FamilyInfo?
    public let bakes: [PersistedBakeRecord]
    public let count: Int
}

public struct FamilyActionRequest: Codable, Equatable, Sendable {
    public let action: String
    public let expectedVersion: Int?
    public let stepId: Int?
    public let checked: Bool?
    public let targetStage: String?
    public let command: String?
    public let phase: String?
    public let deltaMinutes: Int?

    enum CodingKeys: String, CodingKey {
        case action
        case expectedVersion = "expected_version"
        case stepId = "step_id"
        case checked
        case targetStage = "target_stage"
        case command
        case phase
        case deltaMinutes = "delta_minutes"
    }

    public init(
        action: String,
        expectedVersion: Int? = nil,
        stepId: Int? = nil,
        checked: Bool? = nil,
        targetStage: String? = nil,
        command: String? = nil,
        phase: String? = nil,
        deltaMinutes: Int? = nil
    ) {
        self.action = action
        self.expectedVersion = expectedVersion
        self.stepId = stepId
        self.checked = checked
        self.targetStage = targetStage
        self.command = command
        self.phase = phase
        self.deltaMinutes = deltaMinutes
    }
}

public struct FamilyActionResponse: Codable, Equatable, Sendable {
    public let bake: PersistedBakeRecord
    public let parentBake: PersistedBakeRecord?

    enum CodingKeys: String, CodingKey {
        case bake
        case parentBake = "parent_bake"
    }
}

public struct ConflictErrorPayload: Codable, Equatable, Sendable {
    public let error: String
    public let bake: PersistedBakeRecord?
}
