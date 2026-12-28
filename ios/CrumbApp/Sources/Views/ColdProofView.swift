import SwiftUI
import CrumbCore

struct ColdProofView: View {
    @Bindable var store: AppStateStore
    let palette: CrumbPalette

    private var bake: BakeSession { store.activeBake }
    private var ingredients: ScaledIngredients { bake.currentIngredients() }

    var body: some View {
        let elapsed = bake.fridgeElapsedMs(nowMs: store.nowMs)
        let hasStarted = bake.fridgeStartTimestamp != nil

        VStack(alignment: .leading, spacing: 14) {
            Text(store.strings.coldProofTitle)
                .font(.title3.bold())
                .foregroundStyle(palette.text)

            Text(store.strings.coldProofDesc)
                .font(.subheadline)
                .foregroundStyle(palette.textMuted)

            // R1: Pre-fridge per-loaf shaping weight
            HStack(spacing: 10) {
                Image(systemName: "scalemass.fill")
                    .foregroundStyle(palette.accent)
                Text(
                    store.strings.perLoafWeightLabel(
                        loaves: ingredients.loafCount,
                        singleGrams: ingredients.singleLoafDoughWeightGrams,
                        totalGrams: ingredients.totalDoughWeightGrams,
                        isFr: store.state.lang == .fr
                    )
                )
                .font(.subheadline.weight(.semibold))
                .foregroundStyle(palette.accent)
            }
            .padding(12)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(palette.accentSoft, in: RoundedRectangle(cornerRadius: 10))

            Divider().overlay(palette.divider)

            if !hasStarted {
                Text(
                    store.state.lang == .fr
                        ? "Façonnez en tension et placez dans un banneton fariné (farine de riz recommandée), puis mettez au frigo."
                        : "Shape with surface tension into a floured banneton (rice flour preferred), then place in the fridge."
                )
                .font(.subheadline)
                .foregroundStyle(palette.text)

                Button(store.strings.putInFridgeBtn) {
                    store.startColdProofChronometer()
                }
                .buttonStyle(CrumbTonalButtonStyle(bg: palette.accent, fg: palette.onAccent))
            } else {
                VStack(alignment: .leading, spacing: 4) {
                    Text(store.state.lang == .fr ? "Temps au réfrigérateur" : "Time in refrigerator")
                        .font(.caption)
                        .foregroundStyle(palette.textMuted)
                    Text(TimeFormatting.formatHMS(elapsed))
                        .font(.title.monospacedDigit().bold())
                        .foregroundStyle(palette.text)
                    Text(coldProofStatusLabel(elapsedMs: elapsed))
                        .font(.caption.weight(.medium))
                        .foregroundStyle(coldProofStatusColor(elapsedMs: elapsed))
                }

                Divider().overlay(palette.divider)

                if bake.loafCount > 1 {
                    VStack(spacing: 10) {
                        Button("\(store.strings.bakeOneLoafBtn) (\(bake.loafCount - 1) \(store.state.lang == .fr ? "au frigo" : "stay in fridge"))") {
                            store.splitOneLoafToBaking()
                        }
                        .buttonStyle(CrumbTonalButtonStyle(bg: palette.accent, fg: palette.onAccent))

                        Button("\(store.strings.bakeAllLoavesBtn) (\(bake.loafCount))") {
                            store.proceedToBaking()
                        }
                        .buttonStyle(CrumbTonalButtonStyle(bg: palette.surfaceWarm, fg: palette.text))
                    }
                } else {
                    Button(store.state.lang == .fr ? "Démarrer la cuisson" : "Start Baking") {
                        store.proceedToBaking()
                    }
                    .buttonStyle(CrumbTonalButtonStyle(bg: palette.accent, fg: palette.onAccent))
                }
            }
        }
        .padding(16)
    }

    private func coldProofStatusLabel(elapsedMs: Int64) -> String {
        let hours = Double(elapsedMs) / 3_600_000.0
        if hours < 8.0 {
            return store.state.lang == .fr ? "Moins de 8h — fermentation lente" : "Under 8h — cold proofing"
        } else if hours <= 24.0 {
            return store.state.lang == .fr ? "Optimal 8h–24h — prêt à cuire" : "Optimal 8h–24h — ready to bake"
        } else {
            return store.state.lang == .fr ? "Plus de 24h — enfournez rapidement" : "Over 24h — bake soon"
        }
    }

    private func coldProofStatusColor(elapsedMs: Int64) -> Color {
        let hours = Double(elapsedMs) / 3_600_000.0
        if hours < 8.0 { return palette.info }
        if hours <= 24.0 { return palette.success }
        return palette.alert
    }
}
