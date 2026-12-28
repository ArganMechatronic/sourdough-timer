import SwiftUI
import CrumbCore

struct CompletedView: View {
    @Bindable var store: AppStateStore
    let palette: CrumbPalette
    @State private var nameInput: String = ""

    private var bake: BakeSession { store.activeBake }
    private var timings: ScaledTimings { bake.currentTimings(nowMs: store.nowMs) }

    var body: some View {
        let elapsed = bake.currentStageElapsedMs(nowMs: store.nowMs)
        let remaining = max(0, timings.coolingDurationMs - elapsed)

        VStack(alignment: .leading, spacing: 14) {
            Text(bake.status == .finished ? store.strings.completedTitle : store.strings.coolingTitle)
                .font(.title3.bold())
                .foregroundStyle(palette.text)

            if bake.status != .finished {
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

                Button(store.state.lang == .fr ? "Terminer le refroidissement" : "Finish Cooling") {
                    store.finishBake()
                }
                .buttonStyle(CrumbTonalButtonStyle(bg: palette.successSoft, fg: palette.success))
            }

            Divider().overlay(palette.divider)

            VStack(alignment: .leading, spacing: 6) {
                Text(store.strings.bakeNameLabel)
                    .font(.caption)
                    .foregroundStyle(palette.textMuted)
                TextField(store.strings.bakeNameHint, text: $nameInput)
                    .textFieldStyle(.plain)
                    .padding(.vertical, 10)
                    .padding(.horizontal, 12)
                    .background(palette.surfaceWarm, in: RoundedRectangle(cornerRadius: 8))
                    .onChange(of: nameInput) { _, newValue in
                        store.updateBakeName(newValue)
                    }
            }

            HStack(spacing: 10) {
                Button(store.strings.syncNowBtn) {
                    store.updateBakeName(nameInput)
                    Task { await store.syncActiveBake() }
                }
                .buttonStyle(CrumbTonalButtonStyle(bg: palette.accentSoft, fg: palette.accent))

                Button(store.strings.startNewBakeBtn) {
                    nameInput = ""
                    store.startNewBakeAfterCompletion()
                }
                .buttonStyle(CrumbTonalButtonStyle(bg: palette.accent, fg: palette.onAccent))
            }
        }
        .padding(16)
        .onAppear {
            nameInput = bake.name
        }
        .onChange(of: bake.id) { _, _ in
            nameInput = bake.name
        }
        .onChange(of: bake.serverUuid) { _, _ in
            nameInput = bake.name
        }
    }
}
