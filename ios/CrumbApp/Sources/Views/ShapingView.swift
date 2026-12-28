import SwiftUI
import CrumbCore

struct ShapingView: View {
    @Bindable var store: AppStateStore
    let palette: CrumbPalette

    private var bake: BakeSession { store.activeBake }
    private var ingredients: ScaledIngredients { bake.currentIngredients() }
    private var timings: ScaledTimings { bake.currentTimings(nowMs: store.nowMs) }

    var body: some View {
        let elapsed = bake.currentStageElapsedMs(nowMs: store.nowMs)
        let duration = timings.firstShapingDurationMs
        let remaining = max(0, duration - elapsed)

        VStack(alignment: .leading, spacing: 14) {
            Text(store.strings.shapingTitle)
                .font(.title3.bold())
                .foregroundStyle(palette.text)

            Text(store.strings.shapingRestDesc)
                .font(.subheadline)
                .foregroundStyle(palette.textMuted)

            // R1: Theoretical per-loaf weight prominently displayed on shaping step
            HStack(spacing: 10) {
                Image(systemName: "scalemass.fill")
                    .foregroundStyle(palette.accent)
                Text(
                    store.strings.perLoafWeightLabel(
                        loaves: ingredients.loafCount,
                        singleGrams: ingredients.singleLoafDoughWeightGrams,
                        totalGrams: ingredients.totalDoughWeightGrams,
                        isFr: store.state.lang == .fr
                    )
                )
                .font(.subheadline.weight(.semibold))
                .foregroundStyle(palette.accent)
            }
            .padding(12)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(palette.accentSoft, in: RoundedRectangle(cornerRadius: 10))

            Divider().overlay(palette.divider)

            HStack {
                VStack(alignment: .leading) {
                    Text(store.strings.elapsedLabel)
                        .font(.caption)
                        .foregroundStyle(palette.textMuted)
                    Text(TimeFormatting.formatMMSS(elapsed))
                        .font(.title2.monospacedDigit().bold())
                        .foregroundStyle(palette.text)
                }
                Spacer()
                VStack(alignment: .trailing) {
                    Text(store.strings.remainingLabel)
                        .font(.caption)
                        .foregroundStyle(palette.textMuted)
                    Text(TimeFormatting.formatMMSS(remaining))
                        .font(.title2.monospacedDigit().bold())
                        .foregroundStyle(palette.accent)
                }
            }

            HStack(spacing: 10) {
                if bake.status == .running {
                    Button(store.strings.btnPause) { store.pauseTimer() }
                        .buttonStyle(CrumbTonalButtonStyle(bg: palette.surfaceWarm, fg: palette.text))
                } else {
                    Button(bake.status == .paused ? store.strings.btnResume : store.strings.btnStart) {
                        store.startOrResumeTimer()
                    }
                    .buttonStyle(CrumbTonalButtonStyle(bg: palette.accent, fg: palette.onAccent))
                }
                Button(store.strings.proceedToColdProofBtn) {
                    store.proceedToColdProof()
                }
                .buttonStyle(CrumbTonalButtonStyle(bg: palette.successSoft, fg: palette.success))
            }
        }
        .padding(16)
    }
}
