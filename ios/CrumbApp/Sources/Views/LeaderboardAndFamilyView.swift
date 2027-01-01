import SwiftUI
import CrumbCore

struct LeaderboardAndFamilyView: View {
    @Bindable var store: AppStateStore
    let palette: CrumbPalette
    let onBack: () -> Void

    @State private var showLocalSignIn = false
    @State private var localDisplayNameInput = ""
    @State private var displayNameInput = ""
    @State private var familyNameInput = ""
    @State private var inviteCodeInput = ""
    @State private var inspectedSheetPresented = false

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
                    accountSection
                    Divider().overlay(palette.divider)

                    if store.isSignedIn {
                        familySection
                        Divider().overlay(palette.divider)
                    }

                    leaderboardSection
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
            if let name = store.state.currentUser?.displayName {
                displayNameInput = name
            }
            await store.refreshFamilyAndLeaderboard()
        }
        .onChange(of: store.state.currentUser?.displayName) { _, newName in
            if let newName {
                displayNameInput = newName
            }
        }
        .sheet(isPresented: $inspectedSheetPresented, onDismiss: {
            store.clearInspectedUserStats()
        }) {
            InspectedUserStatsSheet(store: store, palette: palette)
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
                    Task { await store.refreshFamilyAndLeaderboard() }
                } label: {
                    Image(systemName: "arrow.clockwise")
                        .font(.system(size: 17, weight: .semibold))
                        .foregroundStyle(palette.textMuted)
                        .frame(width: 40, height: 40)
                        .contentShape(Rectangle())
                }
                .accessibilityLabel(store.strings.statsRefreshDesc)
            }

            Text(store.strings.socialTitle)
                .font(.title3.weight(.bold))
                .foregroundStyle(palette.text)
                .lineLimit(1)
        }
        .padding(.vertical, 4)
    }

    // MARK: - Account Section

    private var accountSection: some View {
        let googleConfigured = GoogleAuthService.isConfigured

        return VStack(alignment: .leading, spacing: 12) {
            HStack(spacing: 8) {
                Image(systemName: "person.crop.circle")
                    .font(.system(size: 20))
                    .foregroundStyle(palette.accent)
                Text(store.strings.accountTitle)
                    .font(.headline)
                    .foregroundStyle(palette.text)
            }

            if !store.isSignedIn || store.state.currentUser == nil {
                Text(store.strings.guestModeNote)
                    .font(.caption)
                    .foregroundStyle(palette.textMuted)

                HStack(spacing: 8) {
                    if googleConfigured {
                        Button {
                            Task { await store.signInWithGoogle() }
                        } label: {
                            Text(store.strings.signInGoogleBtn)
                                .font(.caption.weight(.bold))
                                .foregroundStyle(palette.onAccent)
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 11)
                                .padding(.horizontal, 10)
                                .background(palette.accent, in: RoundedRectangle(cornerRadius: 10))
                        }
                        .disabled(store.authBusy)
                    }

                    Button {
                        showLocalSignIn.toggle()
                    } label: {
                        Text(store.strings.signInDevMockBtn)
                            .font(.caption.weight(.bold))
                            .foregroundStyle(googleConfigured ? palette.text : palette.accent)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 11)
                            .padding(.horizontal, 10)
                            .background(
                                googleConfigured ? palette.surfaceWarm : palette.accentSoft,
                                in: RoundedRectangle(cornerRadius: 10)
                            )
                    }
                    .disabled(store.authBusy)
                }

                if showLocalSignIn {
                    HStack(spacing: 8) {
                        TextField(store.strings.displayNameLabel, text: $localDisplayNameInput)
                            .textFieldStyle(.plain)
                            .padding(.horizontal, 12)
                            .padding(.vertical, 10)
                            .background(palette.surfaceWarm, in: RoundedRectangle(cornerRadius: 10))
                            .foregroundStyle(palette.text)

                        Button {
                            let name = localDisplayNameInput.trimmingCharacters(in: .whitespacesAndNewlines)
                            Task {
                                await store.signInLocal(displayName: name.isEmpty ? "Baker" : name)
                                showLocalSignIn = false
                            }
                        } label: {
                            Text(store.strings.btnStart)
                                .font(.subheadline.weight(.bold))
                                .foregroundStyle(palette.onAccent)
                                .padding(.horizontal, 16)
                                .padding(.vertical, 10)
                                .background(palette.accent, in: RoundedRectangle(cornerRadius: 10))
                        }
                        .disabled(store.authBusy)
                    }
                }
            } else if let user = store.state.currentUser {
                let signedLabel = user.displayName.isEmpty ? (user.email ?? "Baker") : user.displayName
                Text(store.strings.accountSignedInAs(signedLabel))
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(palette.success)

                if let email = user.email, !email.isEmpty {
                    Text(email)
                        .font(.caption)
                        .foregroundStyle(palette.textMuted)
                }

                HStack(spacing: 8) {
                    TextField(store.strings.displayNameLabel, text: $displayNameInput)
                        .textFieldStyle(.plain)
                        .padding(.horizontal, 12)
                        .padding(.vertical, 10)
                        .background(palette.surfaceWarm, in: RoundedRectangle(cornerRadius: 10))
                        .foregroundStyle(palette.text)

                    let trimmedName = displayNameInput.trimmingCharacters(in: .whitespacesAndNewlines)
                    Button {
                        Task {
                            await store.updateProfile(displayName: trimmedName, leaderboardOptIn: nil)
                        }
                    } label: {
                        Text(store.strings.saveBtn)
                            .font(.subheadline.weight(.bold))
                            .foregroundStyle(palette.accent)
                            .padding(.horizontal, 14)
                            .padding(.vertical, 10)
                            .background(palette.accentSoft, in: RoundedRectangle(cornerRadius: 10))
                    }
                    .disabled(store.authBusy || trimmedName.isEmpty || trimmedName == user.displayName)
                }

                Toggle(
                    store.strings.leaderboardOptInLabel,
                    isOn: Binding(
                        get: { user.leaderboardOptIn },
                        set: { optIn in
                            Task {
                                await store.updateProfile(displayName: nil, leaderboardOptIn: optIn)
                            }
                        }
                    )
                )
                .font(.subheadline)
                .foregroundStyle(palette.text)
                .tint(palette.accent)

                Button {
                    Task { await store.signOut() }
                } label: {
                    HStack(spacing: 6) {
                        Image(systemName: "rectangle.portrait.and.arrow.right")
                            .font(.caption.weight(.semibold))
                        Text(store.strings.signOutBtn)
                            .font(.subheadline.weight(.semibold))
                    }
                    .foregroundStyle(palette.textMuted)
                    .padding(.horizontal, 14)
                    .padding(.vertical, 10)
                    .background(palette.surfaceWarm, in: RoundedRectangle(cornerRadius: 10))
                }
                .disabled(store.authBusy)
            }
        }
        .padding(.horizontal, 4)
        .padding(.vertical, 16)
    }

    // MARK: - Family Section

    private var familySection: some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack(spacing: 8) {
                Image(systemName: "person.3.fill")
                    .font(.system(size: 18))
                    .foregroundStyle(palette.accent)
                Text(store.strings.familyTitle)
                    .font(.headline)
                    .foregroundStyle(palette.text)
            }

            if let fam = store.state.currentFamily {
                HStack(alignment: .center) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(fam.name)
                            .font(.headline)
                            .foregroundStyle(palette.text)
                        Text(store.strings.familyInviteCodeLabel(fam.inviteCode))
                            .font(.caption.weight(.bold).monospacedDigit())
                            .foregroundStyle(palette.accent)
                    }
                    Spacer()
                    Button {
                        Task { await store.leaveFamily() }
                    } label: {
                        Text(store.strings.leaveFamilyBtn)
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(palette.alert)
                    }
                    .disabled(store.familyActionBusy)
                }

                if !fam.members.isEmpty {
                    let membersText = fam.members.map { member in
                        member.displayName.isEmpty ? String(member.userUuid.prefix(6)) : member.displayName
                    }.joined(separator: ", ")
                    Text("\(store.strings.familyMembersLabel): \(membersText)")
                        .font(.caption)
                        .foregroundStyle(palette.textMuted)
                }

                FamilyActiveBakesView(store: store, palette: palette)
            } else {
                Text(store.strings.familyCreateTitle)
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(palette.text)

                HStack(spacing: 8) {
                    TextField(store.strings.familyNameHint, text: $familyNameInput)
                        .textFieldStyle(.plain)
                        .padding(.horizontal, 12)
                        .padding(.vertical, 10)
                        .background(palette.surfaceWarm, in: RoundedRectangle(cornerRadius: 10))
                        .foregroundStyle(palette.text)

                    Button {
                        let clean = familyNameInput.trimmingCharacters(in: .whitespacesAndNewlines)
                        Task { await store.createFamily(name: clean) }
                    } label: {
                        Text(store.strings.familyCreateShortBtn)
                            .font(.subheadline.weight(.bold))
                            .foregroundStyle(palette.onAccent)
                            .padding(.horizontal, 14)
                            .padding(.vertical, 10)
                            .background(palette.accent, in: RoundedRectangle(cornerRadius: 10))
                    }
                    .disabled(store.familyActionBusy)
                }

                Divider().overlay(palette.divider)

                Text(store.strings.familyJoinTitle)
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(palette.text)

                HStack(spacing: 8) {
                    TextField("AB12CD", text: $inviteCodeInput)
                        .textFieldStyle(.plain)
                        .textInputAutocapitalization(.characters)
                        .autocorrectionDisabled()
                        .onChange(of: inviteCodeInput) { _, newValue in
                            let upper = newValue.uppercased()
                            if upper != newValue {
                                inviteCodeInput = upper
                            }
                        }
                        .padding(.horizontal, 12)
                        .padding(.vertical, 10)
                        .background(palette.surfaceWarm, in: RoundedRectangle(cornerRadius: 10))
                        .foregroundStyle(palette.text)

                    Button {
                        let code = inviteCodeInput.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
                        guard !code.isEmpty else { return }
                        Task { await store.joinFamily(inviteCode: code) }
                    } label: {
                        HStack(spacing: 4) {
                            Image(systemName: "person.badge.plus")
                                .font(.caption.weight(.bold))
                            Text(store.strings.familyJoinShortBtn)
                                .font(.subheadline.weight(.bold))
                        }
                        .foregroundStyle(palette.accent)
                        .padding(.horizontal, 14)
                        .padding(.vertical, 10)
                        .background(palette.accentSoft, in: RoundedRectangle(cornerRadius: 10))
                    }
                    .disabled(store.familyActionBusy || inviteCodeInput.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
                }
            }
        }
        .padding(.horizontal, 4)
        .padding(.vertical, 16)
    }

    // MARK: - Leaderboard Section

    private var leaderboardSection: some View {
        let periods: [(code: String, label: String)] = [
            ("all", store.strings.leaderboardPeriodAll),
            ("30d", store.strings.leaderboardPeriod30d),
            ("7d", store.strings.leaderboardPeriod7d)
        ]

        return VStack(alignment: .leading, spacing: 12) {
            HStack(alignment: .center) {
                HStack(spacing: 8) {
                    Image(systemName: "trophy.fill")
                        .font(.system(size: 18))
                        .foregroundStyle(palette.accent)
                    Text(store.strings.leaderboardTitle)
                        .font(.headline)
                        .foregroundStyle(palette.text)
                }
                Spacer()
                if let myRank = store.leaderboard?.myRank {
                    Text(store.strings.leaderboardMyRank(myRank))
                        .font(.caption.weight(.bold))
                        .foregroundStyle(palette.accent)
                        .padding(.horizontal, 10)
                        .padding(.vertical, 4)
                        .background(palette.accentSoft, in: Capsule())
                }
            }

            HStack(spacing: 8) {
                ForEach(periods, id: \.code) { item in
                    let selected = store.selectedLeaderboardPeriod == item.code
                    Button {
                        Task { await store.fetchLeaderboard(period: item.code) }
                    } label: {
                        Text(item.label)
                            .font(.caption.weight(.bold))
                            .foregroundStyle(selected ? palette.onAccent : palette.text)
                            .padding(.horizontal, 12)
                            .frame(height: 34)
                            .background(
                                selected ? palette.accent : palette.surfaceWarm,
                                in: RoundedRectangle(cornerRadius: 10)
                            )
                    }
                }
            }

            if store.isLoadingLeaderboard && store.leaderboard == nil {
                HStack {
                    Spacer()
                    ProgressView()
                        .tint(palette.accent)
                    Spacer()
                }
                .padding(.vertical, 16)
            } else if let err = store.leaderboardError, store.leaderboard == nil {
                Text(err)
                    .font(.caption)
                    .foregroundStyle(palette.alert)
            } else if let entries = store.leaderboard?.entries, !entries.isEmpty {
                ForEach(Array(entries.enumerated()), id: \.element.userUuid) { idx, entry in
                    Button {
                        inspectedSheetPresented = true
                        Task { await store.loadUserStats(userUuid: entry.userUuid) }
                    } label: {
                        HStack(spacing: 10) {
                            ZStack {
                                Circle()
                                    .fill(entry.rank <= 3 ? palette.accentSoft : palette.surfaceWarm)
                                    .frame(width: 28, height: 28)
                                Text("#\(entry.rank)")
                                    .font(.caption2.weight(.bold).monospacedDigit())
                                    .foregroundStyle(entry.rank <= 3 ? palette.accent : palette.textMuted)
                            }

                            VStack(alignment: .leading, spacing: 2) {
                                Text(entry.displayName.isEmpty ? String(entry.userUuid.prefix(8)) : entry.displayName)
                                    .font(.subheadline.weight(.semibold))
                                    .foregroundStyle(palette.text)
                                    .lineLimit(1)
                                let streakText = entry.currentWeeklyStreak > 0 ? " • \(entry.currentWeeklyStreak)w" : ""
                                Text("\(entry.totalBatches) \(store.strings.statsBatchesLabel.lowercased()) • \(Int(entry.avgHydrationPct.rounded()))%\(streakText)")
                                    .font(.caption.monospacedDigit())
                                    .foregroundStyle(palette.textMuted)
                            }

                            Spacer()

                            Text("\(entry.totalLoaves) \(store.strings.leaderboardLoavesUnit)")
                                .font(.subheadline.weight(.heavy).monospacedDigit())
                                .foregroundStyle(palette.accent)
                        }
                        .padding(.horizontal, 6)
                        .padding(.vertical, 10)
                        .contentShape(Rectangle())
                    }

                    if idx < entries.count - 1 {
                        Divider().overlay(palette.divider)
                    }
                }
            } else {
                Text(store.strings.leaderboardEmpty)
                    .font(.caption)
                    .foregroundStyle(palette.textMuted)
            }
        }
        .padding(.horizontal, 4)
        .padding(.vertical, 16)
    }
}

