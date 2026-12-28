import SwiftUI
import CrumbCore

struct RecipeView: View {
    @Bindable var store: AppStateStore
    let palette: CrumbPalette

    private var bake: BakeSession { store.activeBake }
    private var ingredients: ScaledIngredients { bake.currentIngredients() }
    private var timings: ScaledTimings { bake.currentTimings(nowMs: store.nowMs) }
    private var locked: Bool { bake.isScalingLocked() }

    var body: some View {
        ScrollView {
            LazyVStack(alignment: .leading, spacing: 0) {
                scalingSection
                Divider().overlay(palette.divider)

                flourMixSection
                Divider().overlay(palette.divider)

                ambientTempSection
                Divider().overlay(palette.divider)

                ingredientsSection
                Divider().overlay(palette.divider)

                stepsSection
            }
            .padding(.bottom, 24)
        }
        .background(palette.background)
    }

    private var scalingSection: some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack {
                Text(store.strings.flourAmountLabel)
                    .font(.headline)
                    .foregroundStyle(palette.text)
                Spacer()
                Text("\(bake.flourGrams)g")
                    .font(.headline.monospacedDigit())
                    .foregroundStyle(palette.accent)
            }

            HStack(spacing: 8) {
                ForEach(ScalingCalculator.flourPresets, id: \.self) { presetGrams in
                    Button {
                        store.setFlourGrams(presetGrams)
                    } label: {
                        Text("\(presetGrams)g")
                            .font(.subheadline.weight(.medium))
                            .foregroundStyle(bake.flourGrams == presetGrams ? palette.onAccent : palette.text)
                            .padding(.horizontal, 12)
                            .padding(.vertical, 6)
                            .background(
                                bake.flourGrams == presetGrams ? palette.accent : palette.surfaceWarm,
                                in: Capsule()
                            )
                    }
                    .disabled(locked)
                }
                Spacer()
                Button("-50g") { store.setFlourGrams(bake.flourGrams - 50) }
                    .buttonStyle(.borderless)
                    .foregroundStyle(palette.accent)
                    .disabled(locked)
                Button("+50g") { store.setFlourGrams(bake.flourGrams + 50) }
                    .buttonStyle(.borderless)
                    .foregroundStyle(palette.accent)
                    .disabled(locked)
            }

            HStack {
                Text(store.strings.loafCountLabel)
                    .font(.subheadline)
                    .foregroundStyle(palette.text)
                Spacer()
                Button {
                    store.setLoafCount(bake.loafCount - 1)
                } label: {
                    Image(systemName: "minus.circle.fill")
                        .foregroundStyle(palette.accent)
                }
                .disabled(locked || bake.loafCount <= 1)

                Text("\(bake.loafCount)")
                    .font(.headline.monospacedDigit())
                    .frame(minWidth: 28)
                    .foregroundStyle(palette.text)

                Button {
                    store.setLoafCount(bake.loafCount + 1)
                } label: {
                    Image(systemName: "plus.circle.fill")
                        .foregroundStyle(palette.accent)
                }
                .disabled(locked || bake.loafCount >= ScalingCalculator.maxLoafCount)
            }

