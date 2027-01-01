import SwiftUI
import CrumbCore

struct ActiveAlertBannerView: View {
    @Bindable var store: AppStateStore
    let palette: CrumbPalette
    @State private var pulseHighlight = false

    var body: some View {
        let alertingBake = store.activeBake.activeAlertId != nil
            ? store.activeBake
            : store.firstAlertingBake()

        if let bake = alertingBake,
           let target = store.activeAlertTarget(for: bake) {
            let showBakeName = store.state.bakes.count > 1
            let title = showBakeName
                ? "\(bake.displayName(store.state.lang)) • \(target.title)"
                : target.title

            VStack(alignment: .leading, spacing: 12) {
                HStack(alignment: .center, spacing: 10) {
                    Image(systemName: "bell.and.waves.left.and.right.fill")
                        .font(.system(size: 22, weight: .bold))
                        .foregroundStyle(.white)

                    VStack(alignment: .leading, spacing: 2) {
                        Text(title)
                            .font(.headline.weight(.heavy))
                            .foregroundStyle(.white)
                        Text(target.subtitle)
                            .font(.subheadline)
                            .foregroundStyle(.white.opacity(0.92))
                    }
                    Spacer(minimumLength: 0)
                }

                HStack(spacing: 10) {
                    Button {
                        store.acknowledgeActiveAlert(bakeId: bake.id)
                    } label: {
                        HStack(spacing: 6) {
                            Image(systemName: "checkmark")
                                .font(.subheadline.weight(.bold))
                            Text(store.strings.ackBtn)
                                .font(.subheadline.weight(.bold))
                        }
                        .foregroundStyle(palette.alert)
                        .frame(maxWidth: .infinity)
                        .frame(height: 44)
                        .background(.white, in: RoundedRectangle(cornerRadius: 12))
                    }

                    Button {
                        store.silenceActiveAlert(bakeId: bake.id)
                    } label: {
                        Text(store.strings.silenceBtn)
                            .font(.footnote.weight(.semibold))
                            .foregroundStyle(.white)
                            .padding(.horizontal, 14)
                            .frame(height: 44)
                            .background(.white.opacity(0.20), in: RoundedRectangle(cornerRadius: 12))
                    }
                }
            }
            .padding(18)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(
                palette.alert.opacity(pulseHighlight ? 0.90 : 1.0),
                in: RoundedRectangle(cornerRadius: 16)
            )
            .shadow(color: palette.alert.opacity(pulseHighlight ? 0.45 : 0.20), radius: pulseHighlight ? 12 : 4, y: 3)
            .onAppear {
                withAnimation(.easeInOut(duration: 0.8).repeatForever(autoreverses: true)) {
                    pulseHighlight = true
                }
            }
            .transition(.opacity.combined(with: .move(edge: .top)))
        }
    }
}
