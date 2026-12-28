import Foundation

public struct ScaledSeedItem: Codable, Equatable, Hashable, Sendable {
    public let sku: String
    public let bakerPct: Int
    public let grams: Int

    public init(sku: String, bakerPct: Int, grams: Int) {
        self.sku = sku
        self.bakerPct = bakerPct
        self.grams = grams
    }
}

public struct ScaledIngredients: Equatable, Sendable {
    public let flourGrams: Int
    public let loafCount: Int
    public let scaleFactor: Double
    public let whiteWheatGrams: Int
    public let wholemealGrams: Int
    public let ryeGrams: Int
    public let waterMinGrams: Int
    public let waterMaxGrams: Int
    public let waterNominalGrams: Int
    public let saltGrams: Int
    public let activeStarterGrams: Int
    public let morningMatureStarterMinGrams: Int
    public let morningMatureStarterMaxGrams: Int
    public let morningWaterGrams: Int
    public let morningFlourGrams: Int
    public let totalDoughWeightGrams: Int
    public let singleLoafDoughWeightGrams: Int
    public let flourMix: FlourMixConfig
    public let seedItems: [ScaledSeedItem]
    public let totalSeedGrams: Int
    public let hydrationPct: Double
}

public struct ScaledTimings: Equatable, Sendable {
    public let flourGrams: Int
    public let loafCount: Int
    public let singleLoafFlourGrams: Double
    public let loafWeightRatio: Double
    public let bulkMinutes: Int
    public let firstShapingMinutes: Int
    public let closedOvenMinutes: Int
    public let closedOvenTempC: Int
    public let openOvenMinutes: Int
    public let openOvenTempC: Int
    public let upsideDownMinutes: Int
    public let upsideDownTempC: Int
    public let coolingMinutes: Int
    public let ambientTempC: Double

    public var bulkDurationMs: Int64 { Int64(bulkMinutes) * 60_000 }
    public var firstShapingDurationMs: Int64 { Int64(firstShapingMinutes) * 60_000 }
    public var totalBakingMinutes: Int { closedOvenMinutes + openOvenMinutes + upsideDownMinutes }
    public var totalBakingDurationMs: Int64 { Int64(totalBakingMinutes) * 60_000 }
    public var coolingDurationMs: Int64 { Int64(coolingMinutes) * 60_000 }

    public func ovenDurationMinutes(_ phase: OvenPhase) -> Int {
        switch phase {
        case .closed: return closedOvenMinutes
        case .open: return openOvenMinutes
        case .upsideDown: return upsideDownMinutes
        }
    }

    public func ovenDurationMs(_ phase: OvenPhase) -> Int64 {
        Int64(ovenDurationMinutes(phase)) * 60_000
    }

    public func ovenPhaseStartOffsetMs(_ phase: OvenPhase) -> Int64 {
        switch phase {
        case .closed: return 0
        case .open: return Int64(closedOvenMinutes) * 60_000
        case .upsideDown: return Int64(closedOvenMinutes + openOvenMinutes) * 60_000
        }
    }

    public func ovenPhaseEndOffsetMs(_ phase: OvenPhase) -> Int64 {
        ovenPhaseStartOffsetMs(phase) + ovenDurationMs(phase)
    }

    public func ovenPhaseAtElapsedMs(_ elapsedMs: Int64) -> OvenPhase {
        let safeElapsed = max(0, elapsedMs)
        if safeElapsed < ovenPhaseEndOffsetMs(.closed) {
            return .closed
        } else if safeElapsed < ovenPhaseEndOffsetMs(.open) {
            return .open
        } else {
            return .upsideDown
        }
    }

    public func ovenTempC(_ phase: OvenPhase) -> Int {
        switch phase {
        case .closed: return closedOvenTempC
        case .open: return openOvenTempC
        case .upsideDown: return upsideDownTempC
        }
    }
}

public struct ScaledIngredientDisplay: Equatable, Identifiable, Sendable {
    public let id: String
    public let title: String
    public let detail: String
}

public struct TempSample: Codable, Equatable, Hashable, Sendable {
    public let elapsedMs: Int64
    public let tempC: Double

    enum CodingKeys: String, CodingKey {
        case elapsedMs = "elapsed_ms"
        case tempC = "temp_c"
    }

    public init(elapsedMs: Int64, tempC: Double) {
        self.elapsedMs = max(0, elapsedMs)
        self.tempC = ScalingCalculator.clampAmbientTempC(tempC)
    }
}

public struct HourlyTempForecast: Codable, Equatable, Hashable, Sendable {
    public let epochMs: Int64
    public let kitchenTempC: Double

    enum CodingKeys: String, CodingKey {
        case epochMs = "epoch_ms"
        case kitchenTempC = "kitchen_temp_c"
    }

    public init(epochMs: Int64, kitchenTempC: Double) {
        self.epochMs = epochMs
        self.kitchenTempC = ScalingCalculator.clampAmbientTempC(kitchenTempC)
    }
}

public struct DynamicBulkProjection: Equatable, Sendable {
    public let projectedTotalBulkMinutes: Int
    public let elapsedMs: Int64
    public let remainingMs: Int64
    public let accumulatedProgress: Double
    public let steps: [FermentationStep]
}

public enum ScalingCalculator {
    public static let minFlourGrams = 100
    public static let maxFlourGrams = 10_000
    public static let defaultFlourGrams = 500
    public static let flourStepGrams = 50

