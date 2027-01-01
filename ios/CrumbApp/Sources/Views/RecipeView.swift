import SwiftUI
import CrumbCore

struct CrumbFlowLayout: Layout {
    var spacing: CGFloat = 8

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        let maxWidth = proposal.width ?? .infinity
        var currentX: CGFloat = 0
        var currentY: CGFloat = 0
        var rowHeight: CGFloat = 0
        var usedWidth: CGFloat = 0

        for subview in subviews {
            let size = subview.sizeThatFits(.unspecified)
            if currentX > 0 && currentX + size.width > maxWidth {
                currentX = 0
                currentY += rowHeight + spacing
                rowHeight = 0
            }
            usedWidth = max(usedWidth, currentX + size.width)
            currentX += size.width + spacing
            rowHeight = max(rowHeight, size.height)
        }
        return CGSize(width: proposal.width ?? usedWidth, height: currentY + rowHeight)
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        var currentX = bounds.minX
        var currentY = bounds.minY
        var rowHeight: CGFloat = 0

        for subview in subviews {
            let size = subview.sizeThatFits(.unspecified)
            if currentX > bounds.minX && currentX + size.width > bounds.maxX {
                currentX = bounds.minX
                currentY += rowHeight + spacing
                rowHeight = 0
            }
            subview.place(
                at: CGPoint(x: currentX, y: currentY),
                proposal: ProposedViewSize(size)
            )
            currentX += size.width + spacing
            rowHeight = max(rowHeight, size.height)
        }
    }
}

struct RecipeView: View {
    @Bindable var store: AppStateStore
    let palette: CrumbPalette

    @State private var flourInputText: String = ""
    @State private var flourInputDirty: Bool = false
    @State private var seedsExpanded: Bool = false
    @State private var showPrepInfoSheet: Bool = false
    @FocusState private var flourFieldFocused: Bool

    private var bake: BakeSession { store.activeBake }
    private var ingredients: ScaledIngredients { bake.currentIngredients() }
    private var timings: ScaledTimings { bake.currentTimings(nowMs: store.nowMs) }
    private var locked: Bool { bake.isScalingLocked() }

    var body: some View {
        let flourMix = bake.flourMix
        let calculatedIng = ingredients

        VStack(alignment: .leading, spacing: 14) {
            // Header row + Info button (+ locked summary if scaling locked)
            HStack(alignment: .top, spacing: 10) {
                VStack(alignment: .leading, spacing: 3) {
                    Text(store.strings.ingredientsTitle)
                        .font(.headline)
                        .foregroundStyle(palette.text)

                    if locked {
                        Text(
                            store.strings.prepBatchSummary(
                                flourGrams: calculatedIng.flourGrams,
                                loaves: calculatedIng.loafCount,
                                doughGrams: calculatedIng.totalDoughWeightGrams
                            )
                        )
                        .font(.caption.monospacedDigit().weight(.semibold))
                        .foregroundStyle(palette.accent)

                        let seedSuffix = calculatedIng.totalSeedGrams > 0
                            ? " • \(calculatedIng.totalSeedGrams)g \(store.strings.seedsLabel.lowercased())"
                            : ""
                        Text("\(presetLabelForId(flourMix.presetId)) • \(flourMix.whiteWheatPct)/\(flourMix.wholemealPct)/\(flourMix.ryePct)% • \(formatHydrationPct(flourMix.hydrationPct))%\(seedSuffix)")
                            .font(.caption.monospacedDigit())
                            .foregroundStyle(palette.textMuted)
                    }
                }

                Spacer()

                Button {
                    showPrepInfoSheet = true
                } label: {
                    Image(systemName: "info.circle")
                        .font(.system(size: 19))
                        .foregroundStyle(palette.textMuted)
                        .frame(width: 36, height: 36)
                }
                .accessibilityLabel(store.strings.stageInfoDesc)
            }

            if !locked {
                flourWeightSection
                Divider().overlay(palette.divider)
                loafCountSection(calculatedIng: calculatedIng)
                Divider().overlay(palette.divider)
                flourAndSeedMixSection(flourMix: flourMix, calculatedIng: calculatedIng)
                Divider().overlay(palette.divider)
                ambientTempSection
            }

            Divider().overlay(palette.divider)
            ingredientsChecklistSection

            if bake.bakeStage == .preparation {
                Divider().overlay(palette.divider)
                autolyseSection
            }

            Divider().overlay(palette.divider)

            if bake.bakeStage == .preparation {
                Button {
                    flourFieldFocused = false
                    store.proceedToBulk()
                } label: {
                    HStack(spacing: 8) {
                        Text(store.strings.proceedToBulkBtn)
                            .font(.subheadline.weight(.bold))
                        Image(systemName: "arrow.right")
                            .font(.subheadline.weight(.bold))
                    }
                    .foregroundStyle(palette.onAccent)
                    .frame(maxWidth: .infinity)
                    .frame(height: 52)
                    .background(palette.accent, in: RoundedRectangle(cornerRadius: 14))
                }
            }
        }
        .padding(.horizontal, 4)
        .padding(.vertical, 6)
        .onAppear {
            flourInputDirty = false
            flourInputText = String(bake.flourGrams)
        }
        .onChange(of: bake.id) { _, _ in
            flourInputDirty = false
            flourInputText = String(bake.flourGrams)
        }
        .onChange(of: bake.flourGrams) { _, newValue in
            if !flourFieldFocused {
                flourInputDirty = false
                flourInputText = String(newValue)
            }
        }
        .onChange(of: flourFieldFocused) { _, focused in
            if !focused {
                commitFlourInput()
            }
        }
        .sheet(isPresented: $showPrepInfoSheet) {
            PrepInfoSheet(
                store: store,
                palette: palette,
                calculatedIng: calculatedIng
            )
        }
    }

