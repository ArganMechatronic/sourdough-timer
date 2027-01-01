import SwiftUI
import CrumbCore

struct SettingsView: View {
    @Bindable var store: AppStateStore
    let palette: CrumbPalette
    let onOpenSocial: () -> Void
    @Environment(\.dismiss) private var dismiss

    @State private var showFeedReminderSheet = false
    @State private var showServerSettingsSheet = false

    init(
        store: AppStateStore,
        palette: CrumbPalette,
        onOpenSocial: @escaping () -> Void = {}
    ) {
        self.store = store
        self.palette = palette
        self.onOpenSocial = onOpenSocial
    }

    private var reminderTimeFormatted: String {
        let h = min(max(store.state.feedReminderHour, 0), 23)
        let m = min(max(store.state.feedReminderMinute, 0), 59)
        return String(format: "%02d:%02d", h, m)
    }

    private var accountSummary: String? {
        guard let user = store.state.currentUser else { return nil }
        let name = user.displayName.trimmingCharacters(in: .whitespacesAndNewlines)
        if !name.isEmpty { return name }
        return user.email
    }

    var body: some View {
        VStack(spacing: 0) {
            HStack {
                Text(store.strings.settingsTitle)
                    .font(.title3.weight(.bold))
                    .foregroundStyle(palette.text)
                Spacer()
                Button(store.strings.closeBtn) {
                    dismiss()
                }
                .font(.subheadline.weight(.bold))
                .foregroundStyle(palette.accent)
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 14)

            Divider().overlay(palette.divider)

            ScrollView(.vertical, showsIndicators: true) {
                VStack(alignment: .leading, spacing: 14) {
                    languageRow

                    Divider().overlay(palette.divider)

                    themeSection
                    christmasModeRow

                    Divider().overlay(palette.divider)

                    alarmSoundRow
                    alarmToneInfoRow

                    Divider().overlay(palette.divider)

                    feedReminderSection

                    Divider().overlay(palette.divider)

                    socialShortcutRow

                    Divider().overlay(palette.divider)

                    serverRow
                }
                .padding(.horizontal, 16)
                .padding(.vertical, 14)
            }
            .scrollDismissesKeyboard(.interactively)
        }
        .background(palette.background.ignoresSafeArea())
        .sheet(isPresented: $showFeedReminderSheet) {
            FeedReminderSheet(store: store, palette: palette)
        }
        .sheet(isPresented: $showServerSettingsSheet) {
            ServerSettingsSheet(store: store, palette: palette)
        }
    }

    // MARK: - Language

    private var languageRow: some View {
        HStack {
            Text(store.strings.settingsLanguageLabel)
                .font(.subheadline.weight(.semibold))
                .foregroundStyle(palette.text)
            Spacer()
            HStack(spacing: 2) {
                ForEach(AppLanguage.allCases, id: \.self) { lang in
                    let active = store.state.lang == lang
                    Button {
                        store.setLanguage(lang)
                    } label: {
                        Text(lang == .fr ? "FR" : "EN")
                            .font(.caption.weight(.bold))
                            .foregroundStyle(active ? palette.text : palette.textMuted)
                            .padding(.horizontal, 12)
                            .padding(.vertical, 6)
                            .background(
                                active ? palette.surface : Color.clear,
                                in: RoundedRectangle(cornerRadius: 7)
                            )
                    }
                }
            }
            .padding(3)
            .background(palette.surfaceWarm, in: RoundedRectangle(cornerRadius: 10))
        }
    }

    // MARK: - Theme & Christmas

    private var themeSection: some View {
        VStack(alignment: .leading, spacing: 8) {
            Text(store.strings.settingsThemeLabel)
                .font(.subheadline.weight(.semibold))
                .foregroundStyle(palette.text)

            HStack(spacing: 3) {
                themeOptionButton(mode: .system, label: store.strings.themeSystem, icon: "circle.lefthalf.filled")
                themeOptionButton(mode: .light, label: store.strings.themeLight, icon: "sun.max.fill")
                themeOptionButton(mode: .dark, label: store.strings.themeDark, icon: "moon.fill")
            }
            .padding(3)
            .background(palette.surfaceWarm, in: RoundedRectangle(cornerRadius: 12))
        }
    }