    public static let minLoafCount = 1
    public static let maxLoafCount = 20
    public static let defaultLoafCount = 1

    public static let defaultAmbientTempC = 22.0
    public static let minAmbientTempC = 14.0
    public static let maxAmbientTempC = 32.0
    public static let q10Fermentation = 2.3
    public static let minBulkMinutes = 150
    public static let maxBulkMinutes = 540
    public static let minOvenPhaseMinutes = 1
    public static let maxOvenPhaseMinutes = 60

    private static let refGrainActivity = 46.0 * 0.7 + 8.0 * 2.8
    private static let refHydrationPct = 72.0

    public static let flourPresets = [500, 600, 1000, 1500]

    public static func bulkMixFactor(_ flourMix: FlourMixConfig) -> Double {
        let mix = flourMix.normalized()
        if mix.isClassicCountryRatio() && mix.hydrationPct == refHydrationPct && mix.totalSeedPct == 0 {
            return 1.0
        }
        let grainActivity = Double(mix.wholemealPct) * 0.7 + Double(mix.ryePct) * 2.8
        let grainFactor = 1.0 - (grainActivity - refGrainActivity) * 0.0018

        let effectiveHydration = mix.hydrationPct - Double(mix.totalSeedPct) * 0.4
        let hydrationFactor = 1.0 - (effectiveHydration - refHydrationPct) * 0.0075

        return min(max(grainFactor * hydrationFactor, 0.75), 1.25)
    }

    public static func clampFlourGrams(_ flourGrams: Int) -> Int {
        min(max(flourGrams, minFlourGrams), maxFlourGrams)
    }

    public static func clampLoafCount(_ loafCount: Int) -> Int {
        min(max(loafCount, minLoafCount), maxLoafCount)
    }

    public static func clampAmbientTempC(_ tempC: Double) -> Double {
        guard tempC.isFinite else { return defaultAmbientTempC }
        let roundedHalf = (tempC * 2.0).rounded() / 2.0
        return min(max(roundedHalf, minAmbientTempC), maxAmbientTempC)
    }

    public static func estimateKitchenTempFromOutdoor(_ outdoorTempC: Double) -> Double {
        guard outdoorTempC.isFinite else { return defaultAmbientTempC }
        let estimated: Double
        if outdoorTempC < 18.0 {
            let clampedOut = min(max(outdoorTempC, 0.0), 18.0)
            estimated = 18.0 + (clampedOut / 18.0) * 2.0
        } else if outdoorTempC <= 24.0 {
            estimated = outdoorTempC
        } else {
            estimated = 24.0 + (outdoorTempC - 24.0) * 0.65
        }
        return clampAmbientTempC(estimated.rounded())
    }

    public static func ingredients(
        flourGrams: Int,
        loafCount: Int = defaultLoafCount,
        flourMix: FlourMixConfig = .default
    ) -> ScaledIngredients {
        let clampedFlour = clampFlourGrams(flourGrams)
        let clampedLoaves = clampLoafCount(loafCount)
        let mix = flourMix.normalized()
        let scaleFactor = Double(clampedFlour) / 500.0

        let whiteWheat: Int
        let wholemeal: Int
        let rye: Int
        if mix.isClassicCountryRatio() {
            whiteWheat = Int((230.0 * scaleFactor).rounded())
            wholemeal = Int((230.0 * scaleFactor).rounded())
            rye = max(0, clampedFlour - whiteWheat - wholemeal)
        } else {
            wholemeal = min(max(Int((Double(clampedFlour) * Double(mix.wholemealPct) / 100.0).rounded()), 0), clampedFlour)
            rye = min(max(Int((Double(clampedFlour) * Double(mix.ryePct) / 100.0).rounded()), 0), clampedFlour - wholemeal)
            whiteWheat = max(0, clampedFlour - wholemeal - rye)
        }

        let seedItems: [ScaledSeedItem] = mix.seeds.compactMap { seed in
            let grams = Int((Double(clampedFlour) * Double(seed.bakerPct) / 100.0).rounded())
            return grams > 0 ? ScaledSeedItem(sku: seed.sku, bakerPct: seed.bakerPct, grams: grams) : nil
        }
        let totalSeedGrams = seedItems.reduce(0) { $0 + $1.grams }

        let waterNominal: Int
        let waterMin: Int
        let waterMax: Int
        if mix.hydrationPct == 72.0 {
            waterMin = Int((350.0 * scaleFactor).rounded())
            waterMax = Int((370.0 * scaleFactor).rounded())
            waterNominal = Int((360.0 * scaleFactor).rounded())
        } else {
            waterNominal = Int((Double(clampedFlour) * mix.hydrationPct / 100.0).rounded())
            waterMin = Int((Double(clampedFlour) * max(40.0, mix.hydrationPct - 2.0) / 100.0).rounded())
            waterMax = Int((Double(clampedFlour) * min(120.0, mix.hydrationPct + 2.0) / 100.0).rounded())
        }

        let salt = Int((11.0 * scaleFactor).rounded())
        let activeStarter = Int((100.0 * scaleFactor).rounded())
        let morningStarterMin = Int((15.0 * scaleFactor).rounded())
        let morningStarterMax = Int((20.0 * scaleFactor).rounded())
        let morningWater = Int((50.0 * scaleFactor).rounded())
        let morningFlour = Int((50.0 * scaleFactor).rounded())

        let totalDoughWeight = clampedFlour + waterNominal + salt + activeStarter + totalSeedGrams
        let singleLoafDoughWeight = Int((Double(totalDoughWeight) / Double(clampedLoaves)).rounded())

        return ScaledIngredients(
            flourGrams: clampedFlour,
            loafCount: clampedLoaves,
            scaleFactor: scaleFactor,
            whiteWheatGrams: whiteWheat,
            wholemealGrams: wholemeal,
            ryeGrams: rye,
            waterMinGrams: waterMin,
            waterMaxGrams: waterMax,
            waterNominalGrams: waterNominal,
            saltGrams: salt,
            activeStarterGrams: activeStarter,
            morningMatureStarterMinGrams: morningStarterMin,
            morningMatureStarterMaxGrams: morningStarterMax,
            morningWaterGrams: morningWater,
            morningFlourGrams: morningFlour,
            totalDoughWeightGrams: totalDoughWeight,
            singleLoafDoughWeightGrams: singleLoafDoughWeight,
            flourMix: mix,
            seedItems: seedItems,
            totalSeedGrams: totalSeedGrams,
            hydrationPct: mix.hydrationPct
        )
    }