    private var flourWeightSection: some View {
        VStack(alignment: .leading, spacing: 8) {
            Text(store.strings.flourAmountLabel)
                .font(.subheadline.weight(.semibold))
                .foregroundStyle(palette.text)

            CrumbFlowLayout(spacing: 8) {
                ForEach(ScalingCalculator.flourPresets, id: \.self) { preset in
                    let selected = bake.flourGrams == preset
                    Button {
                        flourInputDirty = false
                        flourInputText = String(preset)
                        flourFieldFocused = false
                        store.setFlourGrams(preset)
                    } label: {
                        Text("\(preset)g")
                            .font(.footnote.weight(selected ? .bold : .semibold))
                            .foregroundStyle(selected ? palette.onAccent : palette.text)
                            .padding(.horizontal, 14)
                            .frame(height: 36)
                            .background(selected ? palette.accent : palette.surfaceWarm, in: RoundedRectangle(cornerRadius: 10))
                    }
                }
            }

            HStack(spacing: 8) {
                Button {
                    let nextGrams = ScalingCalculator.clampFlourGrams(bake.flourGrams - ScalingCalculator.flourStepGrams)
                    flourInputDirty = false
                    flourInputText = String(nextGrams)
                    flourFieldFocused = false
                    store.setFlourGrams(nextGrams)
                } label: {
                    Text("-50g")
                        .font(.footnote.weight(.bold))
                        .foregroundStyle(bake.flourGrams > ScalingCalculator.minFlourGrams ? palette.text : palette.textMuted)
                        .padding(.horizontal, 12)
                        .frame(height: 46)
                        .background(palette.surfaceWarm, in: RoundedRectangle(cornerRadius: 10))
                }
                .disabled(bake.flourGrams <= ScalingCalculator.minFlourGrams)

                HStack(spacing: 4) {
                    TextField(store.strings.flourInputHint, text: $flourInputText)
                        .keyboardType(.numberPad)
                        .focused($flourFieldFocused)
                        .font(.subheadline.monospacedDigit().weight(.semibold))
                        .foregroundStyle(palette.text)
                        .onChange(of: flourInputText) { _, newValue in
                            let filtered = String(newValue.filter(\.isNumber).prefix(5))
                            if filtered != newValue {
                                flourInputText = filtered
                            }
                            if flourFieldFocused {
                                flourInputDirty = true
                            }
                        }
                        .onSubmit {
                            commitFlourInput()
                            flourFieldFocused = false
                        }

                    Text("g")
                        .font(.subheadline)
                        .foregroundStyle(palette.textMuted)
                }
                .padding(.horizontal, 12)
                .frame(height: 46)
                .background(palette.surfaceWarm, in: RoundedRectangle(cornerRadius: 10))

                Button {
                    let nextGrams = ScalingCalculator.clampFlourGrams(bake.flourGrams + ScalingCalculator.flourStepGrams)
                    flourInputDirty = false
                    flourInputText = String(nextGrams)
                    flourFieldFocused = false
                    store.setFlourGrams(nextGrams)
                } label: {
                    Text("+50g")
                        .font(.footnote.weight(.bold))
                        .foregroundStyle(bake.flourGrams < ScalingCalculator.maxFlourGrams ? palette.text : palette.textMuted)
                        .padding(.horizontal, 12)
                        .frame(height: 46)
                        .background(palette.surfaceWarm, in: RoundedRectangle(cornerRadius: 10))
                }
                .disabled(bake.flourGrams >= ScalingCalculator.maxFlourGrams)
            }
        }
    }

