import SwiftUI
import UIKit
import CrumbCore

typealias BakeSummaryItem = RecentBakeStat

struct StatsView: View {
    @Bindable var store: AppStateStore
    let palette: CrumbPalette
    let onBack: () -> Void

    @State private var selectedPhotoBake: RecentBakeStat?

    init(store: AppStateStore, palette: CrumbPalette, onBack: @escaping () -> Void = {}) {
        self.store = store
        self.palette = palette
        self.onBack = onBack
    }

    var body: some View {
        VStack(spacing: 0) {
            topBar
                .frame(maxWidth: 700)
                .padding(.horizontal, 16)

            Divider().overlay(palette.divider)

            ScrollView(.vertical, showsIndicators: true) {
                VStack(alignment: .leading, spacing: 0) {
                    if store.isLoadingStats && store.stats == nil {
                        loadingStateView
                    } else if let err = store.statsError, store.stats == nil {
                        offlineErrorView(message: err)
                    } else if let stats = store.stats {
                        if stats.totalBakes == 0 {
                            emptyStateView
                        } else {
                            StatsContentSections(
                                stats: stats,
                                lang: store.state.lang,
                                strings: store.strings,
                                palette: palette,
                                onViewPhoto: { selectedPhotoBake = $0 }
                            )
                        }
                    } else {
                        loadingStateView
                    }
                }
                .frame(maxWidth: 700, alignment: .leading)
                .padding(.horizontal, 16)
                .padding(.top, 8)
                .padding(.bottom, 28)
                .frame(maxWidth: .infinity)
            }
            .scrollDismissesKeyboard(.interactively)
        }
        .background(palette.background)
        .task {
            if store.stats == nil {
                await store.fetchStats()
            }
        }
        .sheet(item: $selectedPhotoBake) { bake in
            RemotePhotoViewerSheet(bake: bake, store: store, palette: palette)
        }
    }

    private var topBar: some View {
        ZStack {
            HStack {
                Button(action: onBack) {
                    Image(systemName: "chevron.left")
                        .font(.system(size: 18, weight: .semibold))
                        .foregroundStyle(palette.textMuted)
                        .frame(width: 40, height: 40)
                        .contentShape(Rectangle())
                }
                .accessibilityLabel(store.strings.statsBackDesc)
                Spacer()
                Button {
                    Task { await store.fetchStats() }
                } label: {
                    Image(systemName: "arrow.clockwise")
                        .font(.system(size: 17, weight: .semibold))
                        .foregroundStyle(palette.textMuted)
                        .frame(width: 40, height: 40)
                        .contentShape(Rectangle())
                }
                .accessibilityLabel(store.strings.statsRefreshDesc)
            }

            Text(store.strings.statsTitle)
                .font(.title3.weight(.bold))
                .foregroundStyle(palette.text)
        }
        .padding(.vertical, 4)
    }

    private var loadingStateView: some View {
        VStack(spacing: 12) {
            ProgressView()
                .tint(palette.accent)
            Text(store.strings.statsLoading)
                .font(.subheadline)
                .foregroundStyle(palette.textMuted)
        }
        .frame(maxWidth: .infinity)
        .padding(32)
    }

    private func offlineErrorView(message: String) -> some View {
        VStack(spacing: 10) {
            Image(systemName: "icloud.slash")
                .font(.system(size: 28))
                .foregroundStyle(palette.alert)
            Text(store.strings.statsOfflineTitle)
                .font(.headline)
                .foregroundStyle(palette.alert)
            Text(store.state.serverBaseUrl)
                .font(.caption.weight(.semibold))
                .foregroundStyle(palette.text)
            Text(message)
                .font(.caption)
                .foregroundStyle(palette.textMuted)
                .multilineTextAlignment(.center)
            Button {
                Task { await store.fetchStats() }
            } label: {
                HStack(spacing: 6) {
                    Image(systemName: "arrow.clockwise")
                        .font(.subheadline.weight(.bold))
                    Text(store.strings.statsRetryBtn)
                        .font(.subheadline.weight(.bold))
                }
                .foregroundStyle(palette.accent)
                .padding(.horizontal, 18)
                .padding(.vertical, 10)
                .background(palette.accentSoft, in: RoundedRectangle(cornerRadius: 10))
            }
        }
        .frame(maxWidth: .infinity)
        .padding(24)
    }

