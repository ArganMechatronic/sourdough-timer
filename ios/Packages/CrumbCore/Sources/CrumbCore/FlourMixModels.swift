import Foundation

public enum AppLanguage: String, Codable, CaseIterable, Sendable {
    case fr
    case en

    public init(from decoder: Decoder) throws {
        let code = try? decoder.singleValueContainer().decode(String.self)
        self = AppLanguage.fromCode(code)
    }

    public static func fromCode(_ code: String?) -> AppLanguage {
        guard let normalized = code?.trimmingCharacters(in: .whitespacesAndNewlines).lowercased(),
              !normalized.isEmpty else {
            return .en
        }
        if normalized == "fr" || normalized.hasPrefix("fr-") || normalized.hasPrefix("fr_") {
            return .fr
        }
        return .en
    }

    public static func fromLocale(
        preferredLanguages: [String] = Locale.preferredLanguages,
        locale: Locale = .current
    ) -> AppLanguage {
        let preferredTag = preferredLanguages
            .lazy
            .map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }
            .first(where: { !$0.isEmpty })
        let fallbackCode = locale.language.languageCode?.identifier.trimmingCharacters(in: .whitespacesAndNewlines)
        let fallbackTag = (fallbackCode?.isEmpty == false ? fallbackCode : nil) ?? locale.identifier
        let primaryTag = (preferredTag ?? fallbackTag)
            .trimmingCharacters(in: .whitespacesAndNewlines)
            .lowercased()
        if primaryTag == "fr" || primaryTag.hasPrefix("fr-") || primaryTag.hasPrefix("fr_") {
            return .fr
        }
        return .en
    }
}

public enum AppTab: String, Codable, CaseIterable, Sendable {
    case recipe
    case timer
    case stats
    case social
}

public enum ThemeMode: String, Codable, CaseIterable, Sendable {
    case system
    case light
    case dark

    public func next() -> ThemeMode {
        switch self {
        case .system: return .light
        case .light: return .dark
        case .dark: return .system
        }
    }
}

public enum IngredientSkus {
    public static let flourWheatWhite = "FLOUR-WHEAT-WHITE"
    public static let flourWheatWholemeal = "FLOUR-WHEAT-WHOLEMEAL"
    public static let flourRyeDark = "FLOUR-RYE-DARK"
    public static let flourSpeltWhole = "FLOUR-SPELT-WHOLE"

    public static let seedSesame = "SEED-SESAME"
    public static let seedSunflower = "SEED-SUNFLOWER"
    public static let seedPumpkin = "SEED-PUMPKIN"
    public static let seedFlax = "SEED-FLAX"
    public static let seedPoppy = "SEED-POPPY"
    public static let seedChia = "SEED-CHIA"

    public static let waterRoom = "WATER-ROOM"
    public static let saltFine = "SALT-FINE"
    public static let starterLevain = "STARTER-LEVAIN"
}

public enum SeedType: String, Codable, CaseIterable, Sendable {
    case sesame = "SEED-SESAME"
    case sunflower = "SEED-SUNFLOWER"
    case pumpkin = "SEED-PUMPKIN"
    case flax = "SEED-FLAX"
    case poppy = "SEED-POPPY"
    case chia = "SEED-CHIA"

    public var sku: String { rawValue }

    public var nameEn: String {
        switch self {
        case .sesame: return "Sesame"
        case .sunflower: return "Sunflower"
        case .pumpkin: return "Pumpkin"
        case .flax: return "Flax"
        case .poppy: return "Poppy"
        case .chia: return "Chia"
        }
    }

    public var nameFr: String {
        switch self {
        case .sesame: return "Sésame"
        case .sunflower: return "Tournesol"
        case .pumpkin: return "Courge"
        case .flax: return "Lin"
        case .poppy: return "Pavot"
        case .chia: return "Chia"
        }
    }

    public func label(_ lang: AppLanguage) -> String {
        lang == .fr ? nameFr : nameEn
    }

    public static func fromSku(_ sku: String?) -> SeedType? {
        guard let sku else { return nil }
        return SeedType(rawValue: sku)
    }
}

