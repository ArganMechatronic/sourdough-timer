import SwiftUI
import Charts
import CrumbCore

struct StatsView: View {
    @Bindable var store: AppStateStore
    let palette: CrumbPalette

    var body: some View {
        ScrollView {
            LazyVStack(alignment: .leading, spacing: 0) {
                HStack {
                    Text(store.strings.statsTitle)
                        .font(.title2.bold())
                        .foregroundStyle(palette.text)
                    Spacer()
                    Button {
                        Task { await store.fetchStats() }
                    } label: {
                        Image(systemName: "arrow.clockwise")
                            .foregroundStyle(palette.accent)
                    }
                }
                .padding(16)

                Divider().overlay(palette.divider)

                if store.isLoadingStats && store.stats == nil {
                    ProgressView()
                        .padding(32)
                        .frame(maxWidth: .infinity)
                } else if let err = store.statsError, store.stats == nil {
                    VStack(alignment: .leading, spacing: 10) {
                        Text(err)
                            .font(.subheadline)
                            .foregroundStyle(palette.alert)
                        Button(store.state.lang == .fr ? "Réessayer" : "Retry") {
                            Task { await store.fetchStats() }
                        }
                        .buttonStyle(CrumbTonalButtonStyle(bg: palette.accent, fg: palette.onAccent))
                    }
                    .padding(16)
                } else if let stats = store.stats {
                    statsContent(stats)
                } else {
                    Text(
                        store.state.lang == .fr
                            ? "Synchronisez une cuisson pour voir vos statistiques."
                            : "Sync a bake to view your statistics."
                    )
                    .font(.subheadline)
                    .foregroundStyle(palette.textMuted)
                    .padding(16)
                }
            }
            .padding(.bottom, 24)
        }
        .background(palette.background)
        .task {
            if store.stats == nil {
                await store.fetchStats()
            }
        }
    }

