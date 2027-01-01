import SwiftUI
import CrumbCore

struct StagePreviewView: View {
    let stage: BakeStage
    let isPastStage: Bool
    let bake: BakeSession
    let timings: ScaledTimings
    let ingredients: ScaledIngredients
    let bulkSteps: [FermentationStep]
    let strings: CrumbStrings
    let palette: CrumbPalette
    let onReturnToActive: () -> Void

    @State private var showInfoSheet = false

    private var stageTitle: String {
        switch stage {
        case .preparation: return strings.ingredientsTitle
        case .bulkFermentation: return strings.stageBulkShort
        case .firstShaping: return strings.firstShapingTitle
        case .coldProof: return strings.coldProofTitle
        case .baking: return strings.ovenTitle
        case .completed: return strings.completedTitle
        }
    }

    var body: some View {
        let tagBg = isPastStage ? palette.successSoft : palette.surfaceWarm
        let tagFg = isPastStage ? palette.success : palette.textMuted
        let tagText = isPastStage ? strings.previewCompletedTag : strings.previewStageTag

        VStack(alignment: .leading, spacing: 12) {
            HStack(spacing: 8) {
                Text(stageTitle)
                    .font(.headline)
                    .foregroundStyle(palette.text)

                Spacer()

                Text(tagText.uppercased())
                    .font(.system(size: 10, weight: .bold))
                    .foregroundStyle(tagFg)
                    .padding(.horizontal, 10)
                    .padding(.vertical, 4)
                    .background(tagBg, in: Capsule())

                Button {
                    showInfoSheet = true
                } label: {
                    Image(systemName: "info.circle")
                        .font(.system(size: 18))
                        .foregroundStyle(palette.textMuted)
                        .frame(width: 34, height: 34)
                }
                .accessibilityLabel(strings.stageInfoDesc)
            }

            stageSummaryContent

            Button(action: onReturnToActive) {
                Text(strings.timelineReturnActiveBtn)
                    .font(.subheadline.weight(.bold))
                    .foregroundStyle(palette.accent)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 11)
                    .background(palette.accentSoft, in: RoundedRectangle(cornerRadius: 10))
            }
        }
        .padding(.horizontal, 4)
        .padding(.vertical, 12)
        .sheet(isPresented: $showInfoSheet) {
            StagePreviewInfoSheet(
                title: stageTitle,
                stage: stage,
                bake: bake,
                timings: timings,
                ingredients: ingredients,
                strings: strings,
                palette: palette
            )
        }
    }

    @ViewBuilder
    private var stageSummaryContent: some View {
        switch stage {
        case .bulkFermentation:
            let bulkDuration = ScalingCalculator.formatDurationCompact(timings.bulkMinutes)
            Text(strings.expectedFinishGenericBulkSub(bulkDuration))
                .font(.subheadline.weight(.semibold))
                .foregroundStyle(palette.accent)

            VStack(spacing: 0) {
                ForEach(Array(bulkSteps.enumerated()), id: \.element.id) { idx, step in
                    HStack {
                        Text(step.name(strings.lang))
                            .font(.subheadline.weight(.semibold))
                            .foregroundStyle(palette.text)
                        Spacer()
                        Text(step.offsetLabel)
                            .font(.caption.monospacedDigit().weight(.bold))
                            .foregroundStyle(palette.accent)
                    }
                    .padding(.horizontal, 4)
                    .padding(.vertical, 10)

                    if idx < bulkSteps.count - 1 {
                        Divider().overlay(palette.divider)
                    }
                }
            }

        case .firstShaping:
            Text(
                strings.shapingPerLoafReadout(
                    loaves: ingredients.loafCount,
                    singleGrams: ingredients.singleLoafDoughWeightGrams,
                    totalGrams: ingredients.totalDoughWeightGrams
                )
            )
            .font(.subheadline.monospacedDigit().weight(.bold))
            .foregroundStyle(palette.accent)

            Text(strings.firstShapingWaitLabel(timings.firstShapingMinutes))
                .font(.subheadline.monospacedDigit())
                .foregroundStyle(palette.textMuted)

        case .coldProof:
            Text(strings.expectedFinishFridgeWindowValue)
                .font(.subheadline.monospacedDigit().weight(.semibold))
                .foregroundStyle(palette.accent)

            Text(
                strings.coldProofShapePerLoaf(
                    loaves: ingredients.loafCount,
                    singleGrams: ingredients.singleLoafDoughWeightGrams
                )
            )
            .font(.caption.monospacedDigit())
            .foregroundStyle(palette.textMuted)

        case .baking:
            let phases: [(String, Int, Int)] = [
                (strings.ovenClosedLabel, timings.closedOvenMinutes, timings.closedOvenTempC),
                (strings.ovenOpenLabel, timings.openOvenMinutes, timings.openOvenTempC),
                (strings.ovenUpsideDownLabel, timings.upsideDownMinutes, timings.upsideDownTempC)
            ]
            VStack(spacing: 0) {
                ForEach(Array(phases.enumerated()), id: \.offset) { idx, item in
                    HStack {
                        Text(item.0)
                            .font(.subheadline.weight(.semibold))
                            .foregroundStyle(palette.text)
                        Spacer()
                        Text("\(item.1) min • \(item.2)°C")
                            .font(.caption.monospacedDigit().weight(.bold))
                            .foregroundStyle(palette.accent)
                    }
                    .padding(.horizontal, 4)
                    .padding(.vertical, 10)

                    if idx < phases.count - 1 {
                        Divider().overlay(palette.divider)
                    }
                }
            }

        case .completed:
            Text(strings.expectedFinishCoolingSub(timings.coolingMinutes))
                .font(.subheadline.monospacedDigit().weight(.semibold))
                .foregroundStyle(palette.accent)

        case .preparation:
            EmptyView()
        }
    }
}