public struct SeedAddition: Codable, Equatable, Hashable, Sendable {
    public let sku: String
    public let bakerPct: Int

    public init(sku: String, bakerPct: Int) {
        self.sku = sku
        self.bakerPct = bakerPct
    }

    public var seedType: SeedType? { SeedType.fromSku(sku) }
}

public enum FlourAdjustTarget: Sendable {
    case whiteWheat
    case wholemeal
    case rye
}

public enum FlourMixPreset: String, Codable, CaseIterable, Sendable {
    case classicCountry = "classic_country"
    case tartineCountry = "tartine_country"
    case wholemealHearth = "wholemeal_hearth"
    case ryeWheat = "rye_wheat"
    case seededMultigrain = "seeded_multigrain"

    public var id: String { rawValue }

    public var whiteWheatPct: Int {
        switch self {
        case .classicCountry: return 46
        case .tartineCountry: return 90
        case .wholemealHearth: return 40
        case .ryeWheat: return 65
        case .seededMultigrain: return 70
        }
    }

    public var wholemealPct: Int {
        switch self {
        case .classicCountry: return 46
        case .tartineCountry: return 10
        case .wholemealHearth: return 60
        case .ryeWheat: return 15
        case .seededMultigrain: return 20
        }
    }

    public var ryePct: Int {
        switch self {
        case .classicCountry: return 8
        case .tartineCountry: return 0
        case .wholemealHearth: return 0
        case .ryeWheat: return 20
        case .seededMultigrain: return 10
        }
    }

    public var defaultHydrationPct: Double {
        switch self {
        case .classicCountry: return 72.0
        case .tartineCountry: return 75.0
        case .wholemealHearth: return 78.0
        case .ryeWheat: return 76.0
        case .seededMultigrain: return 80.0
        }
    }

    public var baseHydrationPct: Double {
        switch self {
        case .classicCountry: return 72.0
        case .tartineCountry: return 75.0
        case .wholemealHearth: return 78.0
        case .ryeWheat: return 76.0
        case .seededMultigrain: return 75.0
        }
    }

    public var defaultSeeds: [SeedAddition] {
        switch self {
        case .seededMultigrain:
            return [
                SeedAddition(sku: IngredientSkus.seedSesame, bakerPct: 5),
                SeedAddition(sku: IngredientSkus.seedSunflower, bakerPct: 5),
                SeedAddition(sku: IngredientSkus.seedPumpkin, bakerPct: 5),
                SeedAddition(sku: IngredientSkus.seedFlax, bakerPct: 3),
                SeedAddition(sku: IngredientSkus.seedPoppy, bakerPct: 2)
            ]
        default:
            return []
        }
    }

    public func toConfig() -> FlourMixConfig {
        FlourMixConfig(
            presetId: id,
            whiteWheatPct: whiteWheatPct,
            wholemealPct: wholemealPct,
            ryePct: ryePct,
            seeds: defaultSeeds,
            hydrationPct: defaultHydrationPct,
            basePresetHydrationPct: baseHydrationPct,
            hydrationCustomized: false
        )
    }

    public static func fromId(_ id: String?) -> FlourMixPreset? {
        guard let id else { return nil }
        return FlourMixPreset(rawValue: id)
    }
}

public struct FlourMixConfig: Codable, Equatable, Hashable, Sendable {
    public static let customPresetId = "custom"
    public static let minHydrationPct = 65.0
    public static let maxHydrationPct = 90.0
    public static let maxSingleSeedPct = 15
    public static let maxTotalSeedPct = 30
    public static let seedHydrationFactor = 0.25

    public static let `default` = FlourMixPreset.classicCountry.toConfig()

    public var presetId: String
    public var whiteWheatPct: Int
    public var wholemealPct: Int
    public var ryePct: Int
    public var seeds: [SeedAddition]
    public var hydrationPct: Double
    public var basePresetHydrationPct: Double
    public var hydrationCustomized: Bool