    public static func buildIngredientPayloads(
        flourGrams: Int,
        loafCount: Int,
        flourMix: FlourMixConfig
    ) -> [BakeIngredientPayload] {
        let ing = ingredients(flourGrams: flourGrams, loafCount: loafCount, flourMix: flourMix)
        let mix = ing.flourMix
        let totalFlour = Double(max(1, ing.flourGrams))
        var result: [BakeIngredientPayload] = []

        func r2(_ v: Double) -> Double { (v * 100.0).rounded() / 100.0 }

        if ing.whiteWheatGrams > 0 {
            result.append(BakeIngredientPayload(
                sku: IngredientSkus.flourWheatWhite,
                category: "flour",
                name: "White Wheat Flour",
                grams: Double(ing.whiteWheatGrams),
                bakersPct: r2(Double(ing.whiteWheatGrams) * 100.0 / totalFlour),
                flourSharePct: Double(mix.whiteWheatPct)
            ))
        }
        if ing.wholemealGrams > 0 {
            result.append(BakeIngredientPayload(
                sku: IngredientSkus.flourWheatWholemeal,
                category: "flour",
                name: "Wholemeal Wheat Flour",
                grams: Double(ing.wholemealGrams),
                bakersPct: r2(Double(ing.wholemealGrams) * 100.0 / totalFlour),
                flourSharePct: Double(mix.wholemealPct)
            ))
        }
        if ing.ryeGrams > 0 {
            result.append(BakeIngredientPayload(
                sku: IngredientSkus.flourRyeDark,
                category: "flour",
                name: "Dark Rye Flour",
                grams: Double(ing.ryeGrams),
                bakersPct: r2(Double(ing.ryeGrams) * 100.0 / totalFlour),
                flourSharePct: Double(mix.ryePct)
            ))
        }
        for seed in ing.seedItems {
            guard let seedType = SeedType.fromSku(seed.sku) else { continue }
            result.append(BakeIngredientPayload(
                sku: seed.sku,
                category: "seed",
                name: seedType.nameEn,
                grams: Double(seed.grams),
                bakersPct: r2(Double(seed.bakerPct)),
                flourSharePct: nil
            ))
        }
        result.append(BakeIngredientPayload(
            sku: IngredientSkus.waterRoom,
            category: "liquid",
            name: "Water",
            grams: Double(ing.waterNominalGrams),
            bakersPct: r2(ing.hydrationPct),
            flourSharePct: nil
        ))
        result.append(BakeIngredientPayload(
            sku: IngredientSkus.saltFine,
            category: "salt",
            name: "Fine Salt",
            grams: Double(ing.saltGrams),
            bakersPct: r2(Double(ing.saltGrams) * 100.0 / totalFlour),
            flourSharePct: nil
        ))
        result.append(BakeIngredientPayload(
            sku: IngredientSkus.starterLevain,
            category: "starter",
            name: "Active Sourdough Starter",
            grams: Double(ing.activeStarterGrams),
            bakersPct: r2(Double(ing.activeStarterGrams) * 100.0 / totalFlour),
            flourSharePct: nil
        ))
        return result
    }

    public static func mixAdjusted22CMinutesDouble(
        flourGrams: Int,
        loafCount: Int = defaultLoafCount,
        flourMix: FlourMixConfig = .default
    ) -> Double {
        let clampedFlour = clampFlourGrams(flourGrams)
        let clampedLoaves = clampLoafCount(loafCount)
        let singleLoafFlour = Double(clampedFlour) / Double(clampedLoaves)
        let loafWeightRatio = min(max(singleLoafFlour / 500.0, 0.5), 2.5)
        let baseRefBulkMinutes = min(max(300 + Int(((loafWeightRatio - 1.0) * 20.0).rounded()), 270), 360)
        let mixFactor = bulkMixFactor(flourMix)
        return min(max(Double(baseRefBulkMinutes) * mixFactor, Double(minBulkMinutes)), Double(maxBulkMinutes))
    }

    public static func mixAdjusted22CMinutes(
        flourGrams: Int,
        loafCount: Int = defaultLoafCount,
        flourMix: FlourMixConfig = .default
    ) -> Int {
        Int(mixAdjusted22CMinutesDouble(flourGrams: flourGrams, loafCount: loafCount, flourMix: flourMix).rounded())
    }

