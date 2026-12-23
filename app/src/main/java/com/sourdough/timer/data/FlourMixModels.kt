package com.sourdough.timer.data

import kotlin.math.roundToInt

object IngredientSkus {
    const val FLOUR_WHEAT_WHITE = "FLOUR-WHEAT-WHITE"
    const val FLOUR_WHEAT_WHOLEMEAL = "FLOUR-WHEAT-WHOLEMEAL"
    const val FLOUR_RYE_DARK = "FLOUR-RYE-DARK"
    const val FLOUR_SPELT_WHOLE = "FLOUR-SPELT-WHOLE"

    const val SEED_SESAME = "SEED-SESAME"
    const val SEED_SUNFLOWER = "SEED-SUNFLOWER"
    const val SEED_PUMPKIN = "SEED-PUMPKIN"
    const val SEED_FLAX = "SEED-FLAX"
    const val SEED_POPPY = "SEED-POPPY"
    const val SEED_CHIA = "SEED-CHIA"

    const val WATER_ROOM = "WATER-ROOM"
    const val SALT_FINE = "SALT-FINE"
    const val STARTER_LEVAIN = "STARTER-LEVAIN"
}

enum class SeedType(
    val sku: String,
    val nameEn: String,
    val nameFr: String
) {
    SESAME(IngredientSkus.SEED_SESAME, "Sesame", "Sésame"),
    SUNFLOWER(IngredientSkus.SEED_SUNFLOWER, "Sunflower", "Tournesol"),
    PUMPKIN(IngredientSkus.SEED_PUMPKIN, "Pumpkin", "Courge"),
    FLAX(IngredientSkus.SEED_FLAX, "Flax", "Lin"),
    POPPY(IngredientSkus.SEED_POPPY, "Poppy", "Pavot"),
    CHIA(IngredientSkus.SEED_CHIA, "Chia", "Chia");

    fun label(lang: AppLanguage): String = if (lang == AppLanguage.FR) nameFr else nameEn

    companion object {
        fun fromSku(sku: String?): SeedType? = entries.firstOrNull { it.sku == sku }
    }
}

data class SeedAddition(
    val sku: String,
    val bakerPct: Int
) {
    val seedType: SeedType? get() = SeedType.fromSku(sku)
}

enum class FlourAdjustTarget {
    WHITE_WHEAT,
    WHOLEMEAL,
    RYE
}

enum class FlourMixPreset(
    val id: String,
    val whiteWheatPct: Int,
    val wholemealPct: Int,
    val ryePct: Int,
    val defaultHydrationPct: Double,
    val baseHydrationPct: Double,
    val defaultSeeds: List<SeedAddition>
) {
    CLASSIC_COUNTRY(
        id = "classic_country",
        whiteWheatPct = 46,
        wholemealPct = 46,
        ryePct = 8,
        defaultHydrationPct = 72.0,
        baseHydrationPct = 72.0,
        defaultSeeds = emptyList()
    ),
    TARTINE_COUNTRY(
        id = "tartine_country",
        whiteWheatPct = 90,
        wholemealPct = 10,
        ryePct = 0,
        defaultHydrationPct = 75.0,
        baseHydrationPct = 75.0,
        defaultSeeds = emptyList()
    ),
    WHOLEMEAL_HEARTH(
        id = "wholemeal_hearth",
        whiteWheatPct = 40,
        wholemealPct = 60,
        ryePct = 0,
        defaultHydrationPct = 78.0,
        baseHydrationPct = 78.0,
        defaultSeeds = emptyList()
    ),
    RYE_WHEAT(
        id = "rye_wheat",
        whiteWheatPct = 65,
        wholemealPct = 15,
        ryePct = 20,
        defaultHydrationPct = 76.0,
        baseHydrationPct = 76.0,
        defaultSeeds = emptyList()
    ),
    SEEDED_MULTIGRAIN(
        id = "seeded_multigrain",
        whiteWheatPct = 70,
        wholemealPct = 20,
        ryePct = 10,
        defaultHydrationPct = 80.0,
        baseHydrationPct = 75.0,
        defaultSeeds = listOf(
            SeedAddition(IngredientSkus.SEED_SESAME, 5),
            SeedAddition(IngredientSkus.SEED_SUNFLOWER, 5),
            SeedAddition(IngredientSkus.SEED_PUMPKIN, 5),
            SeedAddition(IngredientSkus.SEED_FLAX, 3),
            SeedAddition(IngredientSkus.SEED_POPPY, 2)
        )
    );

    fun toConfig(): FlourMixConfig = FlourMixConfig(
        presetId = id,
        whiteWheatPct = whiteWheatPct,
        wholemealPct = wholemealPct,
        ryePct = ryePct,
        seeds = defaultSeeds,
        hydrationPct = defaultHydrationPct,
        basePresetHydrationPct = baseHydrationPct,
        hydrationCustomized = false
    )

    companion object {
        fun fromId(id: String?): FlourMixPreset? = entries.firstOrNull { it.id == id }
    }
}

