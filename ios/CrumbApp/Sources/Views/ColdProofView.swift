import SwiftUI
import CrumbCore

struct ColdProofView: View {
    @Bindable var store: AppStateStore
    let palette: CrumbPalette
    var onResetClick: (() -> Void)? = nil

    @State private var showInfoSheet = false

    private var bake: BakeSession { store.activeBake }
    private var ingredients: ScaledIngredients { bake.currentIngredients() }

    var body: some View {
        let elapsed = bake.fridgeElapsedMs(nowMs: store.nowMs)
        let inFridge = bake.fridgeStartTimestamp != nil && bake.status == .running
        let totalPrepMs = bake.totalBakePrepMs(nowMs: store.nowMs)
        let eightHoursMs: Int64 = 8 * 3_600_000
        let twentyFourHoursMs: Int64 = 24 * 3_600_000
        let progress = inFridge ? min(1.0, max(0.0, Double(elapsed) / Double(twentyFourHoursMs))) : 0.0

        let (pillBg, pillFg, statusText): (Color, Color, String) = {
            if !inFridge {
                return (palette.surfaceWarm, palette.textMuted, store.strings.secondShapingTitle)
            } else if elapsed < eightHoursMs {
                return (palette.infoSoft, palette.info, store.strings.coldProofStatusUnder)
            } else if elapsed <= twentyFourHoursMs {
                return (palette.successSoft, palette.success, store.strings.coldProofStatusOptimal)
            } else {
                return (palette.alertSoft, palette.alert, store.strings.coldProofStatusOver)
            }
        }()

        VStack(spacing: 12) {
            ZStack {
                Text(store.strings.coldProofTitle)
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

            if inFridge {
                HStack(spacing: 6) {
                    Image(systemName: "snowflake")
                        .font(.caption.weight(.bold))
                        .foregroundStyle(pillFg)
                    Text(statusText)
                        .font(.system(size: 11, weight: .bold))
                        .foregroundStyle(pillFg)
                }
                .padding(.horizontal, 12)
                .padding(.vertical, 6)
                .background(pillBg, in: Capsule())

                Text(store.strings.coldProofElapsedLabel.uppercased())
                    .font(.system(size: 11, weight: .bold))
                    .foregroundStyle(palette.textMuted)

                Text(TimeFormatting.formatHMS(elapsed))
                    .font(.system(size: 46, weight: .heavy).monospacedDigit())
                    .foregroundStyle(palette.text)

                GeometryReader { geo in
                    ZStack(alignment: .leading) {
                        Capsule()
                            .fill(palette.surfaceWarm)
                        Capsule()
                            .fill(pillFg)
                            .frame(width: max(0, geo.size.width * progress))
                    }
                }
                .frame(height: 12)

                if ingredients.loafCount > 1 {
                    Text(store.strings.fridgeLoavesBadge(ingredients.loafCount))
                        .font(.caption.monospacedDigit().weight(.semibold))
                        .foregroundStyle(palette.accent)

                    Button {
                        store.splitOneLoafToBaking()
                    } label: {
                        HStack(spacing: 8) {
                            Image(systemName: "flame.fill")
                                .font(.subheadline.weight(.bold))
                            Text(store.strings.bakeOneLoafLabel(remaining: ingredients.loafCount - 1))
                                .font(.subheadline.weight(.bold))
                        }
                        .foregroundStyle(palette.onAccent)
                        .frame(maxWidth: .infinity)
                        .frame(height: 54)
                        .background(palette.accent, in: RoundedRectangle(cornerRadius: 12))
                    }

                    Button {
                        store.proceedToBaking()
                    } label: {
                        Text(store.strings.bakeAllLoavesLabel(total: ingredients.loafCount))
                            .font(.footnote.weight(.medium))
                            .foregroundStyle(palette.textMuted)
                            .padding(.vertical, 4)
                    }
                } else {
                    Button {
                        store.proceedToBaking()
                    } label: {
                        HStack(spacing: 8) {
                            Image(systemName: "flame.fill")
                                .font(.subheadline.weight(.bold))
                            Text(store.strings.startBakingBtn)
                                .font(.subheadline.weight(.bold))
                        }
                        .foregroundStyle(palette.onAccent)
                        .frame(maxWidth: .infinity)
                        .frame(height: 54)
                        .background(palette.accent, in: RoundedRectangle(cornerRadius: 12))
                    }
                }
            } else {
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

                Button {
                    store.startColdProofChronometer()
                } label: {
                    HStack(spacing: 8) {
                        Image(systemName: "snowflake")
                            .font(.subheadline.weight(.bold))
                        Text(store.strings.putInFridgeBtn)
                            .font(.subheadline.weight(.bold))
                    }
                    .foregroundStyle(palette.onAccent)
                    .frame(maxWidth: .infinity)
                    .frame(height: 54)
                    .background(palette.accent, in: RoundedRectangle(cornerRadius: 12))
                }
            }

            Divider().overlay(palette.divider)

            HStack {
                Text(store.strings.totalPrepMeta(TimeFormatting.formatHMS(totalPrepMs)))
                    .font(.caption.monospacedDigit())
                    .foregroundStyle(palette.textMuted)
                Spacer()
                Button {
                    if let onResetClick {
                        onResetClick()
                    } else {
                        store.resetActiveBake()
                    }
                } label: {
                    Text(store.strings.btnReset)
                        .font(.footnote.weight(.medium))
                        .foregroundStyle(palette.textMuted)
                }
            }
        }
        .padding(.horizontal, 4)
        .padding(.vertical, 14)
        .sheet(isPresented: $showInfoSheet) {
            ColdProofInfoSheet(
                store: store,
                palette: palette,
                ingredients: ingredients,
                fridgeStartTimestamp: bake.fridgeStartTimestamp
            )
        }
    }
}

private struct ColdProofInfoSheet: View {
    @Bindable var store: AppStateStore
    let palette: CrumbPalette
    let ingredients: ScaledIngredients
    let fridgeStartTimestamp: Int64?
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    Text(store.strings.secondShapingDesc)
                        .font(.body)
                        .foregroundStyle(palette.text)

                    Text("• \(store.strings.secondShapingStep1(loaves: ingredients.loafCount, singleGrams: ingredients.singleLoafDoughWeightGrams))")
                        .font(.footnote)
                        .foregroundStyle(palette.textMuted)

                    Text("• \(store.strings.secondShapingStep2)")
                        .font(.footnote)
                        .foregroundStyle(palette.textMuted)

                    Divider().overlay(palette.divider)

                    Text(store.strings.coldProofWindowLabel)
                        .font(.subheadline.weight(.bold))
                        .foregroundStyle(palette.accent)

                    if let fridgeStartTimestamp {
                        Text(store.strings.coldProofStartedAt(TimeFormatting.formatClock(fridgeStartTimestamp)))
                            .font(.footnote.monospacedDigit())
                            .foregroundStyle(palette.text)
                    }

                    Text(store.strings.coldProofDesc)
                        .font(.footnote)
                        .foregroundStyle(palette.textMuted)
                }
                .padding(16)
            }
            .background(palette.background.ignoresSafeArea())
            .navigationTitle(store.strings.coldProofTitle)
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