    public static func bulkRatePerMin(
        tempC: Double,
        mixAdjusted22CMinutes: Double
    ) -> Double {
        let clampedTemp = clampAmbientTempC(tempC)
        let tempFactor = pow(q10Fermentation, (defaultAmbientTempC - clampedTemp) / 10.0)
        return 1.0 / (max(1.0, mixAdjusted22CMinutes) * tempFactor)
    }

    public static func bulkRatePerMin(
        tempC: Double,
        mixAdjusted22CMinutes: Int
    ) -> Double {
        bulkRatePerMin(tempC: tempC, mixAdjusted22CMinutes: Double(mixAdjusted22CMinutes))
    }

    /// Piecewise Q10 dynamic bulk projection (100% parity with Android `ScalingCalculator.projectDynamicBulk`):
    /// - Integrates past progress over `[0, elapsedMs]` across `tempSamples` (stage-elapsed ms so PAUSE/RESUME never shifts history) and tracks `completionMsInPast`.
    /// - Integrates future progress from `nowMs` across `forecastPoints` where each slot covers `[epochMs, nextEpochMs)` or `[epochMs, epochMs + 1h)` for the final slot, then falls back to `currentTempC`.
    /// - Applies `bulkMixFactor` exactly once inside `mixAdjusted22C`.
    /// - Preserves checked/triggered step offsets and clamps remaining future step offsets monotonically `<= projectedTotalBulkMinutes`.
    public static func projectDynamicBulk(
        flourGrams: Int,
        loafCount: Int,
        flourMix: FlourMixConfig,
        currentTempC: Double,
        elapsedMs: Int64,
        nowMs: Int64,
        tempSamples: [TempSample],
        forecastPoints: [HourlyTempForecast],
        checkedIds: Set<Int> = [],
        triggeredIds: Set<Int> = [],
        priorSteps: [FermentationStep]? = nil
    ) -> DynamicBulkProjection {
        let clampedFlour = clampFlourGrams(flourGrams)
        let clampedLoaves = clampLoafCount(loafCount)
        let clampedCurrentTemp = clampAmbientTempC(currentTempC)
        let mix22 = mixAdjusted22CMinutesDouble(flourGrams: clampedFlour, loafCount: clampedLoaves, flourMix: flourMix)

        func ratePerMin(_ tempC: Double) -> Double {
            bulkRatePerMin(tempC: tempC, mixAdjusted22CMinutes: mix22)
        }

        let safeElapsedMs = max(0, elapsedMs)
        let pastRaw = tempSamples
            .filter { $0.elapsedMs >= 0 && $0.elapsedMs <= safeElapsedMs }
            .sorted { $0.elapsedMs < $1.elapsedMs }

        var dedupedPast: [TempSample] = []
        for sample in pastRaw {
            if let last = dedupedPast.last, last.elapsedMs == sample.elapsedMs {
                dedupedPast[dedupedPast.count - 1] = sample
            } else {
                dedupedPast.append(sample)
            }
        }

        let pastSegments: [TempSample]
        if dedupedPast.isEmpty {
            pastSegments = [TempSample(elapsedMs: 0, tempC: clampedCurrentTemp)]
        } else if dedupedPast[0].elapsedMs > 0 {
            pastSegments = [TempSample(elapsedMs: 0, tempC: dedupedPast[0].tempC)] + dedupedPast
        } else {
            pastSegments = dedupedPast
        }

        var accumulatedProgress = 0.0
        var completionMsInPast: Int64? = nil
        if safeElapsedMs > 0 {
            for i in pastSegments.indices {
                let segStart = min(max(pastSegments[i].elapsedMs, 0), safeElapsedMs)
                let segEnd = (i + 1 < pastSegments.count)
                    ? min(max(pastSegments[i + 1].elapsedMs, segStart), safeElapsedMs)
                    : safeElapsedMs
                let dtMin = Double(segEnd - segStart) / 60_000.0
                if dtMin <= 0.0 { continue }
                let rate = ratePerMin(pastSegments[i].tempC)
                let segProgress = dtMin * rate
                if completionMsInPast == nil && accumulatedProgress + segProgress >= 1.0 && rate > 0.0 {
                    let rem = max(0.0, 1.0 - accumulatedProgress)
                    completionMsInPast = segStart + Int64(((rem / rate) * 60_000.0).rounded())
                }
                accumulatedProgress += segProgress
            }
        }

        let futureForecast = forecastPoints
            .filter { $0.epochMs >= nowMs }
            .sorted { $0.epochMs < $1.epochMs }

        func msToReachProgress(_ targetProgress: Double) -> Int64 {
            if targetProgress <= accumulatedProgress { return 0 }
            var needed = targetProgress - accumulatedProgress
            var futureMs: Int64 = 0

            if !futureForecast.isEmpty {
                let firstEpoch = futureForecast[0].epochMs
                if firstEpoch > nowMs {
                    let leadMs = firstEpoch - nowMs
                    let leadRate = ratePerMin(clampedCurrentTemp)
                    let leadCap = (Double(leadMs) / 60_000.0) * leadRate
                    if needed <= leadCap {
                        return futureMs + Int64(((needed / leadRate) * 60_000.0).rounded())
                    }
                    needed -= leadCap
                    futureMs += leadMs
                }

                for i in futureForecast.indices {
                    let segStart = futureForecast[i].epochMs
                    let segEnd = (i + 1 < futureForecast.count)
                        ? max(segStart, futureForecast[i + 1].epochMs)
                        : (segStart + 3_600_000)
                    let segMs = max(0, segEnd - segStart)
                    if segMs <= 0 { continue }
                    let segRate = ratePerMin(futureForecast[i].kitchenTempC)
                    let segCap = (Double(segMs) / 60_000.0) * segRate
                    if needed <= segCap {
                        return futureMs + Int64(((needed / segRate) * 60_000.0).rounded())
                    }
                    needed -= segCap
                    futureMs += segMs
                }
            }

            let tailRate = ratePerMin(clampedCurrentTemp)
            return futureMs + Int64(((needed / tailRate) * 60_000.0).rounded())
        }

        let remainingMs = msToReachProgress(1.0)
        let rawTotalMs: Int64
        if accumulatedProgress >= 1.0, let pastCompletion = completionMsInPast {
            rawTotalMs = pastCompletion
        } else {
            rawTotalMs = safeElapsedMs + remainingMs
        }
        let projectedTotalMinutes = min(max(Int((Double(rawTotalMs) / 60_000.0).rounded()), minBulkMinutes), maxBulkMinutes)
        let clampedTotalMs = Int64(projectedTotalMinutes) * 60_000
        let wasDurationClamped = (accumulatedProgress < 1.0) &&
            (rawTotalMs < Int64(minBulkMinutes) * 60_000 || rawTotalMs > Int64(maxBulkMinutes) * 60_000)
        let futureScale: Double = (wasDurationClamped && remainingMs > 0)
            ? Double(max(0, clampedTotalMs - safeElapsedMs)) / Double(remainingMs)
            : 1.0

        func pastMsForProgress(_ targetProgress: Double) -> Int64? {
            guard safeElapsedMs > 0, targetProgress > 0.0 else { return nil }
            var acc = 0.0
            for i in pastSegments.indices {
                let segStart = min(max(pastSegments[i].elapsedMs, 0), safeElapsedMs)
                let segEnd = (i + 1 < pastSegments.count)
                    ? min(max(pastSegments[i + 1].elapsedMs, segStart), safeElapsedMs)
                    : safeElapsedMs
                let dtMin = Double(segEnd - segStart) / 60_000.0
                if dtMin <= 0.0 { continue }
                let rate = ratePerMin(pastSegments[i].tempC)
                let segProg = dtMin * rate
                if acc + segProg >= targetProgress && rate > 0.0 {
                    let rem = max(0.0, targetProgress - acc)
                    return segStart + Int64(((rem / rate) * 60_000.0).rounded())
                }
                acc += segProg
            }
            return nil
        }

        func projectedTargetMs(_ targetProgress: Double) -> Int64 {
            if targetProgress <= accumulatedProgress {
                return safeElapsedMs
            } else {
                return safeElapsedMs + Int64((Double(msToReachProgress(targetProgress)) * futureScale).rounded())
            }
        }

        let intervals = Double(BakeConstants.bulkFoldCount + 1)
        var prevMin = 0

        let builtSteps = BakeConstants.baseFermentationSteps.map { base -> FermentationStep in
            let stepMinutes: Int
            if base.id == BakeConstants.finalBulkStepId {
                stepMinutes = projectedTotalMinutes
            } else if checkedIds.contains(base.id) || triggeredIds.contains(base.id) {
                let rawPreserved: Int
                if priorSteps != nil {
                    rawPreserved = priorSteps?.first(where: { $0.id == base.id })?.minutes ?? base.minutes
                } else if let pastMs = pastMsForProgress(Double(base.id) / intervals) {
                    rawPreserved = Int((Double(pastMs) / 60_000.0).rounded())
                } else {
                    rawPreserved = Int((Double(projectedTargetMs(Double(base.id) / intervals)) / 60_000.0).rounded())
                }
                let minBound = min(prevMin, projectedTotalMinutes)
                let clampedPreserved = min(max(rawPreserved, minBound), projectedTotalMinutes)
                prevMin = clampedPreserved
                stepMinutes = clampedPreserved
            } else {
                let targetP = Double(base.id) / intervals
                let targetMs = projectedTargetMs(targetP)
                let rawMin = Int((Double(targetMs) / 60_000.0).rounded())
                let minBound = min(prevMin + 1, projectedTotalMinutes)
                let clampedMin = min(max(rawMin, minBound), projectedTotalMinutes)
                prevMin = clampedMin
                stepMinutes = clampedMin
            }
            return FermentationStep(
                id: base.id,
                minutes: stepMinutes,
                offsetLabel: formatOffsetLabel(stepMinutes),
                nameFr: base.nameFr,
                nameEn: base.nameEn
            )
        }

        return DynamicBulkProjection(
            projectedTotalBulkMinutes: projectedTotalMinutes,
            elapsedMs: safeElapsedMs,
            remainingMs: remainingMs,
            accumulatedProgress: accumulatedProgress,
            steps: builtSteps
        )
    }