    private func themeOptionButton(mode: ThemeMode, label: String, icon: String) -> some View {
        let active = store.state.themeMode == mode
        return Button {
            store.setThemeMode(mode)
        } label: {
            HStack(spacing: 4) {
                Image(systemName: icon)
                    .font(.caption2.weight(.semibold))
                    .foregroundStyle(active ? palette.accent : palette.textMuted)
                Text(label)
                    .font(.caption.weight(active ? .bold : .medium))
                    .foregroundStyle(active ? palette.text : palette.textMuted)
                    .lineLimit(1)
            }
            .frame(maxWidth: .infinity)
            .frame(height: 36)
            .background(
                active ? palette.surface : Color.clear,
                in: RoundedRectangle(cornerRadius: 9)
            )
        }
    }

    private var christmasModeRow: some View {
        HStack(spacing: 10) {
            Image(systemName: "snowflake")
                .font(.system(size: 18))
                .foregroundStyle(store.state.christmasMode ? Color(red: 0.78, green: 0.20, blue: 0.20) : palette.textMuted)
            VStack(alignment: .leading, spacing: 2) {
                Text(store.strings.christmasModeLabel)
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(palette.text)
                Text(store.strings.settingsChristmasModeSub)
                    .font(.caption)
                    .foregroundStyle(palette.textMuted)
            }
            Spacer()
            Toggle(
                "",
                isOn: Binding(
                    get: { store.state.christmasMode },
                    set: { store.setChristmasMode($0) }
                )
            )
            .labelsHidden()
            .tint(palette.accent)
        }
    }

    // MARK: - Alarm Sound & Tone Info

    private var alarmSoundRow: some View {
        HStack(spacing: 10) {
            Image(systemName: store.state.muted ? "speaker.slash.fill" : "speaker.wave.2.fill")
                .font(.system(size: 17))
                .foregroundStyle(store.state.muted ? palette.alert : palette.accent)
            VStack(alignment: .leading, spacing: 2) {
                Text(store.strings.settingsSoundLabel)
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(palette.text)
                Text(store.state.muted ? store.strings.soundOff : store.strings.soundOn)
                    .font(.caption)
                    .foregroundStyle(palette.textMuted)
            }
            Spacer()
            Toggle(
                "",
                isOn: Binding(
                    get: { !store.state.muted },
                    set: { soundEnabled in store.setMuted(!soundEnabled) }
                )
            )
            .labelsHidden()
            .tint(palette.accent)
        }
    }

    private var alarmToneInfoRow: some View {
        HStack(spacing: 10) {
            Image(systemName: "music.note")
                .font(.system(size: 16))
                .foregroundStyle(palette.accent)
            VStack(alignment: .leading, spacing: 2) {
                Text(store.strings.settingsRingtoneLabel)
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(palette.text)
                Text(store.strings.defaultRingtoneLabel)
                    .font(.caption)
                    .foregroundStyle(palette.textMuted)
            }
            Spacer()
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 10)
        .background(palette.surfaceWarm, in: RoundedRectangle(cornerRadius: 10))
    }

    // MARK: - Starter Feed Reminder

    private var feedReminderSection: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack(spacing: 10) {
                Image(systemName: store.state.feedReminderEnabled ? "alarm.fill" : "bell.slash")
                    .font(.system(size: 17))
                    .foregroundStyle(store.state.feedReminderEnabled ? palette.accent : palette.textMuted)
                VStack(alignment: .leading, spacing: 2) {
                    Text(store.strings.settingsFeedReminderLabel)
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(palette.text)
                    Text(store.strings.feedReminderChipLabel(enabled: store.state.feedReminderEnabled, hhmm: reminderTimeFormatted))
                        .font(.caption)
                        .foregroundStyle(palette.textMuted)
                }
                Spacer()
                Toggle(
                    "",
                    isOn: Binding(
                        get: { store.state.feedReminderEnabled },
                        set: { enabled in
                            store.setFeedReminder(
                                enabled: enabled,
                                hour: store.state.feedReminderHour,
                                minute: store.state.feedReminderMinute
                            )
                        }
                    )
                )
                .labelsHidden()
                .tint(palette.accent)
            }