    public init(
        presetId: String = FlourMixPreset.classicCountry.id,
        whiteWheatPct: Int = FlourMixPreset.classicCountry.whiteWheatPct,
        wholemealPct: Int = FlourMixPreset.classicCountry.wholemealPct,
        ryePct: Int = FlourMixPreset.classicCountry.ryePct,
        seeds: [SeedAddition] = [],
        hydrationPct: Double = FlourMixPreset.classicCountry.defaultHydrationPct,
        basePresetHydrationPct: Double = FlourMixPreset.classicCountry.baseHydrationPct,
        hydrationCustomized: Bool = false
    ) {
        self.presetId = presetId
        self.whiteWheatPct = whiteWheatPct
        self.wholemealPct = wholemealPct
        self.ryePct = ryePct
        self.seeds = seeds
        self.hydrationPct = hydrationPct
        self.basePresetHydrationPct = basePresetHydrationPct
        self.hydrationCustomized = hydrationCustomized
    }

    public var isCustom: Bool {
        presetId == Self.customPresetId || FlourMixPreset.fromId(presetId) == nil
    }

    public var totalSeedPct: Int {
        seeds.reduce(0) { $0 + max(0, $1.bakerPct) }
    }

    public func seedPct(_ sku: String) -> Int {
        seeds.first(where: { $0.sku == sku })?.bakerPct ?? 0
    }

    public func isClassicCountryRatio() -> Bool {
        whiteWheatPct == 46 && wholemealPct == 46 && ryePct == 8
    }

    public func normalized() -> FlourMixConfig {
        let clampedRye = min(max(ryePct, 0), 100)
        let clampedWhole = min(max(wholemealPct, 0), 100 - clampedRye)
        let clampedWhite = min(max(100 - clampedWhole - clampedRye, 0), 100)

        let cleanedSeeds = Self.normalizeSeeds(seeds)
        let clampedBase = Self.clampHydration(basePresetHydrationPct)
        let resolvedHydration: Double
        if hydrationCustomized {
            resolvedHydration = Self.clampHydration(hydrationPct)
        } else {
            let totalSeeds = cleanedSeeds.reduce(0) { $0 + $1.bakerPct }
            if totalSeeds == 0 && presetId != Self.customPresetId,
               let preset = FlourMixPreset.fromId(presetId) {
                resolvedHydration = preset.defaultHydrationPct
            } else {
                resolvedHydration = Self.computeAutoHydration(
                    basePresetHydrationPct: clampedBase,
                    totalSeedPct: totalSeeds
                )
            }
        }

        let trimmedPreset = presetId.trimmingCharacters(in: .whitespacesAndNewlines)
        return FlourMixConfig(
            presetId: trimmedPreset.isEmpty ? Self.customPresetId : trimmedPreset,
            whiteWheatPct: clampedWhite,
            wholemealPct: clampedWhole,
            ryePct: clampedRye,
            seeds: cleanedSeeds,
            hydrationPct: resolvedHydration,
            basePresetHydrationPct: clampedBase,
            hydrationCustomized: hydrationCustomized
        )
    }

    public func adjustFlourPct(target: FlourAdjustTarget, deltaPct: Int) -> FlourMixConfig {
        let base = normalized()
        let current: Int
        switch target {
        case .whiteWheat: current = base.whiteWheatPct
        case .wholemeal: current = base.wholemealPct
        case .rye: current = base.ryePct
        }
        let newVal = min(max(current + deltaPct, 0), 100)
        let actualDelta = newVal - current
        if actualDelta == 0 { return base }

        let toAbsorb = -actualDelta
        var next = base
        next.presetId = Self.customPresetId

        switch target {
        case .wholemeal:
            let newWhite = min(max(base.whiteWheatPct + toAbsorb, 0), 100)
            let absorbed = newWhite - base.whiteWheatPct
            let rem = toAbsorb - absorbed
            next.whiteWheatPct = newWhite
            next.wholemealPct = newVal
            next.ryePct = min(max(base.ryePct + rem, 0), 100)
        case .rye:
            let newWhite = min(max(base.whiteWheatPct + toAbsorb, 0), 100)
            let absorbed = newWhite - base.whiteWheatPct
            let rem = toAbsorb - absorbed
            next.whiteWheatPct = newWhite
            next.wholemealPct = min(max(base.wholemealPct + rem, 0), 100)
            next.ryePct = newVal
        case .whiteWheat:
            let newWhole = min(max(base.wholemealPct + toAbsorb, 0), 100)
            let absorbed = newWhole - base.wholemealPct
            let rem = toAbsorb - absorbed
            next.whiteWheatPct = newVal
            next.wholemealPct = newWhole
            next.ryePct = min(max(base.ryePct + rem, 0), 100)
        }
        return next.normalized()
    }