    public static func timings(
        flourGrams: Int,
        loafCount: Int = defaultLoafCount,
        ambientTempC: Double = defaultAmbientTempC,
        flourMix: FlourMixConfig = .default,
        ovenClosedDeltaMin: Int = 0,
        ovenOpenDeltaMin: Int = 0,
        ovenUpsideDownDeltaMin: Int = 0
    ) -> ScaledTimings {
        let clampedFlour = clampFlourGrams(flourGrams)
        let clampedLoaves = clampLoafCount(loafCount)
        let clampedTemp = clampAmbientTempC(ambientTempC)
        let singleLoafFlour = Double(clampedFlour) / Double(clampedLoaves)
        let loafWeightRatio = min(max(singleLoafFlour / 500.0, 0.5), 2.5)

        let baseBulkMinutes = min(max(300 + Int(((loafWeightRatio - 1.0) * 20.0).rounded()), 270), 360)
        let mixFactor = bulkMixFactor(flourMix)
        let bulkMinutes: Int
        if clampedTemp == defaultAmbientTempC && mixFactor == 1.0 {
            bulkMinutes = baseBulkMinutes
        } else {
            let tempFactor = pow(q10Fermentation, (defaultAmbientTempC - clampedTemp) / 10.0)
            bulkMinutes = min(max(Int((Double(baseBulkMinutes) * tempFactor * mixFactor).rounded()), minBulkMinutes), maxBulkMinutes)
        }

        let firstShapingMinutes = min(max(20 + Int(((loafWeightRatio - 1.0) * 4.0).rounded()), 15), 30)

        let baseClosedOven = min(max(Int((20.0 + (loafWeightRatio - 1.0) * 8.0).rounded()), 15), 32)
        let closedOvenMinutes = min(max(baseClosedOven + ovenClosedDeltaMin, minOvenPhaseMinutes), maxOvenPhaseMinutes)
        let closedOvenTempC = loafWeightRatio >= 1.6 ? 250 : 260

        let baseOpenOven = min(max(Int((20.0 + (loafWeightRatio - 1.0) * 10.0).rounded()), 15), 35)
        let openOvenMinutes = min(max(baseOpenOven + ovenOpenDeltaMin, minOvenPhaseMinutes), maxOvenPhaseMinutes)
        let openOvenTempC = loafWeightRatio >= 1.4 ? 230 : 240

        let baseUpsideDown = min(max(Int((10.0 + (loafWeightRatio - 1.0) * 4.0).rounded()), 7), 15)
        let upsideDownMinutes = min(max(baseUpsideDown + ovenUpsideDownDeltaMin, minOvenPhaseMinutes), maxOvenPhaseMinutes)
        let upsideDownTempC = loafWeightRatio >= 1.4 ? 220 : 230

        let coolingMinutes = min(max(Int((60.0 + (loafWeightRatio - 1.0) * 20.0).rounded()), 45), 90)

        return ScaledTimings(
            flourGrams: clampedFlour,
            loafCount: clampedLoaves,
            singleLoafFlourGrams: singleLoafFlour,
            loafWeightRatio: loafWeightRatio,
            bulkMinutes: bulkMinutes,
            firstShapingMinutes: firstShapingMinutes,
            closedOvenMinutes: closedOvenMinutes,
            closedOvenTempC: closedOvenTempC,
            openOvenMinutes: openOvenMinutes,
            openOvenTempC: openOvenTempC,
            upsideDownMinutes: upsideDownMinutes,
            upsideDownTempC: upsideDownTempC,
            coolingMinutes: coolingMinutes,
            ambientTempC: clampedTemp
        )
    }