            if store.state.feedReminderEnabled {
                Button {
                    showFeedReminderSheet = true
                } label: {
                    HStack(spacing: 6) {
                        Image(systemName: "alarm")
                            .font(.caption.weight(.bold))
                        Text(store.strings.settingsFeedTimeAction(reminderTimeFormatted))
                            .font(.caption.weight(.bold))
                    }
                    .foregroundStyle(palette.accent)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 9)
                    .background(palette.accentSoft, in: RoundedRectangle(cornerRadius: 10))
                }
            }
        }
    }

    // MARK: - Account / Social & Local Server Rows

    private var socialShortcutRow: some View {
        Button {
            dismiss()
            onOpenSocial()
        } label: {
            HStack(spacing: 10) {
                Image(systemName: "person.3.fill")
                    .font(.system(size: 16))
                    .foregroundStyle(palette.accent)
                VStack(alignment: .leading, spacing: 2) {
                    Text(store.strings.socialTitle)
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(palette.text)
                    Text(accountSummary ?? store.strings.guestModeNote)
                        .font(.caption)
                        .foregroundStyle(palette.textMuted)
                        .lineLimit(1)
                }
                Spacer()
                Image(systemName: "chevron.right")
                    .font(.caption.weight(.semibold))
                    .foregroundStyle(palette.textMuted)
            }
            .padding(.horizontal, 12)
            .padding(.vertical, 10)
            .background(palette.surfaceWarm, in: RoundedRectangle(cornerRadius: 10))
        }
    }

    private var serverRow: some View {
        Button {
            showServerSettingsSheet = true
        } label: {
            HStack(spacing: 10) {
                Image(systemName: "server.rack")
                    .font(.system(size: 16))
                    .foregroundStyle(palette.accent)
                VStack(alignment: .leading, spacing: 2) {
                    Text(store.strings.settingsServerLabel)
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(palette.text)
                    Text(store.state.serverBaseUrl)
                        .font(.caption)
                        .foregroundStyle(palette.textMuted)
                        .lineLimit(1)
                }
                Spacer()
                Image(systemName: "chevron.right")
                    .font(.caption.weight(.semibold))
                    .foregroundStyle(palette.textMuted)
            }
            .padding(.horizontal, 12)
            .padding(.vertical, 10)
            .background(palette.surfaceWarm, in: RoundedRectangle(cornerRadius: 10))
        }
    }
}

private struct FeedReminderSheet: View {
    @Bindable var store: AppStateStore
    let palette: CrumbPalette
    @Environment(\.dismiss) private var dismiss

    @State private var enabled: Bool = true
    @State private var reminderDate: Date = Date()

    var body: some View {
        VStack(spacing: 0) {
            HStack {
                Text(store.strings.feedReminderDialogTitle)
                    .font(.headline)
                    .foregroundStyle(palette.text)
                Spacer()
                Button(store.strings.cancelBtn) {
                    dismiss()
                }
                .font(.subheadline)
                .foregroundStyle(palette.textMuted)
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 14)

            Divider().overlay(palette.divider)

            ScrollView(.vertical, showsIndicators: true) {
                VStack(alignment: .leading, spacing: 14) {
                    Text(store.strings.feedReminderDialogDesc)
                        .font(.caption)
                        .foregroundStyle(palette.textMuted)

                    HStack {
                        Text(store.strings.feedReminderEnableLabel)
                            .font(.subheadline.weight(.semibold))
                            .foregroundStyle(palette.text)
                        Spacer()
                        Toggle("", isOn: $enabled)
                            .labelsHidden()
                            .tint(palette.accent)
                    }
                    .padding(.horizontal, 12)
                    .padding(.vertical, 8)
                    .background(palette.surfaceWarm, in: RoundedRectangle(cornerRadius: 12))

                    if enabled {
                        Text(store.strings.feedReminderTimeLabel)
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(palette.textMuted)

                        DatePicker(
                            store.strings.feedReminderTimeLabel,
                            selection: $reminderDate,
                            displayedComponents: .hourAndMinute
                        )
                        .datePickerStyle(.wheel)
                        .labelsHidden()
                        .frame(maxWidth: .infinity)
                    }

                    Button {
                        let comps = Calendar.current.dateComponents([.hour, .minute], from: reminderDate)
                        store.setFeedReminder(
                            enabled: enabled,
                            hour: comps.hour ?? 9,
                            minute: comps.minute ?? 0
                        )
                        dismiss()
                    } label: {
                        Text(store.strings.saveBtn)
                            .font(.subheadline.weight(.bold))
                            .foregroundStyle(palette.onAccent)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 12)
                            .background(palette.accent, in: RoundedRectangle(cornerRadius: 10))
                    }
                }
                .padding(16)
            }
        }
        .background(palette.background.ignoresSafeArea())
        .presentationDetents([.medium, .large])
        .onAppear {
            enabled = store.state.feedReminderEnabled
            var comps = Calendar.current.dateComponents([.year, .month, .day], from: Date())
            comps.hour = store.state.feedReminderHour
            comps.minute = store.state.feedReminderMinute
            reminderDate = Calendar.current.date(from: comps) ?? Date()
        }
    }
}

