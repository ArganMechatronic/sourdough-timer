import SwiftUI
import CrumbCore

struct ContentView: View {
    @Bindable var store: AppStateStore
    @Environment(\.colorScheme) private var systemScheme
    @State private var showSettings = false

    private var palette: CrumbPalette {
        CrumbPalette.resolve(
            themeMode: store.state.themeMode,
            systemScheme: systemScheme,
            christmasMode: store.state.christmasMode
        )
    }

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                headerBar
                Divider().overlay(palette.divider)

                if let banner = store.statusBanner {
                    HStack {
                        Text(banner)
                            .font(.footnote)
                            .foregroundStyle(palette.text)
                        Spacer()
                        Button {
                            store.statusBanner = nil
                        } label: {
                            Image(systemName: "xmark")
                                .font(.caption)
                                .foregroundStyle(palette.textMuted)
                        }
                    }
                    .padding(.horizontal, 16)
                    .padding(.vertical, 8)
                    .background(palette.accentSoft)
                    Divider().overlay(palette.divider)
                }

                TabView(selection: $store.activeTab) {
                    RecipeView(store: store, palette: palette)
                        .tag(AppTab.recipe)
                        .tabItem {
                            Label(store.strings.tabRecipe, systemImage: "book.pages")
                        }

                    TimerView(store: store, palette: palette)
                        .tag(AppTab.timer)
                        .tabItem {
                            Label(store.strings.tabTimer, systemImage: "timer")
                        }

                    StatsView(store: store, palette: palette)
                        .tag(AppTab.stats)
                        .tabItem {
                            Label(store.strings.tabStats, systemImage: "chart.bar")
                        }

                    LeaderboardAndFamilyView(store: store, palette: palette)
                        .tag(AppTab.social)
                        .tabItem {
                            Label(store.strings.tabSocial, systemImage: "person.2")
                        }
                }
                .tint(palette.accent)
            }
            .background(palette.background.ignoresSafeArea())
            .sheet(isPresented: $showSettings) {
                SettingsView(store: store, palette: palette)
            }
        }
        .preferredColorScheme(preferredScheme)
    }

    private var preferredScheme: ColorScheme? {
        switch store.state.themeMode {
        case .system: return nil
        case .light: return .light
        case .dark: return .dark
        }
    }

    private var headerBar: some View {
        HStack(spacing: 12) {
            VStack(alignment: .leading, spacing: 2) {
                HStack(spacing: 6) {
                    Text(store.strings.appTitle)
                        .font(.title3.bold())
                        .foregroundStyle(palette.text)
                    if store.state.christmasMode {
                        Text("🎄")
                            .font(.subheadline)
                    }
                }
                Text(store.strings.appSubtitle)
                    .font(.caption)
                    .foregroundStyle(palette.textMuted)
            }
            Spacer()
            Button {
                store.setMuted(!store.state.muted)
            } label: {
                Image(systemName: store.state.muted ? "speaker.slash.fill" : "speaker.wave.2.fill")
                    .font(.subheadline)
                    .foregroundStyle(store.state.muted ? palette.alert : palette.text)
                    .padding(8)
                    .background(palette.surfaceWarm, in: Capsule())
            }
            Button {
                showSettings = true
            } label: {
                Image(systemName: "gearshape")
                    .font(.subheadline)
                    .foregroundStyle(palette.text)
                    .padding(8)
                    .background(palette.surfaceWarm, in: Capsule())
            }
        }
        .padding(.horizontal, 16)
        .padding(.vertical, 10)
        .background(palette.background)
    }
}