data class FlourMixConfig(
    val presetId: String = FlourMixPreset.CLASSIC_COUNTRY.id,
    val whiteWheatPct: Int = FlourMixPreset.CLASSIC_COUNTRY.whiteWheatPct,
    val wholemealPct: Int = FlourMixPreset.CLASSIC_COUNTRY.wholemealPct,
    val ryePct: Int = FlourMixPreset.CLASSIC_COUNTRY.ryePct,
    val seeds: List<SeedAddition> = emptyList(),
    val hydrationPct: Double = FlourMixPreset.CLASSIC_COUNTRY.defaultHydrationPct,
    val basePresetHydrationPct: Double = FlourMixPreset.CLASSIC_COUNTRY.baseHydrationPct,
    val hydrationCustomized: Boolean = false
) {
    val isCustom: Boolean
        get() = presetId == CUSTOM_PRESET_ID || FlourMixPreset.fromId(presetId) == null

    val totalSeedPct: Int
        get() = seeds.sumOf { it.bakerPct.coerceAtLeast(0) }

    fun seedPct(sku: String): Int =
        seeds.firstOrNull { it.sku == sku }?.bakerPct ?: 0

    fun isClassicCountryRatio(): Boolean =
        whiteWheatPct == 46 && wholemealPct == 46 && ryePct == 8

    fun normalized(): FlourMixConfig {
        val clampedRye = ryePct.coerceIn(0, 100)
        val clampedWhole = wholemealPct.coerceIn(0, 100 - clampedRye)
        val clampedWhite = (100 - clampedWhole - clampedRye).coerceIn(0, 100)

        val cleanedSeeds = normalizeSeeds(seeds)
        val clampedBase = clampHydration(basePresetHydrationPct)
        val resolvedHydration = if (hydrationCustomized) {
            clampHydration(hydrationPct)
        } else {
            val totalSeeds = cleanedSeeds.sumOf { it.bakerPct }
            if (totalSeeds == 0 && presetId != CUSTOM_PRESET_ID) {
                FlourMixPreset.fromId(presetId)?.defaultHydrationPct ?: clampHydration(hydrationPct)
            } else {
                computeAutoHydration(clampedBase, totalSeeds)
            }
        }
        return copy(
            presetId = presetId.ifBlank { CUSTOM_PRESET_ID },
            whiteWheatPct = clampedWhite,
            wholemealPct = clampedWhole,
            ryePct = clampedRye,
            seeds = cleanedSeeds,
            hydrationPct = resolvedHydration,
            basePresetHydrationPct = clampedBase
        )
    }

    /**
     * Deterministic 3-way flour rebalancing preserving whiteWheatPct + wholemealPct + ryePct == 100.
     * - Adjusting Wholemeal or Rye: primary absorber = White Wheat, secondary = remaining grain.
     * - Adjusting White Wheat: primary absorber = Wholemeal, secondary = Rye.
     */
    fun adjustFlourPct(target: FlourAdjustTarget, deltaPct: Int): FlourMixConfig {
        val base = normalized()
        val current = when (target) {
            FlourAdjustTarget.WHITE_WHEAT -> base.whiteWheatPct
            FlourAdjustTarget.WHOLEMEAL -> base.wholemealPct
            FlourAdjustTarget.RYE -> base.ryePct
        }
        val newVal = (current + deltaPct).coerceIn(0, 100)
        val actualDelta = newVal - current
        if (actualDelta == 0) {
            return base
        }

        val toAbsorb = -actualDelta
        return when (target) {
            FlourAdjustTarget.WHOLEMEAL -> {
                val newWhite = (base.whiteWheatPct + toAbsorb).coerceIn(0, 100)
                val absorbedByWhite = newWhite - base.whiteWheatPct
                val rem = toAbsorb - absorbedByWhite
                val newRye = (base.ryePct + rem).coerceIn(0, 100)
                base.copy(
                    presetId = CUSTOM_PRESET_ID,
                    whiteWheatPct = newWhite,
                    wholemealPct = newVal,
                    ryePct = newRye
                ).normalized()
            }
            FlourAdjustTarget.RYE -> {
                val newWhite = (base.whiteWheatPct + toAbsorb).coerceIn(0, 100)
                val absorbedByWhite = newWhite - base.whiteWheatPct
                val rem = toAbsorb - absorbedByWhite
                val newWhole = (base.wholemealPct + rem).coerceIn(0, 100)
                base.copy(
                    presetId = CUSTOM_PRESET_ID,
                    whiteWheatPct = newWhite,
                    wholemealPct = newWhole,
                    ryePct = newVal
                ).normalized()
            }
            FlourAdjustTarget.WHITE_WHEAT -> {
                val newWhole = (base.wholemealPct + toAbsorb).coerceIn(0, 100)
                val absorbedByWhole = newWhole - base.wholemealPct
                val rem = toAbsorb - absorbedByWhole
                val newRye = (base.ryePct + rem).coerceIn(0, 100)
                base.copy(
                    presetId = CUSTOM_PRESET_ID,
                    whiteWheatPct = newVal,
                    wholemealPct = newWhole,
                    ryePct = newRye
                ).normalized()
            }
        }
    }

    fun setSeedPct(sku: String, pct: Int): FlourMixConfig {
        if (SeedType.fromSku(sku) == null) return this
        val base = normalized()
        val otherTotal = base.seeds.filter { it.sku != sku }.sumOf { it.bakerPct }
        val maxAllowedForSeed = minOf(MAX_SINGLE_SEED_PCT, (MAX_TOTAL_SEED_PCT - otherTotal).coerceAtLeast(0))
        val clamped = pct.coerceIn(0, maxAllowedForSeed)

        val updatedSeeds = buildList {
            for (seedType in SeedType.entries) {
                val value = if (seedType.sku == sku) clamped else base.seedPct(seedType.sku)
                if (value > 0) add(SeedAddition(seedType.sku, value))
            }
        }

        val newTotalSeeds = updatedSeeds.sumOf { it.bakerPct }
        val nextHydration = if (base.hydrationCustomized) {
            base.hydrationPct
        } else {
            computeAutoHydration(base.basePresetHydrationPct, newTotalSeeds)
        }

        return base.copy(
            presetId = CUSTOM_PRESET_ID,
            seeds = updatedSeeds,
            hydrationPct = nextHydration
        )
    }

    fun adjustSeedPct(sku: String, deltaPct: Int): FlourMixConfig =
        setSeedPct(sku, seedPct(sku) + deltaPct)

    fun adjustHydration(deltaPct: Double): FlourMixConfig {
        val base = normalized()
        val nextHydration = clampHydration(base.hydrationPct + deltaPct)
        return base.copy(
            presetId = CUSTOM_PRESET_ID,
            hydrationPct = nextHydration,
            hydrationCustomized = true
        )
    }

    fun setHydration(targetHydrationPct: Double): FlourMixConfig {
        val base = normalized()
        val nextHydration = clampHydration(targetHydrationPct)
        return base.copy(
            presetId = CUSTOM_PRESET_ID,
            hydrationPct = nextHydration,
            hydrationCustomized = true
        )
    }

    companion object {
        const val CUSTOM_PRESET_ID = "custom"
        const val MIN_HYDRATION_PCT = 65.0
        const val MAX_HYDRATION_PCT = 90.0
        const val MAX_SINGLE_SEED_PCT = 15
        const val MAX_TOTAL_SEED_PCT = 30
        const val SEED_HYDRATION_FACTOR = 0.25

        val DEFAULT: FlourMixConfig = FlourMixPreset.CLASSIC_COUNTRY.toConfig()

        fun fromPreset(preset: FlourMixPreset): FlourMixConfig = preset.toConfig()

        fun clampHydration(value: Double): Double {
            val clamped = value.coerceIn(MIN_HYDRATION_PCT, MAX_HYDRATION_PCT)
            return (clamped * 2.0).roundToInt() / 2.0
        }

        fun computeAutoHydration(basePresetHydrationPct: Double, totalSeedPct: Int): Double {
            val raw = basePresetHydrationPct + totalSeedPct.coerceAtLeast(0) * SEED_HYDRATION_FACTOR
            return clampHydration(raw)
        }

        fun normalizeSeeds(rawSeeds: List<SeedAddition>): List<SeedAddition> {
            val bySku = linkedMapOf<String, Int>()
            var runningTotal = 0
            for (seed in rawSeeds) {
                if (SeedType.fromSku(seed.sku) == null) continue
                val existing = bySku[seed.sku] ?: 0
                val withoutExisting = runningTotal - existing
                val maxAllowed = minOf(
                    MAX_SINGLE_SEED_PCT,
                    (MAX_TOTAL_SEED_PCT - withoutExisting).coerceAtLeast(0)
                )
                val clamped = seed.bakerPct.coerceIn(0, maxAllowed)
                if (clamped > 0) {
                    bySku[seed.sku] = clamped
                    runningTotal = withoutExisting + clamped
                } else {
                    bySku.remove(seed.sku)
                    runningTotal = withoutExisting
                }
            }
            return SeedType.entries.mapNotNull { type ->
                val pct = bySku[type.sku] ?: 0
                if (pct > 0) SeedAddition(type.sku, pct) else null
            }
        }
    }
}
