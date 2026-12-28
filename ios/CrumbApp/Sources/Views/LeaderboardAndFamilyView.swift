import SwiftUI
import CrumbCore

struct LeaderboardAndFamilyView: View {
    @Bindable var store: AppStateStore
    let palette: CrumbPalette

    @State private var familyNameInput = ""
    @State private var inviteCodeInput = ""
    @State private var displayNameInput = ""

    var body: some View {
        ScrollView {
            LazyVStack(alignment: .leading, spacing: 0) {
                accountSection
                Divider().overlay(palette.divider)

                if store.state.currentUser != nil {
                    familySection
                    Divider().overlay(palette.divider)
                }

                leaderboardSection
            }
            .padding(.bottom, 24)
        }
        .background(palette.background)
        .task {
            await store.refreshFamilyAndLeaderboard()
        }
        .sheet(item: $store.selectedUserStats) { userStats in
            NavigationStack {
                List {
                    Section(userStats.user.displayName) {
                        LabeledContent(store.strings.statsTotalLoaves, value: "\(userStats.stats.totalLoaves)")
                        LabeledContent(store.strings.statsTotalFlour, value: "\(userStats.stats.totalFlourGrams)g")
                        LabeledContent(
                            store.strings.statsAvgHydration,
                            value: String(format: "%.1f%%", userStats.stats.avgHydrationPct)
                        )
                    }
                }
                .navigationTitle(userStats.user.displayName)
                .toolbar {
                    ToolbarItem(placement: .confirmationAction) {
                        Button(store.state.lang == .fr ? "Fermer" : "Close") {
                            store.selectedUserStats = nil
                        }
                    }
                }
            }
        }
    }

    private var accountSection: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text(store.strings.socialTitle)
                .font(.title2.bold())
                .foregroundStyle(palette.text)

            if let user = store.state.currentUser {
                HStack {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(user.displayName)
                            .font(.headline)
                            .foregroundStyle(palette.text)
                        if let email = user.email, !email.isEmpty {
                            Text(email)
                                .font(.caption)
                                .foregroundStyle(palette.textMuted)
                        }
                    }
                    Spacer()
                    Button(store.strings.signOutBtn) {
                        Task { await store.signOut() }
                    }
                    .foregroundStyle(palette.alert)
                }

                HStack(spacing: 8) {
                    TextField(user.displayName, text: $displayNameInput)
                        .textFieldStyle(.plain)
                        .padding(8)
                        .background(palette.surfaceWarm, in: RoundedRectangle(cornerRadius: 8))
                    Button(store.state.lang == .fr ? "Enregistrer" : "Save") {
                        Task {
                            await store.updateProfile(
                                displayName: displayNameInput.isEmpty ? user.displayName : displayNameInput,
                                leaderboardOptIn: user.leaderboardOptIn
                            )
                        }
                    }
                    .padding(.horizontal, 12)
                    .padding(.vertical, 8)
                    .background(palette.accentSoft, in: RoundedRectangle(cornerRadius: 8))
                    .foregroundStyle(palette.accent)
                }

