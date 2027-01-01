import SwiftUI
import CrumbCore

struct FamilyActiveBakesView: View {
    @Bindable var store: AppStateStore
    let palette: CrumbPalette

    init(store: AppStateStore, palette: CrumbPalette) {
        self.store = store
        self.palette = palette
    }

    private var activeBakes: [PersistedBakeRecord] {
        store.familyBakes.filter { rec in
            let stage = BakeStage.fromCode(rec.bakeStage)
            let status = TimerStatus.fromCode(rec.timerStatus)
            return !(stage == .completed && status == .finished)
        }
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack {
                Text(store.strings.familyActiveBakesTitle)
                    .font(.subheadline.weight(.bold))
                    .foregroundStyle(palette.text)
                Spacer()
                Button {
                    Task { await store.refreshFamilyBakes() }
                } label: {
                    Image(systemName: "arrow.clockwise")
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(palette.accent)
                        .frame(width: 28, height: 28)
                        .contentShape(Rectangle())
                }
                .accessibilityLabel(store.strings.statsRefreshDesc)
            }

            if store.isLoadingFamilyBakes && store.familyBakes.isEmpty {
                HStack(spacing: 8) {
                    ProgressView()
                        .tint(palette.accent)
                        .scaleEffect(0.85)
                    Text(store.strings.statsLoading)
                        .font(.caption)
                        .foregroundStyle(palette.textMuted)
                }
            } else if let err = store.familyBakesError, store.familyBakes.isEmpty {
                Text(err)
                    .font(.caption)
                    .foregroundStyle(palette.alert)
            } else if activeBakes.isEmpty {
                Text(store.strings.familyNoActiveBakes)
                    .font(.caption)
                    .foregroundStyle(palette.textMuted)
            } else {
                ForEach(Array(activeBakes.enumerated()), id: \.element.bakeUuid) { idx, rec in
                    familyBakeRow(rec)
                    if idx < activeBakes.count - 1 {
                        Divider().overlay(palette.divider)
                    }
                }
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }

    @ViewBuilder
    private func familyBakeRow(_ rec: PersistedBakeRecord) -> some View {
        let stage = BakeStage.fromCode(rec.bakeStage)
        let status = TimerStatus.fromCode(rec.timerStatus)
        let stageLabel = store.strings.stageLabel(stage)
        let liveTimeText = liveTimerText(rec: rec, stage: stage, status: status)

        VStack(alignment: .leading, spacing: 8) {
            HStack(alignment: .center, spacing: 10) {
                VStack(alignment: .leading, spacing: 2) {
                    Text(rec.breadCooked)
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(palette.text)
                        .lineLimit(1)
                    Text("\(stageLabel) • \(rec.flourGrams)g • \(rec.loafCount)× • \(liveTimeText)")
                        .font(.caption.monospacedDigit())
                        .foregroundStyle(palette.accent)
                    if !rec.lastUpdatedByName.isEmpty {
                        Text(store.strings.familyUpdatedBy(rec.lastUpdatedByName))
                            .font(.caption)
                            .foregroundStyle(palette.textMuted)
                    }
                }
                Spacer()
                Text("v\(rec.version)")
                    .font(.caption2.weight(.bold).monospacedDigit())
                    .foregroundStyle(palette.textMuted)
                    .padding(.horizontal, 8)
                    .padding(.vertical, 3)
                    .background(palette.surfaceWarm, in: Capsule())
            }

            FamilyActionFlowLayout(spacing: 6) {
                if stage != .coldProof {
                    if let cmd = timerCommand(for: status) {
                        Button {
                            sendAction(
                                bake: rec,
                                request: FamilyActionRequest(
                                    action: "timer_control",
                                    expectedVersion: rec.version,
                                    command: cmd
                                )
                            )
                        } label: {
                            HStack(spacing: 4) {
                                Image(systemName: cmd == "pause" ? "pause.fill" : "play.fill")
                                    .font(.caption2)
                                Text(timerCommandLabel(cmd))
                                    .font(.caption.weight(.bold))
                            }
                            .foregroundStyle(palette.accent)
                            .padding(.horizontal, 10)
                            .frame(height: 32)
                            .background(palette.accentSoft, in: RoundedRectangle(cornerRadius: 8))
                        }
                        .disabled(store.familyActionBusy)
                    }
                } else if rec.fridgeStartMs == nil {
                    Button {
                        sendAction(
                            bake: rec,
                            request: FamilyActionRequest(
                                action: "timer_control",
                                expectedVersion: rec.version,
                                command: "start"
                            )
                        )
                    } label: {
                        Text(store.strings.putInFridgeBtn)
                            .font(.caption.weight(.bold))
                            .foregroundStyle(palette.accent)
                            .padding(.horizontal, 10)
                            .frame(height: 32)
                            .background(palette.accentSoft, in: RoundedRectangle(cornerRadius: 8))
                    }
                    .disabled(store.familyActionBusy)
                }

                if stage == .bulkFermentation {
                    ForEach(1...BakeConstants.bulkFoldCount, id: \.self) { stepId in
                        let checked = rec.checkedSteps.contains(stepId)
                        Button {
                            sendAction(
                                bake: rec,
                                request: FamilyActionRequest(
                                    action: "toggle_fold",
                                    expectedVersion: rec.version,
                                    stepId: stepId,
                                    checked: !checked
                                )
                            )
                        } label: {
                            Text("F\(stepId)")
                                .font(.caption2.weight(.bold))
                                .foregroundStyle(checked ? palette.success : palette.text)
                                .padding(.horizontal, 8)
                                .frame(height: 30)
                                .background(
                                    checked ? palette.successSoft : palette.surfaceWarm,
                                    in: RoundedRectangle(cornerRadius: 8)
                                )
                        }
                        .disabled(store.familyActionBusy)
                    }
                }

                if stage == .coldProof && rec.loafCount > 1 {
                    Button {
                        sendAction(
                            bake: rec,
                            request: FamilyActionRequest(
                                action: "split_loaf",
                                expectedVersion: rec.version
                            )
                        )
                    } label: {
                        Text(store.strings.bakeOneLoafLabel(remaining: rec.loafCount - 1))
                            .font(.caption2.weight(.bold))
                            .foregroundStyle(palette.text)
                            .padding(.horizontal, 10)
                            .frame(height: 32)
                            .background(palette.surfaceWarm, in: RoundedRectangle(cornerRadius: 8))
                    }
                    .disabled(store.familyActionBusy)
                }

                if stage == .baking {
                    let activePhase = OvenPhase.fromCode(rec.ovenPhase)
                    ForEach([-1, 1], id: \.self) { delta in
                        Button {
                            sendAction(
                                bake: rec,
                                request: FamilyActionRequest(
                                    action: "adjust_oven_phase",
                                    expectedVersion: rec.version,
                                    phase: activePhase.code,
                                    deltaMinutes: delta
                                )
                            )
                        } label: {
                            Text(delta > 0 ? "+1m" : "-1m")
                                .font(.caption2.weight(.bold))
                                .foregroundStyle(palette.text)
                                .padding(.horizontal, 8)
                                .frame(height: 30)
                                .background(palette.surfaceWarm, in: RoundedRectangle(cornerRadius: 8))
                        }
                        .disabled(store.familyActionBusy)
                    }
                }

                if let nextStage = nextStage(after: stage) {
                    Button {
                        sendAction(
                            bake: rec,
                            request: FamilyActionRequest(
                                action: "advance_stage",
                                expectedVersion: rec.version,
                                targetStage: nextStage.code
                            )
                        )
                    } label: {
                        Text(advanceStageLabel(from: stage))
                            .font(.caption2.weight(.bold))
                            .foregroundStyle(palette.text)
                            .padding(.horizontal, 10)
                            .frame(height: 32)
                            .background(palette.surfaceWarm, in: RoundedRectangle(cornerRadius: 8))
                    }
                    .disabled(store.familyActionBusy)
                }
            }
        }
        .padding(.vertical, 6)
    }

    private func sendAction(bake: PersistedBakeRecord, request: FamilyActionRequest) {
        Task {
            await store.sendFamilyAction(bake: bake, request: request)
        }
    }

    private func liveTimerText(rec: PersistedBakeRecord, stage: BakeStage, status: TimerStatus) -> String {
        switch stage {
        case .coldProof:
            if let start = rec.fridgeStartMs ?? rec.stageStartMs, status == .running {
                return TimeFormatting.formatHMS(max(0, store.nowMs - start))
            }
            return store.strings.secondShapingTitle
        default:
            switch status {
            case .running:
                if let start = rec.stageStartMs {
                    return TimeFormatting.formatHMS(max(0, store.nowMs - start))
                }
                return store.strings.statusRunning
            case .paused:
                return "\(store.strings.statusPaused) (\(TimeFormatting.formatHMS(rec.pausedElapsedMs)))"
            case .finished:
                return store.strings.badgeDone
            case .idle:
                return store.strings.statusIdle
            }
        }
    }

    private func timerCommand(for status: TimerStatus) -> String? {
        switch status {
        case .idle: return "start"
        case .running: return "pause"
        case .paused: return "resume"
        case .finished: return nil
        }
    }

    private func timerCommandLabel(_ cmd: String) -> String {
        switch cmd {
        case "start": return store.strings.btnStart
        case "pause": return store.strings.btnPause
        default: return store.strings.btnResume
        }
    }

    private func nextStage(after stage: BakeStage) -> BakeStage? {
        switch stage {
        case .preparation: return .bulkFermentation
        case .bulkFermentation: return .firstShaping
        case .firstShaping: return .coldProof
        case .coldProof: return .baking
        case .baking: return .completed
        case .completed: return nil
        }
    }

    private func advanceStageLabel(from stage: BakeStage) -> String {
        switch stage {
        case .preparation: return store.strings.proceedToBulkBtn
        case .bulkFermentation: return store.strings.proceedFirstShapingBtn
        case .firstShaping: return store.strings.proceedSecondShapingBtn
        case .coldProof: return store.strings.startBakingBtn
        case .baking: return store.strings.moveToCoolingBtn
        case .completed: return ""
        }
    }
}

private struct FamilyActionFlowLayout: Layout {
    var spacing: CGFloat = 6

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        let maxWidth = proposal.width ?? 320
        var x: CGFloat = 0
        var y: CGFloat = 0
        var rowHeight: CGFloat = 0

        for subview in subviews {
            let size = subview.sizeThatFits(.unspecified)
            if x > 0 && x + size.width > maxWidth {
                x = 0
                y += rowHeight + spacing
                rowHeight = 0
            }
            x += size.width + spacing
            rowHeight = max(rowHeight, size.height)
        }
        return CGSize(width: maxWidth, height: y + rowHeight)
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        var x = bounds.minX
        var y = bounds.minY
        var rowHeight: CGFloat = 0

        for subview in subviews {
            let size = subview.sizeThatFits(.unspecified)
            if x > bounds.minX && x + size.width > bounds.maxX {
                x = bounds.minX
                y += rowHeight + spacing
                rowHeight = 0
            }
            subview.place(at: CGPoint(x: x, y: y), proposal: ProposedViewSize(size))
            x += size.width + spacing
            rowHeight = max(rowHeight, size.height)
        }
    }
}