    private func loafCountSection(calculatedIng: ScaledIngredients) -> some View {
        VStack(alignment: .leading, spacing: 4) {
            HStack {
                Text(store.strings.loafCountLabel)
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(palette.text)

                Spacer()

                HStack(spacing: 10) {
                    Button {
                        store.setLoafCount(bake.loafCount - 1)
                    } label: {
                        Image(systemName: "minus")
                            .font(.caption.weight(.bold))
                            .foregroundStyle(bake.loafCount > ScalingCalculator.minLoafCount ? palette.text : palette.textMuted)
                            .frame(width: 34, height: 34)
                            .background(palette.surfaceWarm, in: RoundedRectangle(cornerRadius: 10))
                    }
                    .disabled(bake.loafCount <= ScalingCalculator.minLoafCount)

                    Text("\(bake.loafCount)")
                        .font(.headline.monospacedDigit().weight(.heavy))
                        .foregroundStyle(palette.text)
                        .frame(minWidth: 24)

                    Button {
                        store.setLoafCount(bake.loafCount + 1)
                    } label: {
                        Image(systemName: "plus")
                            .font(.caption.weight(.bold))
                            .foregroundStyle(bake.loafCount < ScalingCalculator.maxLoafCount ? palette.text : palette.textMuted)
                            .frame(width: 34, height: 34)
                            .background(palette.surfaceWarm, in: RoundedRectangle(cornerRadius: 10))
                    }
                    .disabled(bake.loafCount >= ScalingCalculator.maxLoafCount)
                }
            }

            Text(
                store.strings.loafSingleWeightReadout(
                    loaves: calculatedIng.loafCount,
                    singleGrams: calculatedIng.singleLoafDoughWeightGrams,
                    totalGrams: calculatedIng.totalDoughWeightGrams
                )
            )
            .font(.caption.monospacedDigit().weight(.semibold))
            .foregroundStyle(palette.accent)
        }
    }

    private func flourAndSeedMixSection(flourMix: FlourMixConfig, calculatedIng: ScaledIngredients) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack {
                Text(store.strings.flourMixLabel)
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(palette.text)
                Spacer()
                if flourMix.isCustom {
                    Text(store.strings.presetCustom)
                        .font(.system(size: 11, weight: .bold))
                        .foregroundStyle(palette.accent)
                        .padding(.horizontal, 8)
                        .padding(.vertical, 2)
                        .background(palette.accentSoft, in: Capsule())
                }
            }

            CrumbFlowLayout(spacing: 8) {
                ForEach(FlourMixPreset.allCases, id: \.self) { preset in
                    let selected = flourMix.presetId == preset.id
                    Button {
                        flourFieldFocused = false
                        store.selectFlourPreset(preset)
                    } label: {
                        Text(store.strings.presetLabel(preset))
                            .font(.footnote.weight(selected ? .bold : .semibold))
                            .foregroundStyle(selected ? palette.onAccent : palette.text)
                            .padding(.horizontal, 14)
                            .frame(height: 36)
                            .background(selected ? palette.accent : palette.surfaceWarm, in: RoundedRectangle(cornerRadius: 10))
                    }
                }
            }

