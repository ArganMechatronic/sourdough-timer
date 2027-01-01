import SwiftUI
import CrumbCore

struct TimerView: View {
    @Bindable var store: AppStateStore
    let palette: CrumbPalette
    var onRequestReset: (() -> Void)? = nil
    var onRequestRemoveBake: ((BakeSession) -> Void)? = nil

    @State private var viewedStage: BakeStage = .preparation
    @State private var showBulkInfoSheet = false

    private var bake: BakeSession { store.activeBake }
    private var nowMs: Int64 { store.nowMs }

    var body: some View {
        let ingredients = bake.currentIngredients()
        let timings = bake.currentTimings(nowMs: nowMs)
        let bulkSteps = bake.scaledBulkSteps(nowMs: nowMs)

        VStack(alignment: .leading, spacing: 10) {
            bakeSwitcherBar

            bakeStageStepper

            Divider().overlay(palette.divider)

            if viewedStage != bake.bakeStage {
                activeStageReturnBar
                Divider().overlay(palette.divider)
            }

            if viewedStage == .preparation {
                RecipeView(store: store, palette: palette)
            } else if viewedStage != bake.bakeStage {
                StagePreviewView(
                    stage: viewedStage,
                    isPastStage: stageIndex(viewedStage) < stageIndex(bake.bakeStage),
                    bake: bake,
                    timings: timings,
                    ingredients: ingredients,
                    bulkSteps: bulkSteps,
                    strings: store.strings,
                    palette: palette,
                    onReturnToActive: { viewedStage = bake.bakeStage }
                )
            } else {
                activeStageContent(timings: timings, bulkSteps: bulkSteps)
            }

            if store.isSignedIn && store.state.currentFamily != nil {
                Divider().overlay(palette.divider)

                HStack {
                    Text(store.strings.familyShareBakeLabel)
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(palette.textMuted)
                    Spacer()
                    Toggle(
                        "",
                        isOn: Binding(
                            get: { bake.shareWithFamily },
                            set: { store.toggleShareWithFamily($0) }
                        )
                    )
                    .labelsHidden()
                    .tint(palette.accent)
                }
                .padding(.horizontal, 4)

                if !store.familyBakes.isEmpty {
                    FamilyActiveBakesView(store: store, palette: palette)
                }
            }

            CrumbMascotView(
                stage: viewedStage,
                status: viewedStage == bake.bakeStage
                    ? bake.status
                    : (viewedStage == .coldProof ? .running : .idle),
                christmasMode: store.state.christmasMode,
                palette: palette,
                subtitle: store.strings.appSubtitle
            )
        }
        .onAppear {
            viewedStage = bake.bakeStage
        }
        .onChange(of: bake.id) { _, _ in
            viewedStage = bake.bakeStage
        }
        .onChange(of: bake.bakeStage) { _, newStage in
            viewedStage = newStage
        }
    }

    // MARK: - Bake Switcher Bar