    @ViewBuilder
    private func statsContent(_ stats: BakeStatsResponse) -> some View {
        // KPI Summary Grid (flat, divider-separated)
        LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible())], spacing: 12) {
            kpiCell(
                title: store.strings.statsTotalBatches,
                value: "\(stats.totalBatches ?? stats.totalBakes)"
            )
            kpiCell(
                title: store.strings.statsTotalLoaves,
                value: "\(stats.totalLoaves)"
            )
            kpiCell(
                title: store.strings.statsTotalFlour,
                value: "\(stats.totalFlourGrams)g"
            )
            kpiCell(
                title: store.strings.statsAvgHydration,
                value: String(format: "%.1f%%", stats.avgHydrationPct)
            )
            kpiCell(
                title: store.strings.statsAvgBulk,
                value: ScalingCalculator.formatDurationCompact(Int((stats.avgBulkMinutes ?? 0).rounded()))
            )
            kpiCell(
                title: store.strings.statsAvgColdProof,
                value: ScalingCalculator.formatDurationCompact(Int((stats.avgColdProofMinutes ?? 0).rounded()))
            )
        }
        .padding(16)

        Divider().overlay(palette.divider)

        // Cadence & Streaks + Single vs Multi-loaf + Hydration Sweet Spot
        VStack(alignment: .leading, spacing: 10) {
            if let cadence = stats.cadence {
                HStack {
                    Text(store.strings.statsWeeklyStreak)
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(palette.text)
                    Spacer()
                    Text("\(cadence.currentWeeklyStreak)w (best \(cadence.longestWeeklyStreak)w) • 30d: \(cadence.loavesLast30Days)")
                        .font(.subheadline.monospacedDigit())
                        .foregroundStyle(palette.accent)
                }
            }
            if let split = stats.singleVsMultiLoaf {
                HStack {
                    Text(store.strings.statsSingleVsMulti)
                        .font(.subheadline)
                        .foregroundStyle(palette.text)
                    Spacer()
                    Text("\(split.singleLoafBatches) / \(split.multiLoafBatches)")
                        .font(.subheadline.monospacedDigit())
                        .foregroundStyle(palette.textMuted)
                }
            }
            if let sweet = stats.hydrationSweetSpot {
                HStack {
                    Text(store.strings.statsHydrationSweetSpot)
                        .font(.subheadline)
                        .foregroundStyle(palette.text)
                    Spacer()
                    Text(String(format: "%.1f%%–%.1f%% (top %.1f%%)", sweet.minPct, sweet.maxPct, sweet.mostCommonPct))
                        .font(.subheadline.monospacedDigit())
                        .foregroundStyle(palette.textMuted)
                }
            }
        }
        .padding(16)

        if let weekly = stats.weeklyLoafOutput, !weekly.isEmpty {
            Divider().overlay(palette.divider)
            VStack(alignment: .leading, spacing: 8) {
                Text(store.state.lang == .fr ? "Pains par semaine" : "Weekly Loaf Output")
                    .font(.headline)
                    .foregroundStyle(palette.text)

                Chart(weekly) { point in
                    BarMark(
                        x: .value("Week", point.week),
                        y: .value("Loaves", point.loaves)
                    )
                    .foregroundStyle(palette.accent)
                }
                .frame(height: 160)
            }
            .padding(16)
        }

        if let dist = stats.coldProofDistribution {
            Divider().overlay(palette.divider)
            VStack(alignment: .leading, spacing: 8) {
                Text(store.strings.statsColdProofDist)
                    .font(.headline)
                    .foregroundStyle(palette.text)
                distributionRow("<8h", count: dist.under8h)
                distributionRow("8–16h", count: dist.optimal8_16h)
                distributionRow("16–24h", count: dist.optimal16_24h)
                distributionRow(">24h", count: dist.over24h)
            }
            .padding(16)
        }

        if !stats.recentSeries.isEmpty {
            Divider().overlay(palette.divider)
            VStack(alignment: .leading, spacing: 8) {
                Text(store.strings.statsRecentBakes)
                    .font(.headline)
                    .foregroundStyle(palette.text)
                ForEach(stats.recentSeries) { item in
                    HStack {
                        VStack(alignment: .leading, spacing: 2) {
                            Text(item.breadCooked)
                                .font(.subheadline.weight(.medium))
                                .foregroundStyle(palette.text)
                            Text("\(item.flourGrams)g • \(String(format: "%.0f%%", item.hydrationPct)) • \(item.loafCount) loaf")
                                .font(.caption)
                                .foregroundStyle(palette.textMuted)
                        }
                        Spacer()
                        Text(item.bakeStage)
                            .font(.caption)
                            .foregroundStyle(palette.accent)
                    }
                    .padding(.vertical, 4)
                    if item.bakeUuid != stats.recentSeries.last?.bakeUuid {
                        Divider().overlay(palette.divider)
                    }
                }
            }
            .padding(16)
        }
    }

    private func kpiCell(title: String, value: String) -> some View {
        VStack(alignment: .leading, spacing: 4) {
            Text(title)
                .font(.caption)
                .foregroundStyle(palette.textMuted)
            Text(value)
                .font(.title3.monospacedDigit().bold())
                .foregroundStyle(palette.text)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(12)
        .background(palette.surfaceWarm, in: RoundedRectangle(cornerRadius: 10))
    }

    private func distributionRow(_ label: String, count: Int) -> some View {
        HStack {
            Text(label)
                .font(.caption)
                .frame(width: 56, alignment: .leading)
                .foregroundStyle(palette.textMuted)
            GeometryReader { geo in
                let width = min(geo.size.width, CGFloat(max(0, count)) * 28.0)
                RoundedRectangle(cornerRadius: 4)
                    .fill(palette.accent)
                    .frame(width: max(4, width), height: 12)
            }
            .frame(height: 12)
            Text("\(count)")
                .font(.caption.monospacedDigit())
                .foregroundStyle(palette.text)
        }
    }
}