private struct StagePreviewInfoSheet: View {
    let title: String
    let stage: BakeStage
    let bake: BakeSession
    let timings: ScaledTimings
    let ingredients: ScaledIngredients
    let strings: CrumbStrings
    let palette: CrumbPalette
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    switch stage {
                    case .bulkFermentation:
                        let bulkStep = ScalingCalculator.scaledRecipeSteps(
                            flourGrams: bake.flourGrams,
                            loafCount: bake.loafCount,
                            lang: strings.lang,
                            flourMix: bake.flourMix
                        ).first { $0.num == 4 }

                        Text(strings.bulkFoldTip)
                            .font(.body)
                            .foregroundStyle(palette.text)
                        if let bulkStep {
                            Text(bulkStep.body(strings.lang))
                                .font(.footnote)
                                .foregroundStyle(palette.textMuted)
                        }

                    case .firstShaping:
                        Text(strings.firstShapingDesc(timings.firstShapingMinutes))
                            .font(.body)
                            .foregroundStyle(palette.text)

                    case .coldProof:
                        Text(strings.secondShapingDesc)
                            .font(.body)
                            .foregroundStyle(palette.text)
                        Text("• \(strings.secondShapingStep1(loaves: ingredients.loafCount, singleGrams: ingredients.singleLoafDoughWeightGrams))")
                            .font(.footnote)
                            .foregroundStyle(palette.textMuted)
                        Text("• \(strings.secondShapingStep2)")
                            .font(.footnote)
                            .foregroundStyle(palette.textMuted)
                        Divider().overlay(palette.divider)
                        Text(strings.coldProofWindowLabel)
                            .font(.subheadline.weight(.bold))
                            .foregroundStyle(palette.accent)
                        Text(strings.coldProofDesc)
                            .font(.footnote)
                            .foregroundStyle(palette.textMuted)

                    case .baking:
                        Text(strings.ovenPhaseClosedDesc(minutes: timings.closedOvenMinutes, tempC: timings.closedOvenTempC))
                            .font(.footnote)
                            .foregroundStyle(palette.text)
                        Text(strings.ovenPhaseOpenDesc(minutes: timings.openOvenMinutes, tempC: timings.openOvenTempC))
                            .font(.footnote)
                            .foregroundStyle(palette.text)
                        Text(strings.ovenPhaseUpsideDownDesc(minutes: timings.upsideDownMinutes, tempC: timings.upsideDownTempC))
                            .font(.footnote)
                            .foregroundStyle(palette.text)
                        Text(strings.ovenAutoChainNote)
                            .font(.footnote)
                            .foregroundStyle(palette.textMuted)
                        if ingredients.loafCount > 1 {
                            Text(strings.bakingMultiLoafNote(loaves: ingredients.loafCount, singleGrams: ingredients.singleLoafDoughWeightGrams))
                                .font(.footnote)
                                .foregroundStyle(palette.infoText)
                        }

                    case .completed:
                        Text(strings.coolingDesc(timings.coolingMinutes))
                            .font(.body)
                            .foregroundStyle(palette.text)
                        Text(strings.coolingAirGapTip)
                            .font(.footnote)
                            .foregroundStyle(palette.textMuted)

                    case .preparation:
                        EmptyView()
                    }
                }
                .padding(16)
            }
            .background(palette.background.ignoresSafeArea())
            .navigationTitle(title)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button(strings.closeBtn) {
                        dismiss()
                    }
                    .fontWeight(.bold)
                    .foregroundStyle(palette.accent)
                }
            }
        }
        .presentationDetents([.medium])
    }
}