            VStack(spacing: 6) {
                mixPercentStepperRow(
                    label: store.strings.flourWhiteLabel,
                    valueText: "\(flourMix.whiteWheatPct)% • \(calculatedIng.whiteWheatGrams)g",
                    minusLabel: "-5%",
                    plusLabel: "+5%",
                    minusEnabled: flourMix.whiteWheatPct > 0,
                    plusEnabled: flourMix.whiteWheatPct < 100,
                    onMinus: { store.adjustFlourPct(.whiteWheat, delta: -5) },
                    onPlus: { store.adjustFlourPct(.whiteWheat, delta: 5) }
                )

                mixPercentStepperRow(
                    label: store.strings.flourWholemealLabel,
                    valueText: "\(flourMix.wholemealPct)% • \(calculatedIng.wholemealGrams)g",
                    minusLabel: "-5%",
                    plusLabel: "+5%",
                    minusEnabled: flourMix.wholemealPct > 0,
                    plusEnabled: flourMix.wholemealPct < 100,
                    onMinus: { store.adjustFlourPct(.wholemeal, delta: -5) },
                    onPlus: { store.adjustFlourPct(.wholemeal, delta: 5) }
                )

                mixPercentStepperRow(
                    label: store.strings.flourRyeLabel,
                    valueText: "\(flourMix.ryePct)% • \(calculatedIng.ryeGrams)g",
                    minusLabel: "-5%",
                    plusLabel: "+5%",
                    minusEnabled: flourMix.ryePct > 0,
                    plusEnabled: flourMix.ryePct < 100,
                    onMinus: { store.adjustFlourPct(.rye, delta: -5) },
                    onPlus: { store.adjustFlourPct(.rye, delta: 5) }
                )
            }

            Button {
                withAnimation(.easeInOut(duration: 0.2)) {
                    seedsExpanded.toggle()
                }
            } label: {
                HStack {
                    Text(store.strings.seedsLabel)
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(palette.text)
                    Spacer()
                    Text(
                        calculatedIng.totalSeedGrams > 0
                            ? "\(flourMix.totalSeedPct)% • \(calculatedIng.totalSeedGrams)g"
                            : "0%"
                    )
                    .font(.caption.monospacedDigit().weight(.semibold))
                    .foregroundStyle(calculatedIng.totalSeedGrams > 0 ? palette.accent : palette.textMuted)
                    Image(systemName: seedsExpanded ? "chevron.up" : "chevron.down")
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(palette.textMuted)
                }
                .padding(.vertical, 4)
            }

            if seedsExpanded {
                VStack(spacing: 6) {
                    ForEach(SeedType.allCases, id: \.self) { seedType in
                        let pct = flourMix.seedPct(seedType.sku)
                        let grams = Int((Double(calculatedIng.flourGrams) * Double(pct) / 100.0).rounded())
                        mixPercentStepperRow(
                            label: seedType.label(store.state.lang),
                            valueText: "\(pct)% • \(grams)g",
                            minusLabel: "-1%",
                            plusLabel: "+1%",
                            minusEnabled: pct > 0,
                            plusEnabled: pct < FlourMixConfig.maxSingleSeedPct && flourMix.totalSeedPct < FlourMixConfig.maxTotalSeedPct,
                            onMinus: { store.adjustSeedPct(seedType, delta: -1) },
                            onPlus: { store.adjustSeedPct(seedType, delta: 1) }
                        )
                    }
                }
            }

