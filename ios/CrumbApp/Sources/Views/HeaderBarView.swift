import SwiftUI
import CrumbCore

struct HeaderBarView: View {
    let strings: CrumbStrings
    let christmasMode: Bool
    let palette: CrumbPalette
    let onOpenStats: () -> Void
    let onOpenSocial: () -> Void
    let onOpenSettings: () -> Void

    var body: some View {
        VStack(spacing: 0) {
            ZStack {
                HStack(spacing: 0) {
                    Button(action: onOpenStats) {
                        Image(systemName: "chart.bar")
                            .font(.system(size: 18, weight: .semibold))
                            .foregroundStyle(palette.textMuted)
                            .frame(width: 40, height: 40)
                            .contentShape(Rectangle())
                    }
                    .accessibilityLabel(strings.statsTitle)

                    Button(action: onOpenSocial) {
                        Image(systemName: "person.2")
                            .font(.system(size: 18, weight: .semibold))
                            .foregroundStyle(palette.textMuted)
                            .frame(width: 40, height: 40)
                            .contentShape(Rectangle())
                    }
                    .accessibilityLabel(strings.socialTabDesc)

                    Spacer()

                    Button(action: onOpenSettings) {
                        Image(systemName: "gearshape")
                            .font(.system(size: 18, weight: .semibold))
                            .foregroundStyle(palette.textMuted)
                            .frame(width: 40, height: 40)
                            .contentShape(Rectangle())
                    }
                    .accessibilityLabel(strings.settingsTitle)
                }

                CrumbBrandEmblem(
                    christmasMode: christmasMode,
                    size: christmasMode ? 42 : 38
                )
            }
            .padding(.vertical, 2)

            Divider().overlay(palette.divider)
        }
    }
}
