import SwiftUI
import CrumbCore

struct TimerView: View {
    @Bindable var store: AppStateStore
    let palette: CrumbPalette

    private var bake: BakeSession { store.activeBake }
    private var nowMs: Int64 { store.nowMs }

    var body: some View {
        ScrollView {
            LazyVStack(alignment: .leading, spacing: 0) {
                bakeSwitcherBar
                Divider().overlay(palette.divider)

                stageProgressBar
                Divider().overlay(palette.divider)

                activeStageContent

                if !store.familyBakes.isEmpty {
                    Divider().overlay(palette.divider)
                    familyActiveBakesSection
                }
            }
            .padding(.bottom, 24)
        }
        .background(palette.background)
    }

    private var bakeSwitcherBar: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                ForEach(store.state.bakes) { b in
                    let selected = b.id == bake.id
                    Button {
                        store.selectBake(b.id)
                    } label: {
                        Text(b.displayName(store.state.lang))
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(selected ? palette.onAccent : palette.text)
                            .padding(.horizontal, 12)
                            .padding(.vertical, 7)
                            .background(selected ? palette.accent : palette.surfaceWarm, in: Capsule())
                    }
                }
                if store.state.bakes.count < BakeSession.maxConcurrentBakes {
                    Button {
                        store.addNewBake()
                    } label: {
                        Label(store.state.lang == .fr ? "Nouveau" : "New", systemImage: "plus")
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(palette.accent)
                            .padding(.horizontal, 12)
                            .padding(.vertical, 7)
                            .background(palette.accentSoft, in: Capsule())
                    }
                }
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 10)
        }
    }

    private var stageProgressBar: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 14) {
                ForEach(BakeStage.allCases, id: \.self) { stage in
                    let isCurrent = stage == bake.bakeStage
                    VStack(spacing: 4) {
                        Text(store.strings.stageLabel(stage))
                            .font(.caption.weight(isCurrent ? .bold : .regular))
                            .foregroundStyle(isCurrent ? palette.accent : palette.textMuted)
                        Rectangle()
                            .fill(isCurrent ? palette.accent : Color.clear)
                            .frame(height: 2)
                    }
                }
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 8)
        }
    }

    @ViewBuilder
    private var activeStageContent: some View {
        switch bake.bakeStage {
        case .preparation:
            preparationView
        case .bulkFermentation:
            bulkFermentationView
        case .firstShaping:
            ShapingView(store: store, palette: palette)
        case .coldProof:
            ColdProofView(store: store, palette: palette)
        case .baking:
            OvenBakingView(store: store, palette: palette)
        case .completed:
            CompletedView(store: store, palette: palette)
        }
    }

    private var preparationView: some View {
        let ing = bake.currentIngredients()
        let elapsed = bake.currentStageElapsedMs(nowMs: nowMs)
        let duration = BakeConstants.autolyseDurationMs
        let remaining = max(0, duration - elapsed)

        return VStack(alignment: .leading, spacing: 14) {
            Text(store.state.lang == .fr ? "Mise en pâte & Autolyse" : "Mixing & Autolyse")
                .font(.title3.bold())
                .foregroundStyle(palette.text)

            Text("\(bake.flourGrams)g • \(ing.loafCount) loaf/loaves • ~\(ing.totalDoughWeightGrams)g")
                .font(.subheadline)
                .foregroundStyle(palette.textMuted)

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
                Button(store.state.lang == .fr ? "Passer au pointage" : "Continue to Bulk") {
                    store.proceedToBulk()
                }
                .buttonStyle(CrumbTonalButtonStyle(bg: palette.successSoft, fg: palette.success))
            }
        }
        .padding(16)
    }

    private var bulkFermentationView: some View {
        let proj = bake.dynamicBulkProjection(nowMs: nowMs)
        let timings = bake.currentTimings(nowMs: nowMs)
        let elapsed = bake.currentStageElapsedMs(nowMs: nowMs)
        let total = timings.bulkDurationMs
        let remaining = max(0, total - elapsed)
        let progress = total > 0 ? min(1.0, Double(elapsed) / Double(total)) : 0.0
        let steps = proj.steps

        return VStack(alignment: .leading, spacing: 0) {
            VStack(alignment: .leading, spacing: 12) {
                HStack {
                    Text(store.state.lang == .fr ? "Pointage dynamique" : "Dynamic Bulk Fermentation")
                        .font(.title3.bold())
                        .foregroundStyle(palette.text)
                    Spacer()
                    Text(ScalingCalculator.formatDurationCompact(timings.bulkMinutes))
                        .font(.subheadline.bold())
                        .foregroundStyle(palette.accent)
                }

                ProgressView(value: progress)
                    .tint(palette.accent)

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

                // Live bulk room temperature controls (R2)
                HStack(spacing: 8) {
                    Text(String(format: "%.1f°C", bake.ambientTempC))
                        .font(.subheadline.monospacedDigit().bold())
                        .foregroundStyle(palette.text)
                    Button("-1°") { store.adjustAmbientTemp(delta: -1.0) }
                        .padding(.horizontal, 10)
                        .padding(.vertical, 5)
                        .background(palette.surfaceWarm, in: Capsule())
                    Button("+1°") { store.adjustAmbientTemp(delta: 1.0) }
                        .padding(.horizontal, 10)
                        .padding(.vertical, 5)
                        .background(palette.surfaceWarm, in: Capsule())
                    Spacer()
                    if !bake.forecastPoints.isEmpty {
                        Label(
                            store.state.lang == .fr ? "Météo active" : "Forecast active",
                            systemImage: "cloud.sun"
                        )
                        .font(.caption)
                        .foregroundStyle(palette.info)
                    }
                    Button {
                        Task { await store.detectAmbientTemperature() }
                    } label: {
                        Image(systemName: "location.circle")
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

                    Button(store.state.lang == .fr ? "Passer au façonnage" : "Proceed to Shaping") {
                        store.proceedToFirstShaping()
                    }
                    .buttonStyle(CrumbTonalButtonStyle(bg: palette.successSoft, fg: palette.success))
                }
            }
            .padding(16)

            Divider().overlay(palette.divider)

            VStack(alignment: .leading, spacing: 8) {
                Text(store.state.lang == .fr ? "Programme de rabats" : "Stretch & Fold Schedule")
                    .font(.headline)
                    .foregroundStyle(palette.text)

                ForEach(steps) { step in
                    let isDone = bake.checkedIds.contains(step.id)
                    Button {
                        store.toggleBulkStep(step.id)
                    } label: {
                        HStack {
                            Image(systemName: isDone ? "checkmark.circle.fill" : "circle")
                                .foregroundStyle(isDone ? palette.success : palette.textMuted)
                            Text(step.name(store.state.lang))
                                .font(.subheadline)
                                .foregroundStyle(isDone ? palette.textMuted : palette.text)
                            Spacer()
                            Text(step.offsetLabel)
                                .font(.caption.monospacedDigit())
                                .foregroundStyle(palette.accent)
                        }
                        .padding(.vertical, 6)
                    }
                    if step.id != steps.last?.id {
                        Divider().overlay(palette.divider)
                    }
                }
            }
            .padding(16)
        }
    }

    private var familyActiveBakesSection: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack {
                Text(store.strings.familyActiveBakesTitle)
                    .font(.headline)
                    .foregroundStyle(palette.text)
                Spacer()
                Button {
                    Task { await store.refreshFamilyBakes() }
                } label: {
                    Image(systemName: "arrow.clockwise")
                        .foregroundStyle(palette.accent)
                }
            }

            ForEach(store.familyBakes) { fb in
                VStack(alignment: .leading, spacing: 6) {
                    HStack {
                        Text(fb.breadCooked)
                            .font(.subheadline.weight(.semibold))
                            .foregroundStyle(palette.text)
                        Spacer()
                        Text("v\(fb.version) • \(fb.bakeStage)")
                            .font(.caption)
                            .foregroundStyle(palette.accent)
                    }
                    if !fb.lastUpdatedByName.isEmpty {
                        Text("\(store.state.lang == .fr ? "Mis à jour par" : "Updated by"): \(fb.lastUpdatedByName)")
                            .font(.caption)
                            .foregroundStyle(palette.textMuted)
                    }
                    if fb.bakeStage == BakeStage.bulkFermentation.code {
                        let nextFold = (1...BakeConstants.bulkFoldCount).first { !fb.checkedSteps.contains($0) }
                        if let foldId = nextFold {
                            Button(store.state.lang == .fr ? "Valider Rabat \(foldId)" : "Complete Fold \(foldId)") {
                                Task {
                                    await store.sendFamilyAction(
                                        bake: fb,
                                        request: FamilyActionRequest(
                                            action: "toggle_fold",
                                            expectedVersion: fb.version,
                                            stepId: foldId,
                                            checked: true
                                        )
                                    )
                                }
                            }
                            .buttonStyle(CrumbTonalButtonStyle(bg: palette.accentSoft, fg: palette.accent))
                        }
                    } else if fb.bakeStage == BakeStage.baking.code {
                        HStack(spacing: 8) {
                            let cmd = fb.timerStatus == TimerStatus.running.code ? "pause" : "start"
                            Button(fb.timerStatus == TimerStatus.running.code ? store.strings.btnPause : store.strings.btnStart) {
                                Task {
                                    await store.sendFamilyAction(
                                        bake: fb,
                                        request: FamilyActionRequest(
                                            action: "timer_control",
                                            expectedVersion: fb.version,
                                            command: cmd
                                        )
                                    )
                                }
                            }
                            .buttonStyle(CrumbTonalButtonStyle(bg: palette.accentSoft, fg: palette.accent))
                        }
                    }
                }
                .padding(.vertical, 6)
                if fb.bakeUuid != store.familyBakes.last?.bakeUuid {
                    Divider().overlay(palette.divider)
                }
            }
        }
        .padding(16)
    }
}

struct CrumbTonalButtonStyle: ButtonStyle {
    let bg: Color
    let fg: Color

    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(.subheadline.weight(.semibold))
            .foregroundStyle(fg)
            .frame(maxWidth: .infinity)
            .padding(.vertical, 11)
            .padding(.horizontal, 12)
            .background(bg.opacity(configuration.isPressed ? 0.75 : 1.0), in: RoundedRectangle(cornerRadius: 10))
    }
}