            mixPercentStepperRow(
                label: store.strings.hydrationLabel,
                valueText: "\(formatHydrationPct(flourMix.hydrationPct))% • \(calculatedIng.waterNominalGrams)g",
                minusLabel: "-1%",
                plusLabel: "+1%",
                minusEnabled: flourMix.hydrationPct > FlourMixConfig.minHydrationPct,
                plusEnabled: flourMix.hydrationPct < FlourMixConfig.maxHydrationPct,
                onMinus: { store.adjustHydration(-1.0) },
                onPlus: { store.adjustHydration(1.0) }
            )
        }
    }

    private func mixPercentStepperRow(
        label: String,
        valueText: String,
        minusLabel: String,
        plusLabel: String,
        minusEnabled: Bool,
        plusEnabled: Bool,
        onMinus: @escaping () -> Void,
        onPlus: @escaping () -> Void
    ) -> some View {
        HStack(spacing: 8) {
            Text(label)
                .font(.caption.weight(.medium))
                .foregroundStyle(palette.text)
            Spacer()
            Text(valueText)
                .font(.caption.monospacedDigit().weight(.bold))
                .foregroundStyle(palette.textMuted)
            Button(action: onMinus) {
                Text(minusLabel)
                    .font(.system(size: 11, weight: .bold))
                    .foregroundStyle(minusEnabled ? palette.text : palette.textMuted)
                    .padding(.horizontal, 8)
                    .frame(height: 30)
                    .background(palette.surfaceWarm, in: RoundedRectangle(cornerRadius: 8))
            }
            .disabled(!minusEnabled)

            Button(action: onPlus) {
                Text(plusLabel)
                    .font(.system(size: 11, weight: .bold))
                    .foregroundStyle(plusEnabled ? palette.text : palette.textMuted)
                    .padding(.horizontal, 8)
                    .frame(height: 30)
                    .background(palette.surfaceWarm, in: RoundedRectangle(cornerRadius: 8))
            }
            .disabled(!plusEnabled)
        }
    }

    private var ambientTempSection: some View {
        let bulkCompact = ScalingCalculator.formatDurationCompact(timings.bulkMinutes)
        return HStack(spacing: 8) {
            HStack(spacing: 8) {
                Image(systemName: "thermometer.medium")
                    .font(.subheadline)
                    .foregroundStyle(palette.accent)
                VStack(alignment: .leading, spacing: 1) {
                    Text(store.strings.ambientTempLabel)
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(palette.text)
                    Text(store.strings.ambientTempBulkEst(bulkCompact))
                        .font(.caption.monospacedDigit().weight(.semibold))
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
                            .frame(width: 34, height: 34)
                    } else {
                        Image(systemName: "location.fill")
                            .font(.subheadline)
                            .foregroundStyle(palette.accent)
                            .frame(width: 34, height: 34)
                    }
                }
                .disabled(store.isDetectingTemp)
                .accessibilityLabel(store.strings.ambientTempDetectDesc)

                Button {
                    store.adjustAmbientTemp(delta: -1.0)
                } label: {
                    Image(systemName: "minus")
                        .font(.caption.weight(.bold))
                        .foregroundStyle(bake.ambientTempC > ScalingCalculator.minAmbientTempC ? palette.text : palette.textMuted)
                        .frame(width: 32, height: 32)
                        .background(palette.surfaceWarm, in: RoundedRectangle(cornerRadius: 10))
                }
                .disabled(bake.ambientTempC <= ScalingCalculator.minAmbientTempC)

                Text(formatTempC(bake.ambientTempC))
                    .font(.subheadline.monospacedDigit().weight(.heavy))
                    .foregroundStyle(palette.text)

                Button {
                    store.adjustAmbientTemp(delta: 1.0)
                } label: {
                    Image(systemName: "plus")
                        .font(.caption.weight(.bold))
                        .foregroundStyle(bake.ambientTempC < ScalingCalculator.maxAmbientTempC ? palette.text : palette.textMuted)
                        .frame(width: 32, height: 32)
                        .background(palette.surfaceWarm, in: RoundedRectangle(cornerRadius: 10))
                }
                .disabled(bake.ambientTempC >= ScalingCalculator.maxAmbientTempC)
            }
        }
    }

    private var ingredientsChecklistSection: some View {
        let items = ScalingCalculator.scaledIngredientsList(
            flourGrams: bake.flourGrams,
            loafCount: bake.loafCount,
            lang: store.state.lang,
            flourMix: bake.flourMix
        )

        return VStack(spacing: 2) {
            ForEach(Array(items.enumerated()), id: \.element.id) { idx, ingredient in
                let isChecked = bake.checkedIngredients.contains(ingredient.id)
                Button {
                    store.toggleIngredient(ingredient.id)
                } label: {
                    HStack(spacing: 10) {
                        Image(systemName: isChecked ? "checkmark.square.fill" : "square")
                            .font(.system(size: 19))
                            .foregroundStyle(isChecked ? palette.success : palette.textMuted)
                            .frame(width: 28, height: 28)

                        Text(ingredient.title)
                            .font(.subheadline.weight(.semibold))
                            .strikethrough(isChecked)
                            .foregroundStyle(isChecked ? palette.textMuted : palette.text)
                            .multilineTextAlignment(.leading)

                        Spacer()
                    }
                    .padding(.horizontal, 8)
                    .padding(.vertical, 8)
                    .background(isChecked ? palette.successSoft : Color.clear, in: RoundedRectangle(cornerRadius: 10))
                }

                if idx < items.count - 1 && !isChecked {
                    Divider()
                        .overlay(palette.divider)
                        .padding(.leading, 44)
                }
            }
        }
    }

    private var autolyseSection: some View {
        let durationMs = BakeConstants.autolyseDurationMs
        let elapsedMs = min(max(0, bake.currentStageElapsedMs(nowMs: store.nowMs)), durationMs)
        let remainingMs = max(0, durationMs - elapsedMs)
        let progress = durationMs > 0 ? min(1.0, max(0.0, Double(elapsedMs) / Double(durationMs))) : 0.0

        return VStack(alignment: .leading, spacing: 10) {
            HStack(spacing: 8) {
                Image(systemName: bake.status == .finished ? "checkmark" : "timer")
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(
                        bake.status == .finished
                            ? palette.success
                            : (bake.status == .running ? palette.accent : palette.textMuted)
                    )

                Text(store.strings.autolyseTitle)
                    .font(.subheadline.weight(.bold))
                    .foregroundStyle(palette.text)

                Text(
                    (bake.status == .finished
                        ? store.strings.autolyseDoneLabel
                        : store.strings.autolyseOptionalTag).uppercased()
                )
                .font(.system(size: 10, weight: .bold))
                .foregroundStyle(bake.status == .finished ? palette.success : palette.textMuted)
                .padding(.horizontal, 8)
                .padding(.vertical, 3)
                .background(bake.status == .finished ? palette.successSoft : palette.surfaceWarm, in: Capsule())

                Spacer()

                switch bake.status {
                case .idle:
                    HStack(spacing: 8) {
                        Text(TimeFormatting.formatMMSS(durationMs))
                            .font(.subheadline.monospacedDigit().weight(.bold))
                            .foregroundStyle(palette.textMuted)

                        Button {
                            store.startOrResumeTimer()
                        } label: {
                            HStack(spacing: 4) {
                                Image(systemName: "play.fill")
                                    .font(.caption)
                                Text(store.strings.btnStart)
                                    .font(.caption.weight(.bold))
                            }
                            .foregroundStyle(palette.accent)
                            .padding(.horizontal, 12)
                            .frame(height: 34)
                            .background(palette.accentSoft, in: RoundedRectangle(cornerRadius: 10))
                        }
                    }

                case .running, .paused:
                    Text(TimeFormatting.formatMMSS(remainingMs))
                        .font(.title3.monospacedDigit().weight(.heavy))
                        .foregroundStyle(bake.status == .running ? palette.accent : palette.textMuted)

                case .finished:
                    Button {
                        store.resetAutolyseTimer()
                    } label: {
                        Image(systemName: "arrow.clockwise")
                            .font(.subheadline.weight(.semibold))
                            .foregroundStyle(palette.textMuted)
                            .frame(width: 34, height: 34)
                    }
                    .accessibilityLabel(store.strings.btnReset)
                }
            }

            if bake.status == .running || bake.status == .paused {
                GeometryReader { geo in
                    ZStack(alignment: .leading) {
                        Capsule()
                            .fill(palette.surfaceWarm)
                        Capsule()
                            .fill(
                                LinearGradient(
                                    colors: [palette.accentLight, palette.accent],
                                    startPoint: .leading,
                                    endPoint: .trailing
                                )
                            )
                            .frame(width: max(0, geo.size.width * progress))
                    }
                }
                .frame(height: 7)

                HStack(spacing: 8) {
                    Button {
                        if bake.status == .running {
                            store.pauseTimer()
                        } else {
                            store.startOrResumeTimer()
                        }
                    } label: {
                        HStack(spacing: 6) {
                            Image(systemName: bake.status == .running ? "pause.fill" : "play.fill")
                                .font(.caption)
                            Text(bake.status == .running ? store.strings.btnPause : store.strings.btnResume)
                                .font(.footnote.weight(.bold))
                        }
                        .foregroundStyle(bake.status == .paused ? palette.success : palette.accent)
                        .frame(maxWidth: .infinity)
                        .frame(height: 38)
                        .background(
                            bake.status == .paused ? palette.successSoft : palette.accentSoft,
                            in: RoundedRectangle(cornerRadius: 10)
                        )
                    }

                    Button {
                        store.resetAutolyseTimer()
                    } label: {
                        HStack(spacing: 4) {
                            Image(systemName: "arrow.clockwise")
                                .font(.caption)
                            Text(store.strings.btnReset)
                                .font(.footnote.weight(.semibold))
                        }
                        .foregroundStyle(palette.textMuted)
                        .padding(.horizontal, 12)
                        .frame(height: 38)
                        .background(palette.surfaceWarm, in: RoundedRectangle(cornerRadius: 10))
                    }
                }
            }
        }
    }

    private func commitFlourInput() {
        guard flourInputDirty else {
            flourInputText = String(bake.flourGrams)
            return
        }
        flourInputDirty = false
        let trimmed = flourInputText.trimmingCharacters(in: .whitespacesAndNewlines)
        if let parsed = Int(trimmed) {
            let clamped = ScalingCalculator.clampFlourGrams(parsed)
            flourInputText = String(clamped)
            store.setFlourGrams(clamped)
        } else {
            flourInputText = String(bake.flourGrams)
        }
    }

    private func presetLabelForId(_ presetId: String) -> String {
        if let preset = FlourMixPreset.fromId(presetId) {
            return store.strings.presetLabel(preset)
        }
        return store.strings.presetCustom
    }

    private func formatHydrationPct(_ hydrationPct: Double) -> String {
        let rounded = (hydrationPct * 10.0).rounded() / 10.0
        if rounded.truncatingRemainder(dividingBy: 1.0) == 0 {
            return String(Int(rounded))
        }
        return String(format: "%.1f", rounded)
    }

    private func formatTempC(_ tempC: Double) -> String {
        let rounded = (tempC * 10.0).rounded() / 10.0
        if rounded.truncatingRemainder(dividingBy: 1.0) == 0 {
            return "\(Int(rounded))°C"
        }
        return String(format: "%.1f°C", rounded)
    }
}