                Toggle(
                    store.state.lang == .fr ? "Visible dans le classement" : "Opt in to leaderboard",
                    isOn: Binding(
                        get: { user.leaderboardOptIn },
                        set: { newVal in
                            Task {
                                await store.updateProfile(displayName: user.displayName, leaderboardOptIn: newVal)
                            }
                        }
                    )
                )
                .tint(palette.accent)
            } else {
                Text(store.strings.guestModeNote)
                    .font(.subheadline)
                    .foregroundStyle(palette.textMuted)

                Button {
                    Task { await store.signInWithGoogle() }
                } label: {
                    Label(store.strings.signInGoogleBtn, systemImage: "person.badge.key.fill")
                        .frame(maxWidth: .infinity)
                }
                .buttonStyle(CrumbTonalButtonStyle(bg: palette.accent, fg: palette.onAccent))
            }
        }
        .padding(16)
    }

    private var familySection: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text(store.strings.familyTitle)
                .font(.headline)
                .foregroundStyle(palette.text)

            if let fam = store.state.currentFamily {
                HStack {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(fam.name)
                            .font(.subheadline.bold())
                            .foregroundStyle(palette.text)
                        Text("Code: \(fam.inviteCode)")
                            .font(.caption.monospaced())
                            .foregroundStyle(palette.accent)
                    }
                    Spacer()
                    Button(store.strings.leaveFamilyBtn) {
                        Task { await store.leaveFamily() }
                    }
                    .font(.caption)
                    .foregroundStyle(palette.alert)
                }

                ForEach(fam.members) { member in
                    HStack {
                        Text(member.displayName)
                            .font(.subheadline)
                            .foregroundStyle(palette.text)
                        Spacer()
                        Text(member.role)
                            .font(.caption)
                            .foregroundStyle(palette.textMuted)
                    }
                }

                if !store.familyBakes.isEmpty {
                    Divider().overlay(palette.divider)
                    Text(store.strings.familyActiveBakesTitle)
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(palette.text)
                    ForEach(store.familyBakes) { fb in
                        HStack {
                            Text(fb.breadCooked)
                                .font(.subheadline)
                                .foregroundStyle(palette.text)
                            Spacer()
                            Text("\(fb.bakeStage) • v\(fb.version)")
                                .font(.caption)
                                .foregroundStyle(palette.accent)
                        }
                    }
                }
            } else {
                HStack(spacing: 8) {
                    TextField(
                        store.state.lang == .fr ? "Nom de famille" : "Family name",
                        text: $familyNameInput
                    )
                    .textFieldStyle(.plain)
                    .padding(10)
                    .background(palette.surfaceWarm, in: RoundedRectangle(cornerRadius: 8))

                    Button(store.strings.createFamilyBtn) {
                        let name = familyNameInput.trimmingCharacters(in: .whitespacesAndNewlines)
                        if !name.isEmpty {
                            Task { await store.createFamily(name: name) }
                        }
                    }
                    .padding(.horizontal, 12)
                    .padding(.vertical, 10)
                    .background(palette.accent, in: RoundedRectangle(cornerRadius: 8))
                    .foregroundStyle(palette.onAccent)
                }

                HStack(spacing: 8) {
                    TextField("AB12CD", text: $inviteCodeInput)
                        .textFieldStyle(.plain)
                        .textInputAutocapitalization(.characters)
                        .padding(10)
                        .background(palette.surfaceWarm, in: RoundedRectangle(cornerRadius: 8))

                    Button(store.strings.joinFamilyBtn) {
                        let code = inviteCodeInput.trimmingCharacters(in: .whitespacesAndNewlines)
                        if !code.isEmpty {
                            Task { await store.joinFamily(inviteCode: code) }
                        }
                    }
                    .padding(.horizontal, 12)
                    .padding(.vertical, 10)
                    .background(palette.accentSoft, in: RoundedRectangle(cornerRadius: 8))
                    .foregroundStyle(palette.accent)
                }
            }
        }
        .padding(16)
    }

    private var leaderboardSection: some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack {
                Text(store.strings.leaderboardTitle)
                    .font(.headline)
                    .foregroundStyle(palette.text)
                Spacer()
                ForEach(["all", "30d", "7d"], id: \.self) { period in
                    let selected = store.selectedLeaderboardPeriod == period
                    Button(period) {
                        Task { await store.fetchLeaderboard(period: period) }
                    }
                    .font(.caption.weight(.semibold))
                    .foregroundStyle(selected ? palette.onAccent : palette.text)
                    .padding(.horizontal, 10)
                    .padding(.vertical, 5)
                    .background(selected ? palette.accent : palette.surfaceWarm, in: Capsule())
                }
            }

            if let lb = store.leaderboard, !lb.entries.isEmpty {
                ForEach(lb.entries) { entry in
                    Button {
                        Task { await store.loadUserStats(userUuid: entry.userUuid) }
                    } label: {
                        HStack(spacing: 10) {
                            Text("#\(entry.rank)")
                                .font(.subheadline.monospacedDigit().bold())
                                .foregroundStyle(palette.accent)
                                .frame(width: 32, alignment: .leading)
                            VStack(alignment: .leading, spacing: 2) {
                                Text(entry.displayName)
                                    .font(.subheadline.weight(.semibold))
                                    .foregroundStyle(palette.text)
                                Text("\(entry.totalLoaves) loaves • \(entry.totalFlourGrams)g • \(entry.currentWeeklyStreak)w streak")
                                    .font(.caption)
                                    .foregroundStyle(palette.textMuted)
                            }
                            Spacer()
                            Image(systemName: "chevron.right")
                                .font(.caption)
                                .foregroundStyle(palette.textMuted)
                        }
                        .padding(.vertical, 6)
                    }
                    if entry.userUuid != lb.entries.last?.userUuid {
                        Divider().overlay(palette.divider)
                    }
                }
            } else {
                Text(
                    store.state.lang == .fr
                        ? "Aucun boulanger classé pour le moment."
                        : "No ranked bakers yet."
                )
                .font(.subheadline)
                .foregroundStyle(palette.textMuted)
            }
        }
        .padding(16)
    }
}
