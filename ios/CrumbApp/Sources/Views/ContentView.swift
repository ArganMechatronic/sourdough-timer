import SwiftUI
import CrumbCore

struct ContentView: View {
    @Bindable var store: AppStateStore
    @Environment(\.colorScheme) private var systemScheme

    @State private var showSettings = false
    @State private var showResetDialog = false
    @State private var bakePendingRemoval: BakeSession?

    private var palette: CrumbPalette {
        CrumbPalette.resolve(
            themeMode: store.state.themeMode,
            systemScheme: systemScheme,
            christmasMode: store.state.christmasMode
        )
    }

    private var preferredScheme: ColorScheme? {
        switch store.state.themeMode {
        case .system: return nil
        case .light: return .light
        case .dark: return .dark
        }
    }

    var body: some View {
        ZStack(alignment: .bottom) {
            palette.background.ignoresSafeArea()

            switch store.activeRoute {
            case .timeline:
                ScrollView(.vertical, showsIndicators: true) {
                    VStack(spacing: 12) {
                        HeaderBarView(
                            strings: store.strings,
                            christmasMode: store.state.christmasMode,
                            palette: palette,
                            onOpenStats: {
                                store.activeRoute = .stats
                                Task { await store.fetchStats() }
                            },
                            onOpenSocial: {
                                store.activeRoute = .social
                                Task { await store.refreshFamilyAndLeaderboard() }
                            },
                            onOpenSettings: {
                                showSettings = true
                            }
                        )

                        ActiveAlertBannerView(store: store, palette: palette)

                        TimerView(
                            store: store,
                            palette: palette,
                            onRequestReset: handleResetRequest,
                            onRequestRemoveBake: handleRemoveBakeRequest
                        )
                    }
                    .frame(maxWidth: 700)
                    .padding(.horizontal, 16)
                    .padding(.top, 10)
                    .padding(.bottom, 28)
                    .frame(maxWidth: .infinity)
                }
                .scrollDismissesKeyboard(.interactively)

            case .stats:
                StatsView(
                    store: store,
                    palette: palette,
                    onBack: { store.activeRoute = .timeline }
                )

            case .social:
                LeaderboardAndFamilyView(
                    store: store,
                    palette: palette,
                    onBack: { store.activeRoute = .timeline }
                )
            }

            if let toast = store.toastMessage, !toast.isEmpty {
                Button {
                    store.dismissToast()
                } label: {
                    Text(toast)
                        .font(.footnote.weight(.medium))
                        .foregroundStyle(palette.background)
                        .padding(.horizontal, 16)
                        .padding(.vertical, 11)
                        .frame(maxWidth: 668, alignment: .leading)
                        .background(palette.text, in: RoundedRectangle(cornerRadius: 10))
                }
                .padding(.horizontal, 16)
                .padding(.bottom, 16)
                .transition(.move(edge: .bottom).combined(with: .opacity))
            }
        }
        .animation(.easeInOut(duration: 0.2), value: store.toastMessage)
        .preferredColorScheme(preferredScheme)
        .sheet(isPresented: $showSettings) {
            SettingsView(
                store: store,
                palette: palette,
                onOpenSocial: { store.activeRoute = .social }
            )
        }
        .alert(store.strings.resetModalTitle, isPresented: $showResetDialog) {
            Button(store.strings.cancelBtn, role: .cancel) {}
            Button(store.strings.confirmReset, role: .destructive) {
                store.resetActiveBake()
            }
        } message: {
            Text(store.strings.resetModalDesc)
        }
        .alert(
            store.strings.removeBakeTitle,
            isPresented: Binding(
                get: { bakePendingRemoval != nil },
                set: { presented in
                    if !presented {
                        bakePendingRemoval = nil
                    }
                }
            ),
            presenting: bakePendingRemoval
        ) { pending in
            Button(store.strings.cancelBtn, role: .cancel) {
                bakePendingRemoval = nil
            }
            Button(store.strings.removeBakeConfirm, role: .destructive) {
                bakePendingRemoval = nil
                store.removeBake(pending.id)
            }
        } message: { pending in
            Text(store.strings.removeBakeDesc(pending.displayName(store.state.lang)))
        }
    }

    private func handleResetRequest() {
        let active = store.activeBake
        if active.status == .idle &&
            active.bakeStage == .preparation &&
            active.checkedIds.isEmpty &&
            active.checkedIngredients.isEmpty {
            store.showToast(store.strings.toastAlreadyZero)
        } else {
            showResetDialog = true
        }
    }

    private func handleRemoveBakeRequest(_ target: BakeSession) {
        if target.isInProgress() {
            bakePendingRemoval = target
        } else {
            store.removeBake(target.id)
        }
    }
}