    private var emptyStateView: some View {
        VStack(spacing: 10) {
            Image(systemName: "chart.bar")
                .font(.system(size: 30))
                .foregroundStyle(palette.textMuted)
            Text(store.strings.statsEmptyTitle)
                .font(.headline)
                .foregroundStyle(palette.text)
            Text(store.strings.statsEmptyDesc)
                .font(.caption)
                .foregroundStyle(palette.textMuted)
                .multilineTextAlignment(.center)
        }
        .frame(maxWidth: .infinity)
        .padding(28)
    }
}

struct StatsContentSections: View {
    let stats: BakeStatsResponse
    let lang: AppLanguage
    let strings: CrumbStrings
    let palette: CrumbPalette
    var onViewPhoto: ((RecentBakeStat) -> Void)? = nil

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            kpiSummarySection
            Divider().overlay(palette.divider)

            if let cadence = stats.cadence {
                cadenceAndStreaksSection(cadence)
                Divider().overlay(palette.divider)
            }

            if let weeks = stats.weeklyLoafOutput, !weeks.isEmpty {
                weeklyLoafOutputSection(weeks)
                Divider().overlay(palette.divider)
            }

            flourWeightBarChartSection
            Divider().overlay(palette.divider)

            if (stats.fermentationVelocityPoints?.isEmpty == false) || stats.coldProofDistribution != nil {
                fermentationAndColdProofSection
                Divider().overlay(palette.divider)
            }

            flourMixBreakdownSection
            Divider().overlay(palette.divider)

            batchAndOutcomeSection