    private var bakeSwitcherBar: some View {
        let showRemove = store.state.bakes.count > 1

        return ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                ForEach(Array(store.state.bakes.enumerated()), id: \.element.id) { idx, b in
                    let isSelected = b.id == bake.id
                    let isOvertime = b.bakeStage == .baking && b.status == .finished
                    let hasAlert = b.activeAlertId != nil || isOvertime

                    let dotColor: Color = {
                        if hasAlert { return palette.alert }
                        if b.bakeStage == .completed { return palette.success }
                        if b.bakeStage == .coldProof { return palette.infoText }
                        if b.status == .running { return palette.accent }
                        return palette.textMuted
                    }()

                    let bgColor: Color = {
                        if hasAlert { return palette.alertSoft }
                        if isSelected { return palette.accentSoft }
                        return palette.surfaceWarm
                    }()

                    let liveSnippet = bakeChipLiveStatus(b)
                    let batchMeta = b.loafCount > 1
                        ? "\(b.flourGrams)g • \(b.loafCount)× • \(liveSnippet)"
                        : "\(b.flourGrams)g • \(liveSnippet)"

                    HStack(spacing: 7) {
                        Button {
                            store.selectBake(b.id)
                        } label: {
                            HStack(spacing: 7) {
                                Circle()
                                    .fill(dotColor)
                                    .frame(width: 8, height: 8)

                                VStack(alignment: .leading, spacing: 1) {
                                    Text(b.displayName(store.state.lang, fallbackIndex: idx + 1))
                                        .font(.caption.weight(isSelected ? .heavy : .semibold))
                                        .foregroundStyle(palette.text)
                                        .lineLimit(1)

                                    Text(batchMeta)
                                        .font(.system(size: 11, weight: .medium).monospacedDigit())
                                        .foregroundStyle(hasAlert ? palette.alert : palette.textMuted)
                                        .lineLimit(1)
                                }
                            }
                        }

                        if showRemove && isSelected {
                            Button {
                                handleRemoveTap(b)
                            } label: {
                                Image(systemName: "xmark")
                                    .font(.system(size: 11, weight: .bold))
                                    .foregroundStyle(palette.textMuted)
                                    .frame(width: 24, height: 24)
                            }
                            .accessibilityLabel(store.strings.removeBakeConfirm)
                        }
                    }
                    .padding(.leading, 10)
                    .padding(.trailing, (showRemove && isSelected) ? 6 : 10)
                    .padding(.vertical, 7)
                    .background(bgColor, in: RoundedRectangle(cornerRadius: 12))
                }

                if store.state.bakes.count < BakeSession.maxConcurrentBakes {
                    Button {
                        store.addNewBake()
                    } label: {
                        HStack(spacing: 4) {
                            Image(systemName: "plus")
                                .font(.caption.weight(.bold))
                                .foregroundStyle(palette.accent)
                            if store.state.bakes.count == 1 {
                                Text(store.strings.addBakeBtn)
                                    .font(.caption.weight(.bold))
                                    .foregroundStyle(palette.text)
                            }
                        }
                        .padding(.horizontal, store.state.bakes.count == 1 ? 12 : 10)
                        .padding(.vertical, 12)
                        .background(palette.surfaceWarm, in: RoundedRectangle(cornerRadius: 12))
                    }
                    .accessibilityLabel(store.strings.addBakeBtn)
                }
            }
            .padding(.vertical, 2)
        }
    }

    // MARK: - Interactive Stage Stepper

    private var bakeStageStepper: some View {
        let stages: [(BakeStage, String)] = [
            (.preparation, store.strings.stagePrepShort),
            (.bulkFermentation, store.strings.stageBulkShort),
            (.firstShaping, store.strings.stageShape1Short),
            (.coldProof, store.strings.stageFridgeShort),
            (.baking, store.strings.stageBakeShort),
            (.completed, store.strings.stageDoneShort)
        ]
        let activeIndex = stages.firstIndex(where: { $0.0 == bake.bakeStage }) ?? 0

        return ScrollViewReader { proxy in
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 0) {
                    ForEach(Array(stages.enumerated()), id: \.element.0) { idx, item in
                        let (stage, label) = item
                        let isDone = idx < activeIndex || bake.bakeStage == .completed
                        let isActive = idx == activeIndex && bake.bakeStage != .completed
                        let isViewed = stage == viewedStage

                        let dotBg: Color = isDone
                            ? palette.success
                            : (isActive ? palette.accent : palette.surfaceWarm)
                        let leftTrackColor: Color = idx <= activeIndex ? palette.success.opacity(0.6) : palette.divider
                        let rightTrackColor: Color = idx < activeIndex ? palette.success.opacity(0.6) : palette.divider
                        let labelColor: Color = isViewed
                            ? palette.text
                            : (isActive ? palette.accent : (isDone ? palette.success : palette.textMuted))

                        Button {
                            viewedStage = stage
                        } label: {
                            VStack(spacing: 5) {
                                HStack(spacing: 0) {
                                    Rectangle()
                                        .fill(idx == 0 ? Color.clear : leftTrackColor)
                                        .frame(height: 2)

                                    ZStack {
                                        Circle()
                                            .fill(isViewed && !isDone && !isActive ? palette.accentSoft : Color.clear)
                                            .frame(width: 28, height: 28)

                                        Circle()
                                            .fill(dotBg)
                                            .frame(width: 24, height: 24)

                                        if isDone {
                                            Image(systemName: "checkmark")
                                                .font(.system(size: 11, weight: .bold))
                                                .foregroundStyle(.white)
                                        } else if isActive {
                                            Circle()
                                                .fill(palette.onAccent)
                                                .frame(width: 8, height: 8)
                                        } else {
                                            Text("\(idx + 1)")
                                                .font(.system(size: 10, weight: .bold))
                                                .foregroundStyle(isViewed ? palette.accent : palette.textMuted)
                                        }
                                    }

                                    Rectangle()
                                        .fill(idx == stages.count - 1 ? Color.clear : rightTrackColor)
                                        .frame(height: 2)
                                }

                                Text(label)
                                    .font(.system(size: 11, weight: (isViewed || isActive) ? .bold : .medium))
                                    .foregroundStyle(labelColor)
                                    .lineLimit(1)
                                    .padding(.horizontal, 2)

                                Capsule()
                                    .fill(isViewed ? palette.accent : Color.clear)
                                    .frame(width: 16, height: 2)
                            }
                            .frame(width: 66)
                            .padding(.vertical, 4)
                        }
                        .id(stage)
                    }
                }
            }
            .onChange(of: viewedStage) { _, newStage in
                withAnimation(.easeInOut(duration: 0.25)) {
                    proxy.scrollTo(newStage, anchor: .center)
                }
            }
        }
        .padding(.vertical, 2)
    }

    private var activeStageReturnBar: some View {
        Button {
            viewedStage = bake.bakeStage
        } label: {
            HStack {
                HStack(spacing: 8) {
                    Circle()
                        .fill(palette.accent)
                        .frame(width: 8, height: 8)
                    Text(store.strings.timelineViewingBanner(stageShortLabel(bake.bakeStage)))
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(palette.text)
                }
                Spacer()
                Text(store.strings.timelineReturnActiveBtn)
                    .font(.caption.weight(.bold))
                    .foregroundStyle(palette.accent)
            }
            .padding(.horizontal, 14)
            .padding(.vertical, 9)
            .background(palette.accentSoft, in: RoundedRectangle(cornerRadius: 12))
        }
    }

    // MARK: - Active Stage Switch

    @ViewBuilder
    private func activeStageContent(timings: ScaledTimings, bulkSteps: [FermentationStep]) -> some View {
        switch bake.bakeStage {
        case .preparation:
            EmptyView()
        case .bulkFermentation:
            bulkHeroTimerSection(timings: timings, bulkSteps: bulkSteps)
            Divider().overlay(palette.divider)
            bulkScheduleSection(bulkSteps: bulkSteps)
        case .firstShaping:
            ShapingView(store: store, palette: palette, onResetClick: handleResetTap)
        case .coldProof:
            ColdProofView(store: store, palette: palette, onResetClick: handleResetTap)
        case .baking:
            OvenBakingView(store: store, palette: palette, onResetClick: handleResetTap)
        case .completed:
            CompletedView(store: store, palette: palette, onStartNewBake: handleResetTap)
        }
    }

    // MARK: - Stage 2: Bulk Fermentation

    private func bulkHeroTimerSection(timings: ScaledTimings, bulkSteps: [FermentationStep]) -> some View {
        let bulkDurationMs = timings.bulkDurationMs
        let bulkDurationLabel = ScalingCalculator.formatDurationCompact(timings.bulkMinutes)
        let elapsedMs = min(max(0, bake.currentStageElapsedMs(nowMs: nowMs)), bulkDurationMs)
        let remainingTotalMs = max(0, bulkDurationMs - elapsedMs)
        let baseStartTs = bake.effectiveStartTimestamp(nowMs: nowMs)
        let progress = bulkDurationMs > 0 ? min(1.0, max(0.0, Double(elapsedMs) / Double(bulkDurationMs))) : 0.0
        let nextStep = bake.nextPendingScaledStep(nowMs: nowMs)

        let (pillBg, pillFg, statusText): (Color, Color, String) = {
            switch bake.status {
            case .idle: return (palette.surfaceWarm, palette.textMuted, store.strings.statusIdle)
            case .running: return (palette.accentSoft, palette.accent, store.strings.statusRunning)
            case .paused: return (palette.surfaceWarm, palette.textMuted, store.strings.statusPaused)
            case .finished: return (palette.successSoft, palette.success, store.strings.statusFinished)
            }
        }()

        let countdownText: String = {
            if bake.status == .finished || nextStep == nil {
                return "00:00"
            }
            return TimeFormatting.formatMMSS(max(0, (nextStep?.offsetMs ?? 0) - elapsedMs))
        }()

        let nextStepLabel: String = {
            if bake.status == .finished || nextStep == nil {
                return store.strings.allDoneTitle
            }
            return store.strings.nextStepPrefix + (nextStep?.name(store.state.lang) ?? "")
        }()

        let nextStepSub: String = {
            if bake.status == .finished || nextStep == nil {
                return store.strings.allDoneSub
            }
            guard let nextStep else { return "" }
            return store.strings.scheduledAt(
                clock: TimeFormatting.formatClock(baseStartTs + nextStep.offsetMs),
                offset: nextStep.offsetLabel
            )
        }()

        let primaryBg = (bake.status == .paused || bake.status == .finished) ? palette.success : palette.accent
        let primaryFg = (bake.status == .paused || bake.status == .finished) ? Color.white : palette.onAccent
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

        let canAdjustTemp = bake.status != .finished
        let readyToProceed = bake.status == .finished || bake.checkedIds.contains(BakeConstants.finalBulkStepId)

        return VStack(spacing: 10) {
            ZStack {
                Text(store.strings.stageBulkShort)
                    .font(.headline)
                    .foregroundStyle(palette.text)

                HStack {
                    Spacer()
                    Button {
                        showBulkInfoSheet = true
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

            VStack(spacing: 2) {
                Text(nextStepLabel)
                    .font(.title3.bold())
                    .foregroundStyle(palette.text)
                    .multilineTextAlignment(.center)
                Text(nextStepSub)
                    .font(.subheadline)
                    .foregroundStyle(palette.textMuted)
                    .multilineTextAlignment(.center)
            }

            Text(countdownText)
                .font(.system(size: 56, weight: .heavy).monospacedDigit())
                .foregroundStyle(palette.text)
                .padding(.vertical, 4)

            VStack(spacing: 8) {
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
                    HStack(spacing: 4) {
                        Text(store.strings.elapsedLabel)
                            .font(.caption)
                            .foregroundStyle(palette.textMuted)
                        Text(TimeFormatting.formatHMS(elapsedMs))
                            .font(.caption.monospacedDigit().weight(.bold))
                            .foregroundStyle(palette.text)
                    }
                    Spacer()
                    HStack(spacing: 4) {
                        Text("\(store.strings.remainingLabel) (\(bulkDurationLabel))")
                            .font(.caption)
                            .foregroundStyle(palette.textMuted)
                        Text(TimeFormatting.formatHMS(remainingTotalMs))
                            .font(.caption.monospacedDigit().weight(.bold))
                            .foregroundStyle(palette.text)
                    }
                }
            }

            Divider().overlay(palette.divider)

            // Live Dynamic Bulk Temperature & Forecast
            VStack(alignment: .leading, spacing: 6) {
                HStack(spacing: 8) {
                    HStack(spacing: 6) {
                        Image(systemName: "thermometer.medium")
                            .font(.subheadline)
                            .foregroundStyle(palette.accent)
                        VStack(alignment: .leading, spacing: 1) {
                            Text(store.strings.dynamicBulkLiveTempLabel)
                                .font(.caption.weight(.semibold))
                                .foregroundStyle(palette.text)
                            Text(
                                (bake.tempSamples.count > 1 || !bake.forecastPoints.isEmpty)
                                    ? store.strings.dynamicBulkRecalculated(bulkDurationLabel)
                                    : store.strings.ambientTempBulkEst(bulkDurationLabel)
                            )
                            .font(.caption.monospacedDigit().weight(.bold))
                            .foregroundStyle(palette.accent)
                        }
                    }

                    Spacer()

                    HStack(spacing: 6) {
                        Button {
                            Task { await store.detectAmbientTemperature() }
                        } label: {
                            if store.isDetectingTemp {
                                ProgressView()
                                    .tint(palette.accent)
                                    .frame(width: 32, height: 32)
                            } else {
                                Image(systemName: "location.fill")
                                    .font(.subheadline)
                                    .foregroundStyle(palette.accent)
                                    .frame(width: 32, height: 32)
                            }
                        }
                        .disabled(!canAdjustTemp || store.isDetectingTemp)
                        .accessibilityLabel(store.strings.ambientTempDetectDesc)

                        Button {
                            store.adjustAmbientTemp(delta: -1.0)
                        } label: {
                            Image(systemName: "minus")
                                .font(.caption.weight(.bold))
                                .foregroundStyle(
                                    (canAdjustTemp && bake.ambientTempC > ScalingCalculator.minAmbientTempC)
                                        ? palette.text : palette.textMuted
                                )
                                .frame(width: 32, height: 32)
                                .background(palette.surfaceWarm, in: RoundedRectangle(cornerRadius: 10))
                        }
                        .disabled(!canAdjustTemp || bake.ambientTempC <= ScalingCalculator.minAmbientTempC)

                        Text(formatTempC(bake.ambientTempC))
                            .font(.subheadline.monospacedDigit().weight(.heavy))
                            .foregroundStyle(palette.text)

                        Button {
                            store.adjustAmbientTemp(delta: 1.0)
                        } label: {
                            Image(systemName: "plus")
                                .font(.caption.weight(.bold))
                                .foregroundStyle(
                                    (canAdjustTemp && bake.ambientTempC < ScalingCalculator.maxAmbientTempC)
                                        ? palette.text : palette.textMuted
                                )
                                .frame(width: 32, height: 32)
                                .background(palette.surfaceWarm, in: RoundedRectangle(cornerRadius: 10))
                        }
                        .disabled(!canAdjustTemp || bake.ambientTempC >= ScalingCalculator.maxAmbientTempC)
                    }
                }

                if !bake.forecastPoints.isEmpty {
                    Text(store.strings.dynamicBulkForecastLabel(bake.forecastPoints.count))
                        .font(.system(size: 11, weight: .bold))
                        .foregroundStyle(palette.infoText)
                        .padding(.horizontal, 10)
                        .padding(.vertical, 4)
                        .background(palette.infoSoft, in: Capsule())
                }
            }

            HStack(spacing: 10) {
                Button {
                    if bake.status == .running {
                        store.pauseTimer()
                    } else if bake.status == .finished {
                        handleResetTap()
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
                    handleResetTap()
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
            .padding(.top, 4)

            if readyToProceed {
                Button {
                    store.proceedToFirstShaping()
                } label: {
                    HStack(spacing: 8) {
                        Text(store.strings.proceedFirstShapingBtn)
                            .font(.subheadline.weight(.bold))
                        Image(systemName: "arrow.right")
                            .font(.subheadline.weight(.bold))
                    }
                    .foregroundStyle(.white)
                    .frame(maxWidth: .infinity)
                    .frame(height: 52)
                    .background(palette.success, in: RoundedRectangle(cornerRadius: 12))
                }
            } else if bake.status != .idle {
                Button {
                    store.proceedToFirstShaping()
                } label: {
                    HStack(spacing: 6) {
                        Text(store.strings.proceedFirstShapingBtn)
                            .font(.footnote.weight(.bold))
                        Image(systemName: "arrow.right")
                            .font(.footnote.weight(.bold))
                    }
                    .foregroundStyle(palette.accent)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 10)
                    .background(palette.accentSoft, in: RoundedRectangle(cornerRadius: 12))
                }
            }
        }
        .padding(.horizontal, 4)
        .padding(.vertical, 14)
        .sheet(isPresented: $showBulkInfoSheet) {
            BulkInfoSheet(
                store: store,
                palette: palette,
                bulkDurationLabel: bulkDurationLabel,
                startClock: TimeFormatting.formatClock(baseStartTs),
                endClock: TimeFormatting.formatClock(baseStartTs + bulkDurationMs)
            )
        }
    }

    private func bulkScheduleSection(bulkSteps: [FermentationStep]) -> some View {
        let elapsedMs = bake.currentStageElapsedMs(nowMs: nowMs)
        let baseStartTs = bake.effectiveStartTimestamp(nowMs: nowMs)
        let nextStep = bake.nextPendingScaledStep(nowMs: nowMs)

        return VStack(alignment: .leading, spacing: 8) {
            HStack {
                Text(store.strings.scheduleTitle)
                    .font(.headline)
                    .foregroundStyle(palette.text)
                Spacer()
                Text(store.strings.validatedCount(bake.checkedIds.count, total: bulkSteps.count))
                    .font(.caption.monospacedDigit().weight(.bold))
                    .foregroundStyle(palette.textMuted)
            }
            .padding(.horizontal, 4)

            VStack(spacing: 4) {
                ForEach(Array(bulkSteps.enumerated()), id: \.element.id) { idx, step in
                    let isChecked = bake.checkedIds.contains(step.id)
                    let isReached = bake.status != .idle && elapsedMs >= step.offsetMs
                    let isCurrent = bake.status != .idle && nextStep?.id == step.id
                    let isDue = isReached && !isChecked

                    let bgColor: Color = isChecked
                        ? palette.successSoft
                        : (isDue ? palette.alertSoft : (isCurrent ? palette.accentSoft : .clear))

                    let subtitle: String = {
                        if isChecked { return "\(step.offsetLabel) • \(store.strings.stepValidated)" }
                        if isDue { return "\(step.offsetLabel) • \(store.strings.stepReached)" }
                        if isCurrent { return "\(step.offsetLabel) • \(store.strings.stepIn(TimeFormatting.formatMMSS(max(0, step.offsetMs - elapsedMs))))" }
                        return "\(step.offsetLabel) • \(step.minutes) min"
                    }()

                    let (badgeBg, badgeFg, badgeText): (Color, Color, String) = {
                        if isChecked { return (palette.success, .white, store.strings.badgeDone) }
                        if isDue { return (palette.alert, .white, store.strings.badgeDue) }
                        if isCurrent { return (palette.accent, palette.onAccent, store.strings.badgeCurrent) }
                        return (palette.surfaceWarm, palette.textMuted, store.strings.badgeUpcoming)
                    }()

                    Button {
                        store.toggleBulkStep(step.id)
                    } label: {
                        HStack(spacing: 10) {
                            Image(systemName: isChecked ? "checkmark.square.fill" : "square")
                                .font(.system(size: 19))
                                .foregroundStyle(isChecked ? palette.success : palette.textMuted)
                                .frame(width: 28, height: 28)

                            VStack(alignment: .leading, spacing: 2) {
                                Text(step.name(store.state.lang))
                                    .font(.subheadline.weight(.semibold))
                                    .strikethrough(isChecked)
                                    .foregroundStyle(isChecked ? palette.textMuted : palette.text)
                                Text(subtitle)
                                    .font(.caption.monospacedDigit())
                                    .foregroundStyle(palette.textMuted)
                            }

                            Spacer()

                            VStack(alignment: .trailing, spacing: 4) {
                                Text(TimeFormatting.formatClock(baseStartTs + step.offsetMs))
                                    .font(.subheadline.monospacedDigit().weight(.bold))
                                    .foregroundStyle(palette.text)

                                Text(badgeText.uppercased())
                                    .font(.system(size: 10, weight: .bold))
                                    .tracking(0.3)
                                    .foregroundStyle(badgeFg)
                                    .padding(.horizontal, 8)
                                    .padding(.vertical, 3)
                                    .background(badgeBg, in: Capsule())
                            }
                        }
                        .padding(.horizontal, 8)
                        .padding(.vertical, 10)
                        .background(bgColor, in: RoundedRectangle(cornerRadius: 12))
                    }

                    if idx < bulkSteps.count - 1 && !isChecked && !isDue && !isCurrent {
                        Divider()
                            .overlay(palette.divider)
                            .padding(.leading, 48)
                            .padding(.trailing, 8)
                    }
                }
            }
        }
        .padding(.horizontal, 4)
        .padding(.vertical, 4)
    }

    // MARK: - Helpers

    private func handleResetTap() {
        if let onRequestReset {
            onRequestReset()
        } else {
            store.resetActiveBake()
        }
    }

    private func handleRemoveTap(_ target: BakeSession) {
        if let onRequestRemoveBake {
            onRequestRemoveBake(target)
        } else {
            store.removeBake(target.id)
        }
    }

    private func stageIndex(_ stage: BakeStage) -> Int {
        BakeStage.allCases.firstIndex(of: stage) ?? 0
    }

    private func stageShortLabel(_ stage: BakeStage) -> String {
        switch stage {
        case .preparation: return store.strings.stagePrepShort
        case .bulkFermentation: return store.strings.stageBulkShort
        case .firstShaping: return store.strings.stageShape1Short
        case .coldProof: return store.strings.stageFridgeShort
        case .baking: return store.strings.stageBakeShort
        case .completed: return store.strings.stageDoneShort
        }
    }

    private func bakeChipLiveStatus(_ target: BakeSession) -> String {
        let label = stageShortLabel(target.bakeStage)
        switch target.bakeStage {
        case .coldProof:
            if target.fridgeStartTimestamp == nil || target.status == .idle {
                return store.strings.secondShapingTitle
            } else {
                let totalMin = max(0, target.fridgeElapsedMs(nowMs: nowMs) / 60_000)
                let h = totalMin / 60
                let m = totalMin % 60
                return "\(label) \(h)h\(String(format: "%02d", m))"
            }
        case .baking:
            switch target.status {
            case .running:
                let tm = target.currentTimings(nowMs: nowMs)
                let elapsed = target.currentStageElapsedMs(nowMs: nowMs)
                let phase = target.currentOvenPhase(nowMs: nowMs)
                let rem = max(0, tm.ovenPhaseEndOffsetMs(phase) - elapsed)
                return "\(label) \(TimeFormatting.formatMMSS(rem))"
            case .finished:
                return "+\(TimeFormatting.formatMMSS(target.ovenOvertimeMs(nowMs: nowMs)))"
            default:
                return label
            }
        case .bulkFermentation, .firstShaping, .completed:
            if target.status == .running {
                let dur = target.currentStageDurationMs(nowMs: nowMs)
                let rem = max(0, dur - target.currentStageElapsedMs(nowMs: nowMs))
                let prefix = target.bakeStage == .completed ? store.strings.stageCoolShort : label
                return "\(prefix) \(TimeFormatting.formatMMSS(rem))"
            }
            return label
        case .preparation:
            if target.status == .running {
                let dur = target.currentStageDurationMs(nowMs: nowMs)
                let rem = max(0, dur - target.currentStageElapsedMs(nowMs: nowMs))
                return "\(store.strings.autolyseTitle) \(TimeFormatting.formatMMSS(rem))"
            }
            return label
        }
    }

    private func formatTempC(_ tempC: Double) -> String {
        let rounded = (tempC * 10.0).rounded() / 10.0
        if rounded.truncatingRemainder(dividingBy: 1.0) == 0 {
            return "\(Int(rounded))°C"
        }
        return String(format: "%.1f°C", rounded)
    }
}

private struct BulkInfoSheet: View {
    @Bindable var store: AppStateStore
    let palette: CrumbPalette
    let bulkDurationLabel: String
    let startClock: String
    let endClock: String
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        let bake = store.activeBake
        let bulkRecipeStep = ScalingCalculator.scaledRecipeSteps(
            flourGrams: bake.flourGrams,
            loafCount: bake.loafCount,
            lang: store.state.lang,
            flourMix: bake.flourMix,
            ambientTempC: bake.ambientTempC
        ).first { $0.num == 4 }

        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 10) {
                    Text(store.strings.bulkFoldTip)
                        .font(.body)
                        .foregroundStyle(palette.text)

                    if let bulkRecipeStep {
                        Text(bulkRecipeStep.body(store.state.lang))
                            .font(.footnote)
                            .foregroundStyle(palette.textMuted)
                    }

                    Divider().overlay(palette.divider)

                    Text("\(store.strings.expectedFinishLabel): \(endClock)")
                        .font(.subheadline.monospacedDigit().weight(.bold))
                        .foregroundStyle(palette.accent)

                    Text(store.strings.expectedFinishGenericBulkSub(bulkDurationLabel))
                        .font(.footnote)
                        .foregroundStyle(palette.textMuted)

                    Text(
                        bake.status == .idle
                            ? store.strings.startEst(startClock)
                            : store.strings.startReal(startClock)
                    )
                    .font(.footnote.monospacedDigit())
                    .foregroundStyle(palette.textMuted)
                }
                .padding(16)
            }
            .background(palette.background.ignoresSafeArea())
            .navigationTitle(store.strings.scheduleTitle)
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