    public static func scaledBulkSteps(
        flourGrams: Int,
        loafCount: Int = defaultLoafCount,
        ambientTempC: Double = defaultAmbientTempC,
        flourMix: FlourMixConfig = .default
    ) -> [FermentationStep] {
        let bulkMin = timings(
            flourGrams: flourGrams,
            loafCount: loafCount,
            ambientTempC: ambientTempC,
            flourMix: flourMix
        ).bulkMinutes
        let intervals = Double(BakeConstants.bulkFoldCount + 1)
        return BakeConstants.baseFermentationSteps.map { base in
            let scaledMin = (base.id == BakeConstants.finalBulkStepId)
                ? bulkMin
                : min(max(Int((Double(bulkMin) * Double(base.id) / intervals).rounded()), 1), bulkMin - 1)
            return FermentationStep(
                id: base.id,
                minutes: scaledMin,
                offsetLabel: formatOffsetLabel(scaledMin),
                nameFr: base.nameFr,
                nameEn: base.nameEn
            )
        }
    }

    public static func formatOffsetLabel(_ minutes: Int) -> String {
        let h = minutes / 60
        let m = minutes % 60
        return String(format: "+%dh%02d", h, m)
    }

    public static func formatDurationCompact(_ minutes: Int) -> String {
        let h = minutes / 60
        let m = minutes % 60
        if h > 0 && m > 0 {
            return String(format: "%dh%02d", h, m)
        } else if h > 0 {
            return "\(h)h00"
        } else {
            return "\(m) min"
        }
    }

