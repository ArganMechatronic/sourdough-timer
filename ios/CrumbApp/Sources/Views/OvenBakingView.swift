import SwiftUI
import CrumbCore

struct OvenBakingView: View {
    @Bindable var store: AppStateStore
    let palette: CrumbPalette

    private var bake: BakeSession { store.activeBake }
    private var timings: ScaledTimings { bake.currentTimings(nowMs: store.nowMs) }

    var body: some View {
        let elapsed = bake.currentStageElapsedMs(nowMs: store.nowMs)
        let total = timings.totalBakingDurationMs
        let remaining = max(0, total - elapsed)
        let activePhase = bake.currentOvenPhase(nowMs: store.nowMs)
        let overtime = bake.ovenOvertimeMs(nowMs: store.nowMs)

        VStack(alignment: .leading, spacing: 14) {
            HStack {
                Text(store.strings.ovenTitle)
                    .font(.title3.bold())
                    .foregroundStyle(palette.text)
                Spacer()
                Text("\(timings.ovenTempC(activePhase))°C")
                    .font(.title3.monospacedDigit().bold())
                    .foregroundStyle(palette.accent)
            }

            if overtime > 0 {
                HStack {
                    Image(systemName: "flame.fill")
                        .foregroundStyle(palette.alert)
                    Text(
                        store.state.lang == .fr
                            ? "Pain encore au four ! (+\(TimeFormatting.formatMMSS(overtime)))"
                            : "Bread still in oven! (+\(TimeFormatting.formatMMSS(overtime)))"
                    )
                    .font(.subheadline.weight(.bold))
                    .foregroundStyle(palette.alert)
                }
                .padding(12)
                .frame(maxWidth: .infinity, alignment: .leading)
                .background(palette.alertSoft, in: RoundedRectangle(cornerRadius: 10))
            }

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

            Divider().overlay(palette.divider)

            ForEach(OvenPhase.allCases, id: \.self) { phase in
                let isCurrent = (phase == activePhase && bake.status != .idle)
                HStack {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(phaseLabel(phase))
                            .font(.subheadline.weight(isCurrent ? .bold : .medium))
                            .foregroundStyle(isCurrent ? palette.accent : palette.text)
                        Text("\(timings.ovenDurationMinutes(phase)) min • \(timings.ovenTempC(phase))°C")
                            .font(.caption)
                            .foregroundStyle(palette.textMuted)
                    }
                    Spacer()
                    Button("-1m") { store.adjustOvenPhase(phase, deltaMin: -1) }
                        .padding(.horizontal, 10)
                        .padding(.vertical, 5)
                        .background(palette.surfaceWarm, in: Capsule())
                    Button("+1m") { store.adjustOvenPhase(phase, deltaMin: 1) }
                        .padding(.horizontal, 10)
                        .padding(.vertical, 5)
                        .background(palette.surfaceWarm, in: Capsule())
                }
                .padding(.vertical, 4)
                if phase != .upsideDown {
                    Divider().overlay(palette.divider)
                }
            }

            HStack(spacing: 10) {
                if bake.status == .running {
                    Button(store.strings.btnPause) { store.pauseTimer() }
                        .buttonStyle(CrumbTonalButtonStyle(bg: palette.surfaceWarm, fg: palette.text))
                } else if bake.status != .finished {
                    Button(bake.status == .paused ? store.strings.btnResume : store.strings.btnStart) {
                        store.startOrResumeTimer()
                    }
                    .buttonStyle(CrumbTonalButtonStyle(bg: palette.accent, fg: palette.onAccent))
                }

                Button(store.strings.moveToCoolingBtn) {
                    store.moveToCooling()
                }
                .buttonStyle(CrumbTonalButtonStyle(bg: palette.successSoft, fg: palette.success))
            }
        }
        .padding(16)
    }

    private func phaseLabel(_ phase: OvenPhase) -> String {
        switch phase {
        case .closed: return store.strings.ovenClosedLabel
        case .open: return store.strings.ovenOpenLabel
        case .upsideDown: return store.strings.ovenUpsideDownLabel
        }
    }
}