            if !stats.recentSeries.isEmpty {
                Divider().overlay(palette.divider)
                recentBakesSection
            }
        }
    }

    // MARK: - 1. KPI Summary (3x2)

    private var kpiSummarySection: some View {
        let completedLoaves = stats.completedLoaves ?? stats.completedBakes
        let totalBatches = stats.totalBatches ?? stats.totalBakes
        let sweetSpot = stats.hydrationSweetSpot
        let hydrationSub: String? = (sweetSpot != nil && (sweetSpot?.maxPct ?? 0) > 0)
            ? "\(Self.formatOneDecimal(sweetSpot!.minPct))–\(Self.formatOneDecimal(sweetSpot!.maxPct))%"
            : nil
        let bulkSub: String = {
            if let avgTemp = stats.avgAmbientTempC {
                return "\(strings.statsAvgTempLabel): \(Self.formatOneDecimal(avgTemp))°C"
            }
            return "\(strings.statsAvgColdProofLabel): \(Self.formatPrepMinutes(stats.avgColdProofMinutes ?? 0))"
        }()

        return VStack(alignment: .leading, spacing: 12) {
            HStack(alignment: .top, spacing: 12) {
                kpiCell(
                    label: strings.statsKpiTotalBakes,
                    value: "\(stats.completedBakes) / \(stats.totalBakes)",
                    sub: "\(completedLoaves) / \(stats.totalLoaves) \(strings.statsLoavesLabel)"
                )
                kpiCell(
                    label: strings.statsBatchesLabel,
                    value: "\(totalBatches)",
                    sub: "\(completedLoaves) \(strings.statsCompletedLoavesLabel.lowercased())"
                )
            }
            Divider().overlay(palette.divider)
            HStack(alignment: .top, spacing: 12) {
                kpiCell(
                    label: strings.statsKpiTotalFlour,
                    value: Self.formatFlourWeight(stats.totalFlourGrams),
                    sub: Self.formatFlourWeight(stats.totalDoughWeightGrams)
                )
                kpiCell(
                    label: strings.statsKpiAvgHydration,
                    value: "\(Self.formatOneDecimal(stats.avgHydrationPct))%",
                    sub: hydrationSub
                )
            }
            Divider().overlay(palette.divider)
            HStack(alignment: .top, spacing: 12) {
                kpiCell(
                    label: strings.statsKpiAvgPrep,
                    value: Self.formatPrepMinutes(stats.avgPrepTimeMinutes),
                    sub: "\(strings.statsAvgBakeLabel): \(Self.formatPrepMinutes(stats.avgBakeMinutes ?? 0))"
                )
                kpiCell(
                    label: strings.statsAvgBulkLabel,
                    value: Self.formatPrepMinutes(stats.avgBulkMinutes ?? 0),
                    sub: bulkSub
                )
            }
        }
        .padding(.horizontal, 4)
        .padding(.vertical, 16)
    }

    private func kpiCell(label: String, value: String, sub: String?) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(label)
                .font(.caption)
                .foregroundStyle(palette.textMuted)
                .lineLimit(1)
            Text(value)
                .font(.title2.weight(.heavy).monospacedDigit())
                .foregroundStyle(palette.text)
                .lineLimit(1)
            if let sub, !sub.isEmpty {
                Text(sub)
                    .font(.caption.monospacedDigit())
                    .foregroundStyle(palette.accent)
                    .lineLimit(1)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }

    // MARK: - 2. Cadence & Streaks

    private func cadenceAndStreaksSection(_ cadence: CadenceStats) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            Text(strings.statsCadenceTitle)
                .font(.headline)
                .foregroundStyle(palette.text)

            HStack(spacing: 8) {
                metricPill(
                    label: strings.statsLast7DaysLabel,
                    value: "\(cadence.bakesLast7Days)"
                )
                metricPill(
                    label: strings.statsLast30DaysLabel,
                    value: "\(cadence.bakesLast30Days) (\(cadence.loavesLast30Days))"
                )
            }

            HStack(spacing: 8) {
                metricPill(
                    label: strings.statsCurrentStreakLabel,
                    value: "\(cadence.currentWeeklyStreak)w",
                    accentHighlight: cadence.currentWeeklyStreak > 0
                )
                metricPill(
                    label: strings.statsLongestStreakLabel,
                    value: "\(cadence.longestWeeklyStreak)w"
                )
            }
        }
        .padding(.horizontal, 4)
        .padding(.vertical, 16)
    }

    private func metricPill(label: String, value: String, accentHighlight: Bool = false) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(label)
                .font(.caption)
                .foregroundStyle(palette.textMuted)
                .lineLimit(1)
            Text(value)
                .font(.headline.weight(.heavy).monospacedDigit())
                .foregroundStyle(accentHighlight ? palette.accent : palette.text)
                .lineLimit(1)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(.horizontal, 12)
        .padding(.vertical, 10)
        .background(
            accentHighlight ? palette.accentSoft : palette.surfaceWarm,
            in: RoundedRectangle(cornerRadius: 10)
        )
    }

    // MARK: - 3. Weekly Loaf Output

    private func weeklyLoafOutputSection(_ weeks: [WeeklyLoafOutput]) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            Text(strings.statsWeeklyOutputTitle)
                .font(.headline)
                .foregroundStyle(palette.text)

            Canvas { context, size in
                let chartTop: CGFloat = 8
                let chartBottom = size.height - 6
                let chartHeight = max(1, chartBottom - chartTop)

                for frac in [0.0, 0.5, 1.0] {
                    let y = chartBottom - chartHeight * frac
                    var line = Path()
                    line.move(to: CGPoint(x: 0, y: y))
                    line.addLine(to: CGPoint(x: size.width, y: y))
                    context.stroke(line, with: .color(palette.divider), lineWidth: 1)
                }

                guard !weeks.isEmpty else { return }
                let maxLoaves = CGFloat(max(1, weeks.map(\.loaves).max() ?? 1))
                let slotWidth = size.width / CGFloat(max(1, weeks.count))
                let barWidth = min(36, max(6, slotWidth * 0.55))

                for (idx, wk) in weeks.enumerated() {
                    let ratio = min(1, max(0, CGFloat(max(0, wk.loaves)) / maxLoaves))
                    let barHeight = max(wk.loaves > 0 ? 4 : 0, chartHeight * ratio)
                    let x = CGFloat(idx) * slotWidth + (slotWidth - barWidth) / 2
                    let y = chartBottom - barHeight
                    if barHeight > 0 {
                        let rect = CGRect(x: x, y: y, width: barWidth, height: barHeight)
                        context.fill(
                            Path(roundedRect: rect, cornerRadius: 4),
                            with: .color(palette.success)
                        )
                    }
                }
            }
            .frame(height: 110)

            if let first = weeks.first {
                HStack {
                    Text(first.week)
                        .font(.caption.monospacedDigit())
                        .foregroundStyle(palette.textMuted)
                    Spacer()
                    if weeks.count > 1, let last = weeks.last {
                        Text(last.week)
                            .font(.caption.monospacedDigit())
                            .foregroundStyle(palette.textMuted)
                    }
                }
            }
        }
        .padding(.horizontal, 4)
        .padding(.vertical, 16)
    }

    // MARK: - 4. Flour Weight per Bake

    private var flourWeightBarChartSection: some View {
        let series = Array(stats.recentSeries.prefix(12).reversed())
        let avgFlour = CGFloat(stats.avgFlourGrams)

        return VStack(alignment: .leading, spacing: 12) {
            HStack(alignment: .center) {
                VStack(alignment: .leading, spacing: 2) {
                    Text(strings.statsChartFlourTitle)
                        .font(.headline)
                        .foregroundStyle(palette.text)
                    Text(strings.statsChartFlourSub)
                        .font(.caption)
                        .foregroundStyle(palette.textMuted)
                }
                Spacer()
                if !series.isEmpty {
                    Text("\(strings.statsAvgLabel) \(Int(stats.avgFlourGrams.rounded()))g")
                        .font(.caption.weight(.bold).monospacedDigit())
                        .foregroundStyle(palette.accent)
                }
            }

            Canvas { context, size in
                let chartTop: CGFloat = 8
                let chartBottom = size.height - 6
                let chartHeight = max(1, chartBottom - chartTop)

                for frac in [0.0, 0.25, 0.5, 0.75, 1.0] {
                    let y = chartBottom - chartHeight * frac
                    var line = Path()
                    line.move(to: CGPoint(x: 0, y: y))
                    line.addLine(to: CGPoint(x: size.width, y: y))
                    context.stroke(
                        line,
                        with: .color(palette.divider),
                        lineWidth: frac == 0 ? 1.25 : 0.75
                    )
                }

                guard !series.isEmpty else { return }
                let maxFlour = CGFloat(max(1, series.map(\.flourGrams).max() ?? 1))
                let slotWidth = size.width / CGFloat(max(1, series.count))
                let barWidth = min(48, max(6, slotWidth * 0.56))

                if avgFlour > 0 {
                    let avgRatio = min(1, max(0, avgFlour / maxFlour))
                    let avgY = chartBottom - chartHeight * avgRatio
                    var avgPath = Path()
                    avgPath.move(to: CGPoint(x: 0, y: avgY))
                    avgPath.addLine(to: CGPoint(x: size.width, y: avgY))
                    context.stroke(
                        avgPath,
                        with: .color(palette.accentLight),
                        style: StrokeStyle(lineWidth: 1.5, dash: [6, 5])
                    )
                }

                for (idx, item) in series.enumerated() {
                    let ratio = min(1, max(0, CGFloat(max(0, item.flourGrams)) / maxFlour))
                    let barHeight = max(item.flourGrams > 0 ? 4 : 0, chartHeight * ratio)
                    let x = CGFloat(idx) * slotWidth + (slotWidth - barWidth) / 2
                    let y = chartBottom - barHeight
                    if barHeight > 0 {
                        let rect = CGRect(x: x, y: y, width: barWidth, height: barHeight)
                        context.fill(
                            Path(roundedRect: rect, cornerRadius: 5),
                            with: .color(palette.accent)
                        )
                    }
                }
            }
            .frame(height: 150)

            if let first = series.first {
                HStack {
                    Text(String(first.cookedDate.prefix(10)))
                        .font(.caption.monospacedDigit())
                        .foregroundStyle(palette.textMuted)
                    Spacer()
                    if series.count > 1, let last = series.last {
                        Text(String(last.cookedDate.prefix(10)))
                            .font(.caption.monospacedDigit())
                            .foregroundStyle(palette.textMuted)
                    }
                }
            }
        }
        .padding(.horizontal, 4)
        .padding(.vertical, 16)
    }

    // MARK: - 5. Fermentation Velocity & Cold Proof Window

    private var fermentationAndColdProofSection: some View {
        let pts = stats.fermentationVelocityPoints ?? []
        let dist = stats.coldProofDistribution

        return VStack(alignment: .leading, spacing: 14) {
            if !pts.isEmpty {
                Text(strings.statsFermentationTitle)
                    .font(.headline)
                    .foregroundStyle(palette.text)

                let temps = pts.compactMap(\.ambientTempC)
                let minTemp = CGFloat(temps.min() ?? 16.0)
                let maxTemp = CGFloat(max(Double(minTemp) + 1.0, temps.max() ?? 28.0))
                let maxBulk = CGFloat(max(1, pts.map(\.bulkMinutes).max() ?? 1))

                Canvas { context, size in
                    var bottomAxis = Path()
                    bottomAxis.move(to: CGPoint(x: 0, y: size.height - 6))
                    bottomAxis.addLine(to: CGPoint(x: size.width, y: size.height - 6))
                    context.stroke(bottomAxis, with: .color(palette.divider), lineWidth: 1)

                    var topAxis = Path()
                    topAxis.move(to: CGPoint(x: 0, y: 6))
                    topAxis.addLine(to: CGPoint(x: size.width, y: 6))
                    context.stroke(topAxis, with: .color(palette.divider), lineWidth: 0.75)

                    for (idx, pt) in pts.enumerated() {
                        let xFrac: CGFloat
                        if let t = pt.ambientTempC {
                            xFrac = min(0.95, max(0.05, (CGFloat(t) - minTemp) / (maxTemp - minTemp)))
                        } else {
                            xFrac = (CGFloat(idx) + 0.5) / CGFloat(max(1, pts.count))
                        }
                        let yFrac = min(0.95, max(0.08, CGFloat(pt.bulkMinutes) / maxBulk))
                        let cx = xFrac * size.width
                        let cy = (size.height - 8) - yFrac * (size.height - 16)
                        let circleRect = CGRect(x: cx - 5, y: cy - 5, width: 10, height: 10)
                        context.fill(
                            Path(ellipseIn: circleRect),
                            with: .color(palette.accent.opacity(0.85))
                        )
                    }
                }
                .frame(height: 100)

                VStack(spacing: 4) {
                    ForEach(pts.prefix(4)) { pt in
                        let tempTxt = pt.ambientTempC.map { "\(Self.formatOneDecimal($0))°C" } ?? "—"
                        HStack {
                            Text("\(Self.statsPresetLabel(pt.presetId, strings: strings)) • \(String(pt.cookedDate.prefix(10)))")
                                .font(.caption)
                                .foregroundStyle(palette.textMuted)
                                .lineLimit(1)
                            Spacer()
                            Text("\(tempTxt) • \(Self.formatPrepMinutes(Double(pt.bulkMinutes))) • \(Self.formatOneDecimal(pt.hydrationPct))%")
                                .font(.caption.weight(.bold).monospacedDigit())
                                .foregroundStyle(palette.text)
                        }
                    }
                }

                if dist != nil {
                    Divider().overlay(palette.divider)
                }
            }

            if let dist {
                let distTotal = max(1, dist.under8h + dist.optimal8_16h + dist.optimal16_24h + dist.over24h)
                let buckets: [(String, Int, Color)] = [
                    (strings.statsColdUnder8h, dist.under8h, palette.info),
                    (strings.statsCold8To16h, dist.optimal8_16h, palette.success),
                    (strings.statsCold16To24h, dist.optimal16_24h, palette.accent),
                    (strings.statsColdOver24h, dist.over24h, palette.alert)
                ]

                Text(strings.statsColdProofDistTitle)
                    .font(.headline)
                    .foregroundStyle(palette.text)

                VStack(spacing: 8) {
                    ForEach(Array(buckets.enumerated()), id: \.offset) { _, bucket in
                        let (label, count, color) = bucket
                        let ratio = min(1.0, max(0.04, CGFloat(count) / CGFloat(distTotal)))
                        HStack(spacing: 10) {
                            Text(label)
                                .font(.caption.weight(.medium))
                                .foregroundStyle(palette.text)
                                .frame(width: 56, alignment: .leading)

                            GeometryReader { geo in
                                ZStack(alignment: .leading) {
                                    Capsule()
                                        .fill(palette.surfaceWarm)
                                    if count > 0 {
                                        Capsule()
                                            .fill(color)
                                            .frame(width: max(8, geo.size.width * ratio))
                                    }
                                }
                            }
                            .frame(height: 10)

                            Text("\(count)")
                                .font(.caption.weight(.bold).monospacedDigit())
                                .foregroundStyle(palette.textMuted)
                                .frame(width: 24, alignment: .trailing)
                        }
                    }
                }
            }
        }
        .padding(.horizontal, 4)
        .padding(.vertical, 16)
    }

    // MARK: - 6. Flour & Seed Mix Breakdown

    private var flourMixBreakdownSection: some View {
        let totals = stats.flourMixTotals
        var segments: [(label: String, grams: Double, color: Color)] = [
            (strings.flourWhiteLabel, max(0, totals.whiteWheatGrams), palette.accent),
            (strings.flourWholemealLabel, max(0, totals.wholemealGrams), palette.accentLight),
            (strings.flourRyeLabel, max(0, totals.ryeGrams), palette.info)
        ]
        if totals.speltGrams > 0 {
            segments.append((strings.flourSpeltLabel, totals.speltGrams, palette.success))
        }
        if totals.seedGrams > 0 {
            segments.append((strings.seedsLabel, totals.seedGrams, palette.alert))
        }
        let totalMixGrams = segments.reduce(0.0) { $0 + $1.grams }

        return VStack(alignment: .leading, spacing: 12) {
            VStack(alignment: .leading, spacing: 2) {
                Text(strings.statsChartMixTitle)
                    .font(.headline)
                    .foregroundStyle(palette.text)
                Text(strings.statsChartMixSub)
                    .font(.caption)
                    .foregroundStyle(palette.textMuted)
            }

            Canvas { context, size in
                if totalMixGrams <= 0 {
                    context.fill(Path(CGRect(origin: .zero, size: size)), with: .color(palette.surfaceWarm))
                    return
                }
                let active = segments.filter { $0.grams > 0 }
                var cursorX: CGFloat = 0
                for (idx, seg) in active.enumerated() {
                    let segWidth: CGFloat = (idx == active.count - 1)
                        ? max(0, size.width - cursorX)
                        : CGFloat(seg.grams / totalMixGrams) * size.width
                    if segWidth > 0 {
                        context.fill(
                            Path(CGRect(x: cursorX, y: 0, width: segWidth, height: size.height)),
                            with: .color(seg.color)
                        )
                        cursorX += segWidth
                    }
                }
            }
            .frame(height: 16)
            .clipShape(Capsule())

            VStack(spacing: 6) {
                ForEach(Array(segments.enumerated()), id: \.offset) { _, seg in
                    let pct = totalMixGrams > 0 ? Int(((seg.grams / totalMixGrams) * 100.0).rounded()) : 0
                    HStack(spacing: 8) {
                        Circle()
                            .fill(seg.color)
                            .frame(width: 10, height: 10)
                        Text(seg.label)
                            .font(.caption.weight(.medium))
                            .foregroundStyle(palette.text)
                        Spacer()
                        Text("\(Int(seg.grams.rounded()))g • \(pct)%")
                            .font(.caption.weight(.bold).monospacedDigit())
                            .foregroundStyle(palette.textMuted)
                    }
                }
            }
        }
        .padding(.horizontal, 4)
        .padding(.vertical, 16)
    }

    // MARK: - 7. Single vs Multi-Loaf & Outcomes

    private var batchAndOutcomeSection: some View {
        let split = stats.singleVsMultiLoaf
        let sweet = stats.hydrationSweetSpot
        let outcomes = stats.outcomeBreakdown ?? []

        return VStack(alignment: .leading, spacing: 12) {
            Text(strings.statsSingleVsMultiTitle)
                .font(.headline)
                .foregroundStyle(palette.text)

            HStack(spacing: 8) {
                metricPill(
                    label: strings.statsSingleBatchesLabel,
                    value: "\(split?.singleLoafBatches ?? 0)"
                )
                metricPill(
                    label: strings.statsMultiBatchesLabel,
                    value: "\(split?.multiLoafBatches ?? 0)"
                )
                metricPill(
                    label: strings.statsHydrationSweetSpotTitle,
                    value: "\(Self.formatOneDecimal(sweet?.mostCommonPct ?? stats.avgHydrationPct))%"
                )
            }

            if !outcomes.isEmpty {
                Divider().overlay(palette.divider)
                Text(strings.statsOutcomesTitle)
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(palette.text)

                StatsFlowLayout(spacing: 8) {
                    ForEach(outcomes.prefix(4)) { outcome in
                        Text("\(outcome.outcome) (\(outcome.count))")
                            .font(.caption.weight(.semibold).monospacedDigit())
                            .foregroundStyle(palette.text)
                            .padding(.horizontal, 10)
                            .padding(.vertical, 5)
                            .background(palette.surfaceWarm, in: Capsule())
                    }
                }
            }
        }
        .padding(.horizontal, 4)
        .padding(.vertical, 16)
    }

    // MARK: - 8. Recent Bakes

    private var recentBakesSection: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text(strings.statsRecentBakesTitle)
                .font(.headline)
                .foregroundStyle(palette.text)

            ForEach(Array(stats.recentSeries.enumerated()), id: \.element.id) { idx, bake in
                HStack(spacing: 10) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(bake.breadCooked)
                            .font(.subheadline.weight(.semibold))
                            .foregroundStyle(palette.text)
                            .lineLimit(1)
                        let presetName = Self.statsPresetLabel(bake.presetId, strings: strings)
                        let dateText = String(bake.cookedDate.prefix(10))
                        Text("\(presetName) • \(bake.flourGrams)g • \(Self.formatOneDecimal(bake.hydrationPct))% • \(dateText)")
                            .font(.caption.monospacedDigit())
                            .foregroundStyle(palette.textMuted)
                            .lineLimit(1)
                    }

                    Spacer()

                    if bake.hasPhoto, let onViewPhoto {
                        Button {
                            onViewPhoto(bake)
                        } label: {
                            Image(systemName: "camera.fill")
                                .font(.system(size: 16))
                                .foregroundStyle(palette.accent)
                                .frame(width: 36, height: 36)
                                .contentShape(Rectangle())
                        }
                        .accessibilityLabel(strings.statsViewPhotoDesc)
                    }
                }
                .padding(.vertical, 4)

                if idx < stats.recentSeries.count - 1 {
                    Divider().overlay(palette.divider)
                }
            }
        }
        .padding(.horizontal, 4)
        .padding(.vertical, 16)
    }

    // MARK: - Formatting Helpers

    static func statsPresetLabel(_ presetId: String, strings: CrumbStrings) -> String {
        switch presetId {
        case FlourMixPreset.classicCountry.id: return strings.presetClassic
        case FlourMixPreset.tartineCountry.id: return strings.presetTartine
        case FlourMixPreset.wholemealHearth.id: return strings.presetWholemeal
        case FlourMixPreset.ryeWheat.id: return strings.presetRye
        case FlourMixPreset.seededMultigrain.id: return strings.presetSeeded
        default: return strings.presetCustom
        }
    }

    static func formatFlourWeight(_ grams: Int) -> String {
        if grams >= 1000 {
            return String(format: "%.1f kg", Double(grams) / 1000.0)
        }
        return "\(grams)g"
    }

    static func formatOneDecimal(_ value: Double) -> String {
        let safe = value.isFinite ? value : 0.0
        let rounded = (safe * 10.0).rounded() / 10.0
        if rounded.truncatingRemainder(dividingBy: 1.0) == 0.0 {
            return "\(Int(rounded))"
        }
        return String(format: "%.1f", rounded)
    }

    static func formatPrepMinutes(_ minutes: Double) -> String {
        let safeMin = minutes.isFinite ? max(0, Int(minutes.rounded())) : 0
        let h = safeMin / 60
        let m = safeMin % 60
        return h > 0 ? "\(h)h \(m)m" : "\(m)m"
    }
}

