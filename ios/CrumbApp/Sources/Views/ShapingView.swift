import SwiftUI
import CrumbCore

struct ShapingView: View {
    @Bindable var store: AppStateStore
    let palette: CrumbPalette
    var onResetClick: (() -> Void)? = nil

    @State private var showInfoSheet = false

    private var bake: BakeSession { store.activeBake }
    private var ingredients: ScaledIngredients { bake.currentIngredients() }
    private var timings: ScaledTimings { bake.currentTimings(nowMs: store.nowMs) }

    var body: some View {
        let durationMs = timings.firstShapingDurationMs
        let elapsed = min(max(0, bake.currentStageElapsedMs(nowMs: store.nowMs)), durationMs)
        let remaining = max(0, durationMs - elapsed)
        let progress = durationMs > 0 ? min(1.0, max(0.0, Double(elapsed) / Double(durationMs))) : 0.0
        let baseStartTs = bake.effectiveStartTimestamp(nowMs: store.nowMs)
        let isDone = bake.status == .finished || bake.checkedIds.contains(BakeConstants.targetIdFirstShaping)

        let (pillBg, pillFg, statusText): (Color, Color, String) = {
            switch bake.status {
            case .idle: return (palette.surfaceWarm, palette.textMuted, store.strings.statusIdle)
            case .running: return (palette.accentSoft, palette.accent, store.strings.statusShapingRunning)
            case .paused: return (palette.surfaceWarm, palette.textMuted, store.strings.statusPaused)
            case .finished: return (palette.successSoft, palette.success, store.strings.statusShapingFinished)
            }
        }()

        let primaryBg = (bake.status == .paused || bake.status == .finished) ? palette.success : palette.accent
        let primaryFg = bake.status == .paused || bake.status == .finished ? Color.white : palette.onAccent
        let primaryLabel: String = {
            switch bake.status {
            case .idle: return store.strings.btnStart
            case .running: return store.strings.btnPause
            case .paused: return store.strings.btnResume
            case .finished: return store.strings.btnRestart
            }
        }()
        let primaryIcon: String = {
            switch bake.status {
            case .running: return "pause.fill"
            case .finished: return "checkmark"
            default: return "play.fill"
            }
        }()

        VStack(spacing: 12) {
            ZStack {
                Text(store.strings.firstShapingTitle)
                    .font(.title3.bold())
                    .foregroundStyle(palette.text)

                HStack {
                    Spacer()
                    Button {
                        showInfoSheet = true
                    } label: {
                        Image(systemName: "info.circle")
                            .font(.system(size: 19))
                            .foregroundStyle(palette.textMuted)
                            .frame(width: 34, height: 34)
                    }
                    .accessibilityLabel(store.strings.stageInfoDesc)
                }
            }

            HStack(spacing: 7) {
                Circle()
                    .fill(pillFg)
                    .frame(width: 8, height: 8)
                Text(statusText.uppercased())
                    .font(.system(size: 11, weight: .bold))
                    .foregroundStyle(pillFg)
            }
            .padding(.horizontal, 12)
            .padding(.vertical, 5)
            .background(pillBg, in: Capsule())

            Text(
                store.strings.perLoafWeightLabel(
                    loaves: ingredients.loafCount,
                    singleGrams: ingredients.singleLoafDoughWeightGrams,
                    totalGrams: ingredients.totalDoughWeightGrams,
                    isFr: store.state.lang == .fr
                )
            )
            .font(.subheadline.monospacedDigit().weight(.bold))
            .foregroundStyle(palette.accent)
            .multilineTextAlignment(.center)
            .padding(.horizontal, 14)
            .padding(.vertical, 7)
            .background(palette.accentSoft, in: RoundedRectangle(cornerRadius: 10))

            Text(bake.status == .finished ? "00:00" : TimeFormatting.formatMMSS(remaining))
                .font(.system(size: 56, weight: .heavy).monospacedDigit())
                .foregroundStyle(palette.text)
                .padding(.vertical, 4)

            GeometryReader { geo in
                ZStack(alignment: .leading) {
                    Capsule()
                        .fill(palette.surfaceWarm)
                    Capsule()
                        .fill(
                            bake.status == .finished
                                ? AnyShapeStyle(palette.success)
                                : AnyShapeStyle(
                                    LinearGradient(
                                        colors: [palette.accentLight, palette.accent],
                                        startPoint: .leading,
                                        endPoint: .trailing
                                    )
                                )
                        )
                        .frame(width: max(0, geo.size.width * progress))
                }
            }
            .frame(height: 12)

            HStack {
                Text("\(store.strings.elapsedLabel) \(TimeFormatting.formatMMSS(elapsed))")
                    .font(.caption.monospacedDigit())
                    .foregroundStyle(palette.textMuted)
                Spacer()
                Text(store.strings.firstShapingWaitLabel(timings.firstShapingMinutes))
                    .font(.caption.monospacedDigit())
                    .foregroundStyle(palette.textMuted)
            }

            Divider().overlay(palette.divider)

            HStack(spacing: 10) {
                Button {
                    if bake.status == .running {
                        store.pauseTimer()
                    } else if bake.status == .finished {
                        if let onResetClick {
                            onResetClick()
                        } else {
                            store.resetActiveBake()
                        }
                    } else {
                        store.startOrResumeTimer()
                    }
                } label: {
                    HStack(spacing: 6) {
                        Image(systemName: primaryIcon)
                            .font(.subheadline.weight(.bold))
                        Text(primaryLabel)
                            .font(.subheadline.weight(.bold))
                    }
                    .foregroundStyle(primaryFg)
                    .frame(maxWidth: .infinity)
                    .frame(height: 52)
                    .background(primaryBg, in: RoundedRectangle(cornerRadius: 12))
                }

                Button {
                    if let onResetClick {
                        onResetClick()
                    } else {
                        store.resetActiveBake()
                    }
                } label: {
                    HStack(spacing: 6) {
                        Image(systemName: "arrow.clockwise")
                            .font(.subheadline.weight(.semibold))
                        Text(store.strings.btnReset)
                            .font(.subheadline.weight(.semibold))
                    }
                    .foregroundStyle(palette.text)
                    .padding(.horizontal, 16)
                    .frame(height: 52)
                    .background(palette.surfaceWarm, in: RoundedRectangle(cornerRadius: 12))
                }
            }

            Button {
                store.proceedToColdProof()
            } label: {
                HStack(spacing: 8) {
                    Text(store.strings.proceedSecondShapingBtn)
                        .font(isDone ? .subheadline.weight(.bold) : .footnote.weight(.bold))
                    Image(systemName: "arrow.right")
                        .font(.footnote.weight(.bold))
                }
                .foregroundStyle(isDone ? .white : palette.accent)
                .frame(maxWidth: .infinity)
                .frame(height: isDone ? 52 : 44)
                .background(
                    isDone ? palette.success : palette.accentSoft,
                    in: RoundedRectangle(cornerRadius: 12)
                )
            }
        }
        .padding(.horizontal, 4)
        .padding(.vertical, 14)
        .sheet(isPresented: $showInfoSheet) {
            ShapingInfoSheet(
                store: store,
                palette: palette,
                durationMinutes: timings.firstShapingMinutes,
                finishClock: TimeFormatting.formatClock(baseStartTs + durationMs)
            )
        }
    }
}

private struct ShapingInfoSheet: View {
    @Bindable var store: AppStateStore
    let palette: CrumbPalette
    let durationMinutes: Int
    let finishClock: String
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    Text(
                        store.activeBake.status == .finished
                            ? store.strings.firstShapingDoneSub
                            : store.strings.firstShapingDesc(durationMinutes)
                    )
                    .font(.body)
                    .foregroundStyle(palette.text)

                    Divider().overlay(palette.divider)

                    Text("\(store.strings.expectedFinishRestLabel): \(finishClock)")
                        .font(.subheadline.monospacedDigit().weight(.bold))
                        .foregroundStyle(palette.accent)

                    Text(store.strings.expectedFinishRestSub(durationMinutes))
                        .font(.footnote)
                        .foregroundStyle(palette.textMuted)
                }
                .padding(16)
            }
            .background(palette.background.ignoresSafeArea())
            .navigationTitle(store.strings.firstShapingTitle)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button(store.strings.closeBtn) {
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