private struct InspectedUserStatsSheet: View {
    @Bindable var store: AppStateStore
    let palette: CrumbPalette
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        VStack(spacing: 0) {
            HStack {
                Text(headerTitle)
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
            .padding(.horizontal, 16)
            .padding(.vertical, 12)

            Divider().overlay(palette.divider)

            ScrollView(.vertical, showsIndicators: true) {
                VStack(alignment: .leading, spacing: 0) {
                    if store.isLoadingInspectedUserStats {
                        VStack {
                            ProgressView()
                                .tint(palette.accent)
                        }
                        .frame(maxWidth: .infinity)
                        .padding(32)
                    } else if store.inspectedUserStatsForbidden {
                        VStack(spacing: 10) {
                            Image(systemName: "lock.fill")
                                .font(.system(size: 28))
                                .foregroundStyle(palette.textMuted)
                            Text(store.strings.bakerStatsPrivate)
                                .font(.subheadline)
                                .foregroundStyle(palette.textMuted)
                                .multilineTextAlignment(.center)
                        }
                        .frame(maxWidth: .infinity)
                        .padding(24)
                    } else if let err = store.inspectedUserStatsError {
                        Text(err)
                            .font(.subheadline)
                            .foregroundStyle(palette.alert)
                            .multilineTextAlignment(.center)
                            .frame(maxWidth: .infinity)
                            .padding(24)
                    } else if let userStats = store.inspectedUserStats {
                        StatsContentSections(
                            stats: userStats.stats,
                            lang: store.state.lang,
                            strings: store.strings,
                            palette: palette,
                            onViewPhoto: nil
                        )
                    }
                }
                .padding(.horizontal, 16)
                .padding(.bottom, 24)
            }
        }
        .background(palette.background.ignoresSafeArea())
        .presentationDetents([.medium, .large])
    }

    private var headerTitle: String {
        if let name = store.inspectedUserStats?.user.displayName, !name.isEmpty {
            return name
        }
        return store.strings.viewBakerStatsTitle
    }
}