    public static func scaledIngredientsList(
        flourGrams: Int,
        loafCount: Int,
        lang: AppLanguage,
        flourMix: FlourMixConfig = .default
    ) -> [ScaledIngredientDisplay] {
        let ing = ingredients(flourGrams: flourGrams, loafCount: loafCount, flourMix: flourMix)
        let mix = ing.flourMix

        let flourDetail: String
        if lang == .fr {
            if mix.isClassicCountryRatio() {
                flourDetail = "Recommandé : \(ing.whiteWheatGrams)g blé blanche, \(ing.wholemealGrams)g complète ou grand épeautre, \(ing.ryeGrams)g seigle"
            } else {
                var parts: [String] = []
                if ing.whiteWheatGrams > 0 { parts.append("\(ing.whiteWheatGrams)g blé blanche (\(mix.whiteWheatPct)%)") }
                if ing.wholemealGrams > 0 { parts.append("\(ing.wholemealGrams)g complète (\(mix.wholemealPct)%)") }
                if ing.ryeGrams > 0 { parts.append("\(ing.ryeGrams)g seigle (\(mix.ryePct)%)") }
                flourDetail = parts.joined(separator: ", ")
            }
        } else {
            if mix.isClassicCountryRatio() {
                flourDetail = "Recommended: \(ing.whiteWheatGrams)g white wheat, \(ing.wholemealGrams)g wholemeal or spelt, \(ing.ryeGrams)g rye"
            } else {
                var parts: [String] = []
                if ing.whiteWheatGrams > 0 { parts.append("\(ing.whiteWheatGrams)g white wheat (\(mix.whiteWheatPct)%)") }
                if ing.wholemealGrams > 0 { parts.append("\(ing.wholemealGrams)g wholemeal (\(mix.wholemealPct)%)") }
                if ing.ryeGrams > 0 { parts.append("\(ing.ryeGrams)g rye (\(mix.ryePct)%)") }
                flourDetail = parts.joined(separator: ", ")
            }
        }

        var items: [ScaledIngredientDisplay] = [
            ScaledIngredientDisplay(
                id: "flour",
                title: lang == .fr ? "\(ing.flourGrams)g de farine" : "\(ing.flourGrams)g flour",
                detail: flourDetail
            )
        ]

        if ing.totalSeedGrams > 0 {
            let breakdown = ing.seedItems.map { item -> String in
                let label = SeedType.fromSku(item.sku)?.label(lang) ?? item.sku
                return "\(item.grams)g \(label)"
            }.joined(separator: ", ")
            items.append(ScaledIngredientDisplay(
                id: "seeds",
                title: lang == .fr ? "\(ing.totalSeedGrams)g de graines" : "\(ing.totalSeedGrams)g seeds",
                detail: lang == .fr
                    ? "\(breakdown) — tremper 1:1 dans de l'eau tiède avant d'incorporer"
                    : "\(breakdown) — soak 1:1 in warm water before folding in"
            ))
        }

        let hydStr = formatHydrationLabel(ing.hydrationPct)
        items.append(ScaledIngredientDisplay(
            id: "water",
            title: lang == .fr ? "\(ing.waterMinGrams) à \(ing.waterMaxGrams)g d'eau" : "\(ing.waterMinGrams) to \(ing.waterMaxGrams)g water",
            detail: lang == .fr
                ? "À température ambiante (base \(ing.waterNominalGrams)g • \(hydStr)%)"
                : "Room temperature (baseline \(ing.waterNominalGrams)g • \(hydStr)%)"
        ))
        items.append(ScaledIngredientDisplay(
            id: "salt",
            title: lang == .fr ? "\(ing.saltGrams)g de sel" : "\(ing.saltGrams)g salt",
            detail: lang == .fr ? "Sel fin" : "Fine salt"
        ))
        items.append(ScaledIngredientDisplay(
            id: "starter",
            title: lang == .fr ? "\(ing.activeStarterGrams)g de levain actif" : "\(ing.activeStarterGrams)g active sourdough starter",
            detail: lang == .fr
                ? "Préparé le matin même (\(ing.morningMatureStarterMinGrams)-\(ing.morningMatureStarterMaxGrams)g levain mature + \(ing.morningWaterGrams)g eau + \(ing.morningFlourGrams)g farine)"
                : "Prepared the same morning (\(ing.morningMatureStarterMinGrams)-\(ing.morningMatureStarterMaxGrams)g mature starter + \(ing.morningWaterGrams)g water + \(ing.morningFlourGrams)g flour)"
        ))
        return items
    }

    private static func formatHydrationLabel(_ hydrationPct: Double) -> String {
        let rounded = (hydrationPct * 10.0).rounded() / 10.0
        if rounded.truncatingRemainder(dividingBy: 1.0) == 0 {
            return String(Int(rounded))
        }
        return String(format: "%.1f", rounded)
    }

