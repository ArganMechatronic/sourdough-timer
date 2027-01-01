import SwiftUI
import CrumbCore

struct OvenBakingView: View {
    @Bindable var store: AppStateStore
    let palette: CrumbPalette
    var onResetClick: (() -> Void)? = nil

    @State private var selectedIdlePhase: OvenPhase = .closed
    @State private var showInfoSheet = false
    @State private var showScoringSheet = false
    @State private var showPauseConfirmAlert = false

    private var bake: BakeSession { store.activeBake }
    private var ingredients: ScaledIngredients { bake.currentIngredients() }
    private var timings: ScaledTimings { bake.currentTimings(nowMs: store.nowMs) }

    var body: some View {
        let durationMs = timings.totalBakingDurationMs
        let elapsed = min(max(0, bake.currentStageElapsedMs(nowMs: store.nowMs)), durationMs)
        let activePhase = bake.currentOvenPhase(nowMs: store.nowMs)
        let phase: OvenPhase = (bake.status == .idle) ? selectedIdlePhase : activePhase
        let phaseMin = timings.ovenDurationMinutes(phase)
        let phaseTemp = timings.ovenTempC(phase)
        let phaseStartOffsetMs = timings.ovenPhaseStartOffsetMs(phase)
        let phaseEndOffsetMs = timings.ovenPhaseEndOffsetMs(phase)
        let phaseRemainingMs: Int64 = (bake.status == .idle)
            ? timings.ovenDurationMs(phase)
            : max(0, phaseEndOffsetMs - elapsed)
        let totalRemainingBakeMs = max(0, durationMs - elapsed)
        let overtimeMs = bake.ovenOvertimeMs(nowMs: store.nowMs)
        let isFinished = bake.status == .finished
        let progress = isFinished ? 1.0 : (durationMs > 0 ? min(1.0, max(0.0, Double(elapsed) / Double(durationMs))) : 0.0)
        let baseStartTs = bake.effectiveStartTimestamp(nowMs: store.nowMs)

        let canDecreasePhaseMin: Bool = {
            if bake.status == .idle {
                return phaseMin > ScalingCalculator.minOvenPhaseMinutes
            } else {
                let elapsedInPhase = max(0, elapsed - phaseStartOffsetMs)
                let minAllowed = max(ScalingCalculator.minOvenPhaseMinutes, Int(elapsedInPhase / 60_000) + 1)
                return phaseMin > minAllowed
            }
        }()
        let canIncreasePhaseMin = phaseMin < ScalingCalculator.maxOvenPhaseMinutes

        let phaseTitle: String = {
            switch phase {
            case .closed: return store.strings.ovenClosedLabel
            case .open: return store.strings.ovenOpenLabel
            case .upsideDown: return store.strings.ovenUpsideDownLabel
            }
        }()

        let (pillBg, pillFg, statusText): (Color, Color, String) = {
            switch bake.status {
            case .idle: return (palette.surfaceWarm, palette.textMuted, store.strings.statusIdle)
            case .running: return (palette.accentSoft, palette.accent, store.strings.statusBakingRunning)
            case .paused: return (palette.alertSoft, palette.alert, store.strings.statusOvenPaused)
            case .finished: return (palette.alertSoft, palette.alert, store.strings.ovenOvertimeBannerTitle)
            }
        }()

        let primaryBg = bake.status == .paused ? palette.success : palette.accent
        let primaryFg = bake.status == .paused ? Color.white : palette.onAccent
        let primaryLabel: String = {
            switch bake.status {
            case .idle: return store.strings.btnStart
            case .running: return store.strings.btnPause
            case .paused: return store.strings.btnResume
            case .finished: return store.strings.btnRestart
            }
        }()

        VStack(spacing: 12) {
            ZStack {
                Text(store.strings.ovenTitle)
                    .font(.headline)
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

            if store.state.muted {
                HStack(spacing: 10) {
                    Image(systemName: "speaker.slash.fill")
                        .font(.subheadline)
                        .foregroundStyle(palette.alert)

                    Text(store.strings.ovenMutedWarning)
                        .font(.caption)
                        .foregroundStyle(palette.text)
                        .frame(maxWidth: .infinity, alignment: .leading)

                    Button {
                        store.setMuted(false)
                    } label: {
                        Text(store.strings.unmuteBtn)
                            .font(.caption.weight(.bold))
                            .foregroundStyle(palette.alert)
                            .padding(.horizontal, 8)
                            .padding(.vertical, 4)
                    }
                }
                .padding(.horizontal, 12)
                .padding(.vertical, 10)
                .background(palette.alertSoft, in: RoundedRectangle(cornerRadius: 12))
            }

            // 3 Phase Chips
            let phaseChips: [(OvenPhase, String, Int)] = [
                (.closed, store.strings.ovenPhaseClosedChip, timings.closedOvenMinutes),
                (.open, store.strings.ovenPhaseOpenChip, timings.openOvenMinutes),
                (.upsideDown, store.strings.ovenPhaseUpsideDownChip, timings.upsideDownMinutes)
            ]
            let activeIdx = phaseChips.firstIndex(where: { $0.0 == activePhase }) ?? 0

            HStack(spacing: 6) {
                ForEach(Array(phaseChips.enumerated()), id: \.element.0) { idx, item in
                    let (p, label, mins) = item
                    let isDone = (bake.status != .idle && idx < activeIdx) || isFinished
                    let isCurrent = p == phase && !isFinished
                    let bg = isDone ? palette.successSoft : (isCurrent ? palette.accentSoft : palette.surfaceWarm)
                    let fg = isDone ? palette.success : (isCurrent ? palette.accent : palette.textMuted)

                    Button {
                        if bake.status == .idle {
                            selectedIdlePhase = p
                        }
                    } label: {
                        VStack(spacing: 2) {
                            Text(label)
                                .font(.system(size: 11, weight: .bold))
                                .foregroundStyle(fg)
                                .lineLimit(1)
                            Text("\(mins)m • \(timings.ovenTempC(p))°C")
                                .font(.system(size: 11, weight: .semibold).monospacedDigit())
                                .foregroundStyle(fg)
                        }
                        .frame(maxWidth: .infinity)
                        .padding(.horizontal, 6)
                        .padding(.vertical, 8)
                        .background(bg, in: RoundedRectangle(cornerRadius: 10))
                    }
                    .disabled(bake.status != .idle)
                }
            }

            HStack(spacing: 7) {
                Circle()
                    .fill(pillFg)
                    .frame(width: 8, height: 8)
                Text(
                    isFinished
                        ? statusText.uppercased()
                        : "\(phaseTitle) • \(phaseTemp)°C • \(statusText.uppercased())"
                )
                .font(.system(size: 11, weight: .bold))
                .foregroundStyle(pillFg)
            }
            .padding(.horizontal, 12)
            .padding(.vertical, 5)
            .background(pillBg, in: Capsule())

            Text(
                isFinished
                    ? "+\(TimeFormatting.formatMMSS(overtimeMs))"
                    : TimeFormatting.formatMMSS(phaseRemainingMs)
            )
            .font(.system(size: 56, weight: .heavy).monospacedDigit())
            .foregroundStyle(isFinished ? palette.alert : palette.text)

            if !isFinished {
                HStack(spacing: 10) {
                    Button {
                        store.adjustOvenPhase(phase, deltaMin: -1)
                    } label: {
                        Text("-1 min")
                            .font(.caption.weight(.bold))
                            .foregroundStyle(canDecreasePhaseMin ? palette.text : palette.textMuted)
                            .padding(.horizontal, 14)
                            .frame(height: 34)
                            .background(palette.surfaceWarm, in: RoundedRectangle(cornerRadius: 10))
                    }
                    .disabled(!canDecreasePhaseMin)

                    Button {
                        store.adjustOvenPhase(phase, deltaMin: 1)
                    } label: {
                        Text("+1 min")
                            .font(.caption.weight(.bold))
                            .foregroundStyle(canIncreasePhaseMin ? palette.text : palette.textMuted)
                            .padding(.horizontal, 14)
                            .frame(height: 34)
                            .background(palette.surfaceWarm, in: RoundedRectangle(cornerRadius: 10))
                    }
                    .disabled(!canIncreasePhaseMin)
                }
            } else {
                HStack(spacing: 10) {
                    Image(systemName: "exclamationmark.triangle.fill")
                        .font(.subheadline)
                        .foregroundStyle(palette.alert)
                    Text(store.strings.ovenOvertimeBannerSub(BakeConstants.ovenOvertimeMinutes))
                        .font(.caption)
                        .foregroundStyle(palette.text)
                    Spacer(minimumLength: 0)
                }
                .padding(.horizontal, 12)
                .padding(.vertical, 10)
                .background(palette.alertSoft, in: RoundedRectangle(cornerRadius: 12))
            }

            GeometryReader { geo in
                ZStack(alignment: .leading) {
                    Capsule()
                        .fill(palette.surfaceWarm)
                    Capsule()
                        .fill(
                            isFinished
                                ? AnyShapeStyle(palette.alert)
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
                Text("\(store.strings.remainingLabel) (\(timings.totalBakingMinutes)m) \(TimeFormatting.formatMMSS(totalRemainingBakeMs))")
                    .font(.caption.monospacedDigit())
                    .foregroundStyle(palette.textMuted)
            }

            Divider().overlay(palette.divider)

            if isFinished {
                Button {
                    store.moveToCooling()
                } label: {
                    HStack(spacing: 8) {
                        Image(systemName: "checkmark")
                            .font(.subheadline.weight(.bold))
                        Text(store.strings.moveToCoolingRackBtn)
                            .font(.subheadline.weight(.bold))
                    }
                    .foregroundStyle(.white)
                    .frame(maxWidth: .infinity)
                    .frame(height: 54)
                    .background(palette.success, in: RoundedRectangle(cornerRadius: 12))
                }
            } else if bake.status == .running {
                HStack {
                    Button {
                        showPauseConfirmAlert = true
                    } label: {
                        HStack(spacing: 4) {
                            Image(systemName: "pause.fill")
                                .font(.caption)
                            Text(store.strings.btnPause)
                                .font(.footnote.weight(.medium))
                        }
                        .foregroundStyle(palette.textMuted)
                    }

                    Spacer()

                    Button {
                        if let onResetClick {
                            onResetClick()
                        } else {
                            store.resetActiveBake()
                        }
                    } label: {
                        HStack(spacing: 4) {
                            Image(systemName: "arrow.clockwise")
                                .font(.caption)
                            Text(store.strings.btnReset)
                                .font(.footnote.weight(.medium))
                        }
                        .foregroundStyle(palette.textMuted)
                    }
                }
                .padding(.top, 2)
            } else {
                HStack(spacing: 10) {
                    Button {
                        store.startOrResumeTimer()
                    } label: {
                        HStack(spacing: 6) {
                            Image(systemName: "play.fill")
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

                if bake.status == .idle {
                    Button {
                        showScoringSheet = true
                    } label: {
                        HStack(spacing: 6) {
                            Image(systemName: "scissors")
                                .font(.footnote.weight(.semibold))
                            Text(store.strings.scoringGuideBtn)
                                .font(.footnote.weight(.semibold))
                        }
                        .foregroundStyle(palette.accent)
                        .padding(.horizontal, 12)
                        .padding(.vertical, 6)
                    }
                }
            }
        }
        .padding(.horizontal, 4)
        .padding(.vertical, 14)
        .sheet(isPresented: $showInfoSheet) {
            OvenInfoSheet(
                store: store,
                palette: palette,
                timings: timings,
                loafCount: ingredients.loafCount,
                singleLoafGrams: ingredients.singleLoafDoughWeightGrams,
                finishClock: TimeFormatting.formatClock(baseStartTs + durationMs),
                totalRemainingBakeMs: totalRemainingBakeMs,
                onOpenScoring: {
                    showInfoSheet = false
                    DispatchQueue.main.asyncAfter(deadline: .now() + 0.15) {
                        showScoringSheet = true
                    }
                }
            )
        }
        .sheet(isPresented: $showScoringSheet) {
            ScoringGuideView(strings: store.strings, palette: palette)
        }
        .alert(store.strings.ovenPauseConfirmTitle, isPresented: $showPauseConfirmAlert) {
            Button(store.strings.ovenKeepRunningBtn, role: .cancel) {}
            Button(store.strings.btnPause, role: .destructive) {
                store.pauseTimer()
            }
        } message: {
            Text(store.strings.ovenPauseConfirmDesc)
        }
    }
}

private struct OvenInfoSheet: View {
    @Bindable var store: AppStateStore
    let palette: CrumbPalette
    let timings: ScaledTimings
    let loafCount: Int
    let singleLoafGrams: Int
    let finishClock: String
    let totalRemainingBakeMs: Int64
    let onOpenScoring: () -> Void
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 10) {
                    Text(store.strings.ovenPhaseClosedDesc(minutes: timings.closedOvenMinutes, tempC: timings.closedOvenTempC))
                        .font(.footnote)
                        .foregroundStyle(palette.text)

                    Text(store.strings.ovenPhaseOpenDesc(minutes: timings.openOvenMinutes, tempC: timings.openOvenTempC))
                        .font(.footnote)
                        .foregroundStyle(palette.text)

                    Text(store.strings.ovenPhaseUpsideDownDesc(minutes: timings.upsideDownMinutes, tempC: timings.upsideDownTempC))
                        .font(.footnote)
                        .foregroundStyle(palette.text)

                    Text(store.strings.ovenAutoChainNote)
                        .font(.footnote)
                        .foregroundStyle(palette.textMuted)

                    if loafCount > 1 {
                        Text(store.strings.bakingMultiLoafNote(loaves: loafCount, singleGrams: singleLoafGrams))
                            .font(.footnote)
                            .foregroundStyle(palette.infoText)
                    }

                    Divider().overlay(palette.divider)

                    Text("\(store.strings.expectedFinishOvenLabel): \(finishClock)")
                        .font(.subheadline.monospacedDigit().weight(.bold))
                        .foregroundStyle(palette.accent)

                    Text(store.strings.expectedFinishOvenSub(TimeFormatting.formatMMSS(totalRemainingBakeMs)))
                        .font(.footnote)
                        .foregroundStyle(palette.textMuted)

                    Button(action: onOpenScoring) {
                        HStack(spacing: 6) {
                            Image(systemName: "scissors")
                                .font(.footnote.weight(.bold))
                            Text(store.strings.scoringGuideTitle)
                                .font(.subheadline.weight(.bold))
                        }
                        .foregroundStyle(palette.accent)
                        .padding(.vertical, 6)
                    }
                }
                .padding(16)
            }
            .background(palette.background.ignoresSafeArea())
            .navigationTitle(store.strings.ovenTitle)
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
        .presentationDetents([.medium, .large])
    }
}