private struct PrepInfoSheet: View {
    @Bindable var store: AppStateStore
    let palette: CrumbPalette
    let calculatedIng: ScaledIngredients
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        let bake = store.activeBake
        let mixingSteps = ScalingCalculator.scaledRecipeSteps(
            flourGrams: bake.flourGrams,
            loafCount: bake.loafCount,
            lang: store.state.lang,
            flourMix: bake.flourMix,
            ambientTempC: bake.ambientTempC
        ).filter { $0.num <= 3 }

        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 10) {
                    Text(
                        store.strings.prepFlourTip(
                            whiteG: calculatedIng.whiteWheatGrams,
                            wholeG: calculatedIng.wholemealGrams,
                            ryeG: calculatedIng.ryeGrams
                        )
                    )
                    .font(.footnote)
                    .foregroundStyle(palette.text)

                    Text(store.strings.seedSoakerTip)
                        .font(.footnote)
                        .foregroundStyle(palette.textMuted)

                    Text(
                        store.strings.prepStarterTip(
                            minStarterG: calculatedIng.morningMatureStarterMinGrams,
                            maxStarterG: calculatedIng.morningMatureStarterMaxGrams,
                            waterG: calculatedIng.morningWaterGrams,
                            flourG: calculatedIng.morningFlourGrams
                        )
                    )
                    .font(.footnote)
                    .foregroundStyle(palette.textMuted)

                    Text(store.strings.ambientTempTip)
                        .font(.footnote)
                        .foregroundStyle(palette.textMuted)

                    Divider().overlay(palette.divider)

                    Text(store.strings.prepMixingTitle)
                        .font(.subheadline.weight(.bold))
                        .foregroundStyle(palette.text)

                    ForEach(mixingSteps) { step in
                        HStack(alignment: .top, spacing: 10) {
                            Text("\(step.num)")
                                .font(.system(size: 11, weight: .heavy))
                                .foregroundStyle(palette.accent)
                                .frame(width: 22, height: 22)
                                .background(palette.accentSoft, in: Circle())

                            VStack(alignment: .leading, spacing: 2) {
                                Text(step.title(store.state.lang))
                                    .font(.caption.weight(.bold))
                                    .foregroundStyle(palette.text)
                                Text(step.body(store.state.lang))
                                    .font(.caption)
                                    .foregroundStyle(palette.textMuted)
                            }
                        }
                    }
                }
                .padding(16)
            }
            .background(palette.background.ignoresSafeArea())
            .navigationTitle(store.strings.prepTipsTitle)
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