private struct RemotePhotoViewerSheet: View {
    let bake: RecentBakeStat
    @Bindable var store: AppStateStore
    let palette: CrumbPalette
    @Environment(\.dismiss) private var dismiss

    @State private var isLoading = true
    @State private var loadedImage: UIImage?
    @State private var errorMessage: String?

    var body: some View {
        VStack(spacing: 12) {
            HStack {
                Text(bake.breadCooked)
                    .font(.headline)
                    .foregroundStyle(palette.text)
                    .lineLimit(1)
                Spacer()
                Button {
                    dismiss()
                } label: {
                    Image(systemName: "xmark")
                        .font(.subheadline.weight(.bold))
                        .foregroundStyle(palette.textMuted)
                        .frame(width: 32, height: 32)
                        .contentShape(Rectangle())
                }
                .accessibilityLabel(store.strings.closeBtn)
            }

            Divider().overlay(palette.divider)

            ZStack {
                RoundedRectangle(cornerRadius: 12)
                    .fill(palette.surfaceWarm)

                if isLoading {
                    ProgressView()
                        .tint(palette.accent)
                } else if let loadedImage {
                    Image(uiImage: loadedImage)
                        .resizable()
                        .scaledToFit()
                        .clipShape(RoundedRectangle(cornerRadius: 12))
                } else {
                    Text(errorMessage ?? store.strings.photoLoadError)
                        .font(.caption)
                        .foregroundStyle(palette.alert)
                        .multilineTextAlignment(.center)
                        .padding(16)
                }
            }
            .frame(maxWidth: .infinity, minHeight: 280, maxHeight: 420)

            Spacer(minLength: 0)
        }
        .padding(16)
        .background(palette.background.ignoresSafeArea())
        .presentationDetents([.medium, .large])
        .task(id: bake.bakeUuid) {
            isLoading = true
            loadedImage = nil
            errorMessage = nil
            let path = (bake.primaryPhotoUrl?.isEmpty == false)
                ? bake.primaryPhotoUrl!
                : "/api/v1/bakes/\(bake.bakeUuid)/photo"
            do {
                let data = try await store.fetchBakePhotoBytes(pathOrUrl: path)
                if let img = UIImage(data: data) {
                    loadedImage = img
                } else {
                    errorMessage = store.strings.photoDecodeError
                }
            } catch {
                let msg = error.localizedDescription
                errorMessage = msg.isEmpty ? store.strings.photoLoadError : msg
            }
            isLoading = false
        }
    }
}

private struct StatsFlowLayout: Layout {
    var spacing: CGFloat = 8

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