    public static func scaledRecipeSteps(
        flourGrams: Int,
        loafCount: Int,
        lang: AppLanguage,
        flourMix: FlourMixConfig = .default,
        ambientTempC: Double = defaultAmbientTempC
    ) -> [RecipeStep] {
        let ing = ingredients(flourGrams: flourGrams, loafCount: loafCount, flourMix: flourMix)
        let tm = timings(flourGrams: flourGrams, loafCount: loafCount, ambientTempC: ambientTempC, flourMix: flourMix)
        let bulkLabel = formatDurationCompact(tm.bulkMinutes)
        let foldIntervalMin = Int((Double(tm.bulkMinutes) / Double(BakeConstants.bulkFoldCount + 1)).rounded())

        let divideNoteFr = ing.loafCount > 1
            ? " Divisez d'abord la pâte en \(ing.loafCount) pâtons d'environ \(ing.singleLoafDoughWeightGrams)g."
            : ""
        let divideNoteEn = ing.loafCount > 1
            ? " First divide the dough into \(ing.loafCount) pieces of about \(ing.singleLoafDoughWeightGrams)g each."
            : ""

        let multiBakeFr = ing.loafCount > 1
            ? " Pour \(ing.loafCount) pains (~\(ing.singleLoafDoughWeightGrams)g chacun), cuisez en fournées successives ou avec plusieurs cocottes."
            : ""
        let multiBakeEn = ing.loafCount > 1
            ? " For \(ing.loafCount) loaves (~\(ing.singleLoafDoughWeightGrams)g each), bake sequentially or side-by-side in separate Dutch ovens."
            : ""

        let seedFr = ing.totalSeedGrams > 0
            ? " Incorporez les \(ing.totalSeedGrams)g de graines préalablement trempées (1:1 eau tiède) lors du 2e rabat."
            : ""
        let seedEn = ing.totalSeedGrams > 0
            ? " Fold in the \(ing.totalSeedGrams)g of pre-soaked seeds (1:1 warm water) during the 2nd fold."
            : ""

        return [
            RecipeStep(
                num: 1,
                titleFr: "Préparer le levain",
                titleEn: "Prepare the starter",
                bodyFr: "Mélangez \(ing.morningMatureStarterMinGrams)-\(ing.morningMatureStarterMaxGrams)g de levain mature avec \(ing.morningWaterGrams)g d'eau et \(ing.morningFlourGrams)g de farine. Laissez fermenter 4 à 5h jusqu'au pic.",
                bodyEn: "Mix \(ing.morningMatureStarterMinGrams)-\(ing.morningMatureStarterMaxGrams)g mature starter with \(ing.morningWaterGrams)g water and \(ing.morningFlourGrams)g flour. Let ferment 4 to 5 hours until peak."
            ),
            RecipeStep(
                num: 2,
                titleFr: "Mélanger la pâte (autolyse)",
                titleEn: "Mix the dough (autolyse)",
                bodyFr: "Mélangez \(ing.flourGrams)g de farine, \(ing.waterMinGrams)-\(ing.waterMaxGrams)g d'eau et \(ing.saltGrams)g de sel. Laissez reposer 15 à 30 minutes.",
                bodyEn: "Mix \(ing.flourGrams)g flour, \(ing.waterMinGrams)-\(ing.waterMaxGrams)g water, and \(ing.saltGrams)g salt. Let rest 15 to 30 minutes."
            ),
            RecipeStep(
                num: 3,
                titleFr: "Incorporer le levain",
                titleEn: "Add the starter",
                bodyFr: "Ajoutez les \(ing.activeStarterGrams)g de levain actif à la pâte et mélangez soigneusement.",
                bodyEn: "Add the \(ing.activeStarterGrams)g of active starter to the dough and mix thoroughly."
            ),
            RecipeStep(
                num: 4,
                highlight: true,
                titleFr: "Fermentation et rabats (\(bulkLabel))",
                titleEn: "Bulk fermentation & folds (\(bulkLabel))",
                bodyFr: "Laissez fermenter \(bulkLabel). Effectuez 6 séries de rabats environ toutes les \(foldIntervalMin) min.\(seedFr)",
                bodyEn: "Let bulk ferment for \(bulkLabel). Perform 6 sets of stretch & folds roughly every \(foldIntervalMin) min.\(seedEn)"
            ),
            RecipeStep(
                num: 5,
                titleFr: "Façonnage en 2 étapes (\(tm.firstShapingMinutes) min + banneton)",
                titleEn: "2-step shaping (\(tm.firstShapingMinutes) min + banneton)",
                bodyFr: "1) Façonnage :\(divideNoteFr) façonnez et reposez \(tm.firstShapingMinutes) minutes. 2) Banneton : façonnez en tension et placez en banneton fariné.",
                bodyEn: "1) Shaping:\(divideNoteEn) shape and rest \(tm.firstShapingMinutes) minutes. 2) Banneton: shape with tension into a floured banneton."
            ),
            RecipeStep(
                num: 6,
                titleFr: "Repos au froid (chronomètre 8h–24h)",
                titleEn: "Cold proof (8h–24h chronometer)",
                bodyFr: "Placez au réfrigérateur et lancez le chronomètre frigo (fenêtre recommandée 8h à 24h).",
                bodyEn: "Place in the refrigerator and start the fridge chronometer (recommended 8h to 24h window)."
            ),
            RecipeStep(
                num: 7,
                titleFr: "Cuisson en 3 phases (\(tm.closedOvenMinutes)+\(tm.openOvenMinutes)+\(tm.upsideDownMinutes) min)",
                titleEn: "3-phase baking (\(tm.closedOvenMinutes)+\(tm.openOvenMinutes)+\(tm.upsideDownMinutes) min)",
                bodyFr: "1) \(tm.closedOvenMinutes) min cocotte fermée à \(tm.closedOvenTempC)°C. 2) \(tm.openOvenMinutes) min ouverte à \(tm.openOvenTempC)°C. 3) \(tm.upsideDownMinutes) min pain retourné à \(tm.upsideDownTempC)°C.\(multiBakeFr)",
                bodyEn: "1) \(tm.closedOvenMinutes) min covered at \(tm.closedOvenTempC)°C. 2) \(tm.openOvenMinutes) min uncovered at \(tm.openOvenTempC)°C. 3) \(tm.upsideDownMinutes) min upside down at \(tm.upsideDownTempC)°C.\(multiBakeEn)"
            ),
            RecipeStep(
                num: 8,
                titleFr: "Refroidissement",
                titleEn: "Cooling",
                bodyFr: "Laissez refroidir sur une grille pendant au moins 1 heure avant de trancher.",
                bodyEn: "Let cool on a wire rack for at least 1 hour before slicing."
            )
        ]
    }
}