    public func setSeedPct(sku: String, pct: Int) -> FlourMixConfig {
        guard SeedType.fromSku(sku) != nil else { return self }
        let base = normalized()
        let otherTotal = base.seeds.filter { $0.sku != sku }.reduce(0) { $0 + $1.bakerPct }
        let maxAllowed = min(Self.maxSingleSeedPct, max(0, Self.maxTotalSeedPct - otherTotal))
        let clamped = min(max(pct, 0), maxAllowed)

        var updatedSeeds: [SeedAddition] = []
        for seedType in SeedType.allCases {
            let value = (seedType.sku == sku) ? clamped : base.seedPct(seedType.sku)
            if value > 0 {
                updatedSeeds.append(SeedAddition(sku: seedType.sku, bakerPct: value))
            }
        }

        let newTotalSeeds = updatedSeeds.reduce(0) { $0 + $1.bakerPct }
        let nextHydration = base.hydrationCustomized
            ? base.hydrationPct
            : Self.computeAutoHydration(basePresetHydrationPct: base.basePresetHydrationPct, totalSeedPct: newTotalSeeds)

        return FlourMixConfig(
            presetId: Self.customPresetId,
            whiteWheatPct: base.whiteWheatPct,
            wholemealPct: base.wholemealPct,
            ryePct: base.ryePct,
            seeds: updatedSeeds,
            hydrationPct: nextHydration,
            basePresetHydrationPct: base.basePresetHydrationPct,
            hydrationCustomized: base.hydrationCustomized
        )
    }

    public func adjustSeedPct(sku: String, deltaPct: Int) -> FlourMixConfig {
        setSeedPct(sku: sku, pct: seedPct(sku) + deltaPct)
    }

    public func adjustHydration(_ deltaPct: Double) -> FlourMixConfig {
        let base = normalized()
        return FlourMixConfig(
            presetId: Self.customPresetId,
            whiteWheatPct: base.whiteWheatPct,
            wholemealPct: base.wholemealPct,
            ryePct: base.ryePct,
            seeds: base.seeds,
            hydrationPct: Self.clampHydration(base.hydrationPct + deltaPct),
            basePresetHydrationPct: base.basePresetHydrationPct,
            hydrationCustomized: true
        )
    }

    public static func clampHydration(_ value: Double) -> Double {
        let clamped = min(max(value, minHydrationPct), maxHydrationPct)
        return (clamped * 2.0).rounded() / 2.0
    }

    public static func computeAutoHydration(basePresetHydrationPct: Double, totalSeedPct: Int) -> Double {
        let raw = basePresetHydrationPct + Double(max(0, totalSeedPct)) * seedHydrationFactor
        return clampHydration(raw)
    }

    public static func normalizeSeeds(_ rawSeeds: [SeedAddition]) -> [SeedAddition] {
        var bySku: [String: Int] = [:]
        var runningTotal = 0
        for seed in rawSeeds {
            guard SeedType.fromSku(seed.sku) != nil else { continue }
            let existing = bySku[seed.sku] ?? 0
            let withoutExisting = runningTotal - existing
            let maxAllowed = min(maxSingleSeedPct, max(0, maxTotalSeedPct - withoutExisting))
            let clamped = min(max(seed.bakerPct, 0), maxAllowed)
            if clamped > 0 {
                bySku[seed.sku] = clamped
                runningTotal = withoutExisting + clamped
            } else {
                bySku.removeValue(forKey: seed.sku)
                runningTotal = withoutExisting
            }
        }
        return SeedType.allCases.compactMap { type in
            guard let pct = bySku[type.sku], pct > 0 else { return nil }
            return SeedAddition(sku: type.sku, bakerPct: pct)
        }
    }
}