            Text(
                store.strings.perLoafWeightLabel(
                    loaves: ingredients.loafCount,
                    singleGrams: ingredients.singleLoafDoughWeightGrams,
                    totalGrams: ingredients.totalDoughWeightGrams,
                    isFr: store.state.lang == .fr
                )
            )
            .font(.subheadline.weight(.medium))
            .foregroundStyle(palette.accent)
        }
        .padding(16)
    }

    private var flourMixSection: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text(store.strings.flourMixLabel)
                .font(.headline)
                .foregroundStyle(palette.text)

            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 8) {
                    ForEach(FlourMixPreset.allCases, id: \.self) { preset in
                        let selected = bake.flourMix.presetId == preset.id
                        Button {
                            store.selectFlourPreset(preset)
                        } label: {
                            Text(presetLabel(preset))
                                .font(.caption.weight(.semibold))
                                .foregroundStyle(selected ? palette.onAccent : palette.text)
                                .padding(.horizontal, 12)
                                .padding(.vertical, 6)
                                .background(selected ? palette.accent : palette.surfaceWarm, in: Capsule())
                        }
                        .disabled(locked)
                    }
                }
            }

            flourSliderRow(
                label: store.state.lang == .fr ? "Blé blanche" : "White wheat",
                pct: bake.flourMix.whiteWheatPct,
                target: .whiteWheat
            )
            flourSliderRow(
                label: store.state.lang == .fr ? "Complète" : "Wholemeal",
                pct: bake.flourMix.wholemealPct,
                target: .wholemeal
            )
            flourSliderRow(
                label: store.state.lang == .fr ? "Seigle" : "Rye",
                pct: bake.flourMix.ryePct,
                target: .rye
            )

            HStack {
                Text(store.strings.hydrationLabel)
                    .font(.subheadline)
                    .foregroundStyle(palette.text)
                Spacer()
                Button("-0.5%") { store.adjustHydration(-0.5) }
                    .foregroundStyle(palette.accent)
                    .disabled(locked)
                Text(String(format: "%.1f%%", bake.flourMix.hydrationPct))
                    .font(.subheadline.monospacedDigit().bold())
                    .foregroundStyle(palette.text)
                    .frame(minWidth: 56)
                Button("+0.5%") { store.adjustHydration(0.5) }
                    .foregroundStyle(palette.accent)
                    .disabled(locked)
            }

            Text(store.strings.seedsLabel)
                .font(.subheadline.weight(.medium))
                .foregroundStyle(palette.textMuted)

            LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible())], spacing: 8) {
                ForEach(SeedType.allCases, id: \.self) { seed in
                    let pct = bake.flourMix.seedPct(seed.sku)
                    HStack {
                        Text(seed.label(store.state.lang))
                            .font(.caption)
                            .foregroundStyle(palette.text)
                        Spacer()
                        Button("-") { store.adjustSeedPct(seed, delta: -1) }
                            .disabled(locked || pct <= 0)
                        Text("\(pct)%")
                            .font(.caption.monospacedDigit())
                            .foregroundStyle(palette.text)
                        Button("+") { store.adjustSeedPct(seed, delta: 1) }
                            .disabled(locked)
                    }
                    .padding(.horizontal, 10)
                    .padding(.vertical, 6)
                    .background(pct > 0 ? palette.accentSoft : palette.surfaceWarm, in: RoundedRectangle(cornerRadius: 8))
                }
            }
        }
        .padding(16)
    }

    private func flourSliderRow(label: String, pct: Int, target: FlourAdjustTarget) -> some View {
        HStack {
            Text(label)
                .font(.subheadline)
                .foregroundStyle(palette.text)
            Spacer()
            Button("-5%") { store.adjustFlourPct(target, delta: -5) }
                .font(.caption)
                .foregroundStyle(palette.accent)
                .disabled(locked)
            Text("\(pct)%")
                .font(.subheadline.monospacedDigit())
                .frame(width: 44)
                .foregroundStyle(palette.text)
            Button("+5%") { store.adjustFlourPct(target, delta: 5) }
                .font(.caption)
                .foregroundStyle(palette.accent)
                .disabled(locked)
        }
    }

    private var ambientTempSection: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack {
                Text(store.strings.ambientTempLabel)
                    .font(.headline)
                    .foregroundStyle(palette.text)
                Spacer()
                Text("\(String(format: "%.1f", bake.ambientTempC))°C • ~\(ScalingCalculator.formatDurationCompact(timings.bulkMinutes))")
                    .font(.subheadline.monospacedDigit())
                    .foregroundStyle(palette.accent)
            }

            HStack(spacing: 12) {
                Button("-1°C") { store.adjustAmbientTemp(delta: -1.0) }
                    .padding(.horizontal, 12)
                    .padding(.vertical, 6)
                    .background(palette.surfaceWarm, in: Capsule())
                Button("+1°C") { store.adjustAmbientTemp(delta: 1.0) }
                    .padding(.horizontal, 12)
                    .padding(.vertical, 6)
                    .background(palette.surfaceWarm, in: Capsule())
                Spacer()
                Button {
                    Task { await store.detectAmbientTemperature() }
                } label: {
                    Label(store.strings.autoDetectTempBtn, systemImage: "location.fill")
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(palette.onAccent)
                        .padding(.horizontal, 12)
                        .padding(.vertical, 6)
                        .background(palette.accent, in: Capsule())
                }
            }
        }
        .padding(16)
    }

    private var ingredientsSection: some View {
        let items = ScalingCalculator.scaledIngredientsList(
            flourGrams: bake.flourGrams,
            loafCount: bake.loafCount,
            lang: store.state.lang,
            flourMix: bake.flourMix
        )
        return VStack(alignment: .leading, spacing: 10) {
            Text(store.state.lang == .fr ? "Ingrédients" : "Ingredients")
                .font(.headline)
                .foregroundStyle(palette.text)

            ForEach(items) { item in
                let checked = bake.checkedIngredients.contains(item.id)
                Button {
                    store.toggleIngredient(item.id)
                } label: {
                    HStack(alignment: .top, spacing: 10) {
                        Image(systemName: checked ? "checkmark.circle.fill" : "circle")
                            .foregroundStyle(checked ? palette.success : palette.textMuted)
                            .padding(.top, 2)
                        VStack(alignment: .leading, spacing: 2) {
                            Text(item.title)
                                .font(.subheadline.weight(.semibold))
                                .strikethrough(checked)
                                .foregroundStyle(checked ? palette.textMuted : palette.text)
                            Text(item.detail)
                                .font(.caption)
                                .foregroundStyle(palette.textMuted)
                                .multilineTextAlignment(.leading)
                        }
                        Spacer()
                    }
                    .padding(.vertical, 4)
                }
                if item.id != items.last?.id {
                    Divider().overlay(palette.divider)
                }
            }

            Button {
                store.activeTab = .timer
            } label: {
                Text(store.state.lang == .fr ? "Ouvrir le minuteur" : "Open Bake Timer")
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(palette.onAccent)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 12)
                    .background(palette.accent, in: RoundedRectangle(cornerRadius: 10))
            }
            .padding(.top, 6)
        }
        .padding(16)
    }

    private var stepsSection: some View {
        let steps = ScalingCalculator.scaledRecipeSteps(
            flourGrams: bake.flourGrams,
            loafCount: bake.loafCount,
            lang: store.state.lang,
            flourMix: bake.flourMix,
            ambientTempC: bake.ambientTempC
        )
        return VStack(alignment: .leading, spacing: 12) {
            Text(store.state.lang == .fr ? "Étapes de préparation" : "Preparation Steps")
                .font(.headline)
                .foregroundStyle(palette.text)

            ForEach(steps) { step in
                VStack(alignment: .leading, spacing: 4) {
                    Text("\(step.num). \(step.title(store.state.lang))")
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(step.highlight ? palette.accent : palette.text)
                    Text(step.body(store.state.lang))
                        .font(.caption)
                        .foregroundStyle(palette.textMuted)
                }
                .padding(.vertical, 4)
                if step.num != steps.last?.num {
                    Divider().overlay(palette.divider)
                }
            }
        }
        .padding(16)
    }

    private func presetLabel(_ preset: FlourMixPreset) -> String {
        switch preset {
        case .classicCountry: return store.state.lang == .fr ? "Campagne" : "Classic"
        case .tartineCountry: return "Tartine 90/10"
        case .wholemealHearth: return store.state.lang == .fr ? "Complet" : "Wholemeal"
        case .ryeWheat: return store.state.lang == .fr ? "Seigle & Blé" : "Rye & Wheat"
        case .seededMultigrain: return store.state.lang == .fr ? "Aux Graines" : "Seeded"
        }
    }
}