private struct ServerSettingsSheet: View {
    @Bindable var store: AppStateStore
    let palette: CrumbPalette
    @Environment(\.dismiss) private var dismiss

    @State private var urlDraft: String = ""

    var body: some View {
        VStack(spacing: 0) {
            HStack {
                Text(store.strings.serverDialogTitle)
                    .font(.headline)
                    .foregroundStyle(palette.text)
                Spacer()
                Button(store.strings.cancelBtn) {
                    dismiss()
                }
                .font(.subheadline)
                .foregroundStyle(palette.textMuted)
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 14)

            Divider().overlay(palette.divider)

            ScrollView(.vertical, showsIndicators: true) {
                VStack(alignment: .leading, spacing: 12) {
                    Text(store.strings.serverUrlLabel)
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(palette.textMuted)

                    TextField("http://192.168.1.105:8765", text: $urlDraft)
                        .textFieldStyle(.plain)
                        .keyboardType(.URL)
                        .textInputAutocapitalization(.never)
                        .autocorrectionDisabled()
                        .padding(12)
                        .background(palette.surfaceWarm, in: RoundedRectangle(cornerRadius: 10))
                        .foregroundStyle(palette.text)

                    Text(store.strings.serverUrlHint)
                        .font(.caption)
                        .foregroundStyle(palette.textMuted)

                    if store.isCheckingHealth {
                        Text(store.strings.serverStatusChecking)
                            .font(.caption)
                            .foregroundStyle(palette.textMuted)
                    } else if let health = store.healthStatus {
                        Text(store.strings.serverStatusConnected(health.schemaVersion))
                            .font(.caption.weight(.bold))
                            .foregroundStyle(palette.success)
                    } else if let err = store.healthError {
                        Text(store.strings.serverStatusOffline(err))
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(palette.alert)
                    }

                    HStack(spacing: 8) {
                        Button {
                            Task { await store.checkServerHealth(customUrl: urlDraft) }
                        } label: {
                            Text(store.strings.serverTestConnectionBtn)
                                .font(.caption.weight(.bold))
                                .foregroundStyle(palette.accent)
                                .lineLimit(1)
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 10)
                                .padding(.horizontal, 8)
                                .background(palette.accentSoft, in: RoundedRectangle(cornerRadius: 10))
                        }

                        Button {
                            store.setServerBaseUrl(urlDraft)
                            Task { await store.syncAllBakes() }
                        } label: {
                            Text(store.strings.serverSyncAllBtn)
                                .font(.caption.weight(.bold))
                                .foregroundStyle(palette.text)
                                .lineLimit(1)
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 10)
                                .padding(.horizontal, 8)
                                .background(palette.surfaceWarm, in: RoundedRectangle(cornerRadius: 10))
                        }
                    }

                    Button {
                        let targetUrl = urlDraft
                        store.setServerBaseUrl(targetUrl)
                        dismiss()
                        Task { await store.restoreActiveBakesFromServer(overrideUrl: targetUrl) }
                    } label: {
                        Text(store.strings.serverRestoreActiveBtn)
                            .font(.caption.weight(.bold))
                            .foregroundStyle(palette.text)
                            .lineLimit(1)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 10)
                            .padding(.horizontal, 12)
                            .background(palette.surfaceWarm, in: RoundedRectangle(cornerRadius: 10))
                    }

                    Divider().overlay(palette.divider)

                    Button {
                        store.setServerBaseUrl(urlDraft)
                        dismiss()
                    } label: {
                        Text(store.strings.saveBtn)
                            .font(.subheadline.weight(.bold))
                            .foregroundStyle(palette.onAccent)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 12)
                            .background(palette.accent, in: RoundedRectangle(cornerRadius: 10))
                    }
                }
                .padding(16)
            }
            .scrollDismissesKeyboard(.interactively)
        }
        .background(palette.background.ignoresSafeArea())
        .presentationDetents([.medium, .large])
        .onAppear {
            urlDraft = store.state.serverBaseUrl
        }
    }
}
