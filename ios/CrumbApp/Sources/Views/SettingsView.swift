import SwiftUI
import CrumbCore

struct SettingsView: View {
    @Bindable var store: AppStateStore
    let palette: CrumbPalette
    @Environment(\.dismiss) private var dismiss

    @State private var serverUrlDraft: String = ""
    @State private var reminderDate: Date = Date()

    var body: some View {
        NavigationStack {
            ScrollView {
                LazyVStack(alignment: .leading, spacing: 0) {
                    languageSection
                    Divider().overlay(palette.divider)

                    themeSection
                    Divider().overlay(palette.divider)

                    feedReminderSection
                    Divider().overlay(palette.divider)

                    serverSection
                }
            }
            .background(palette.background)
            .navigationTitle(store.strings.settingsTitle)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button(store.state.lang == .fr ? "Fermer" : "Close") {
                        dismiss()
                    }
                }
            }
            .onAppear {
                serverUrlDraft = store.state.serverBaseUrl
                var comps = Calendar.current.dateComponents([.year, .month, .day], from: Date())
                comps.hour = store.state.feedReminderHour
                comps.minute = store.state.feedReminderMinute
                reminderDate = Calendar.current.date(from: comps) ?? Date()
            }
        }
    }

    private var languageSection: some View {
        HStack {
            Text(store.strings.languageLabel)
                .font(.subheadline.weight(.semibold))
                .foregroundStyle(palette.text)
            Spacer()
            ForEach(AppLanguage.allCases, id: \.self) { lang in
                let selected = store.state.lang == lang
                Button(lang == .fr ? "FR" : "EN") {
                    store.setLanguage(lang)
                }
                .font(.caption.weight(.bold))
                .foregroundStyle(selected ? palette.onAccent : palette.text)
                .padding(.horizontal, 12)
                .padding(.vertical, 6)
                .background(selected ? palette.accent : palette.surfaceWarm, in: Capsule())
            }
        }
        .padding(16)
    }

    private var themeSection: some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack {
                Text(store.strings.themeLabel)
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(palette.text)
                Spacer()
                ForEach(ThemeMode.allCases, id: \.self) { mode in
                    let selected = store.state.themeMode == mode
                    Button(modeLabel(mode)) {
                        store.setThemeMode(mode)
                    }
                    .font(.caption.weight(.semibold))
                    .foregroundStyle(selected ? palette.onAccent : palette.text)
                    .padding(.horizontal, 10)
                    .padding(.vertical, 6)
                    .background(selected ? palette.accent : palette.surfaceWarm, in: Capsule())
                }
            }

            Toggle(
                store.strings.christmasModeLabel,
                isOn: Binding(
                    get: { store.state.christmasMode },
                    set: { store.setChristmasMode($0) }
                )
            )
            .tint(palette.accent)
        }
        .padding(16)
    }

    private var feedReminderSection: some View {
        VStack(alignment: .leading, spacing: 10) {
            Toggle(
                store.strings.feedReminderLabel,
                isOn: Binding(
                    get: { store.state.feedReminderEnabled },
                    set: { enabled in
                        let comps = Calendar.current.dateComponents([.hour, .minute], from: reminderDate)
                        store.setFeedReminder(enabled: enabled, hour: comps.hour ?? 9, minute: comps.minute ?? 0)
                    }
                )
            )
            .tint(palette.accent)

            if store.state.feedReminderEnabled {
                DatePicker(
                    store.state.lang == .fr ? "Heure" : "Time",
                    selection: $reminderDate,
                    displayedComponents: .hourAndMinute
                )
                .onChange(of: reminderDate) { _, newDate in
                    let comps = Calendar.current.dateComponents([.hour, .minute], from: newDate)
                    store.setFeedReminder(
                        enabled: store.state.feedReminderEnabled,
                        hour: comps.hour ?? 9,
                        minute: comps.minute ?? 0
                    )
                }
            }
        }
        .padding(16)
    }

    private var serverSection: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text(store.strings.serverUrlLabel)
                .font(.subheadline.weight(.semibold))
                .foregroundStyle(palette.text)

            TextField("http://192.168.1.10:8765", text: $serverUrlDraft)
                .textFieldStyle(.plain)
                .keyboardType(.URL)
                .textInputAutocapitalization(.never)
                .autocorrectionDisabled()
                .padding(10)
                .background(palette.surfaceWarm, in: RoundedRectangle(cornerRadius: 8))

            HStack(spacing: 10) {
                Button(store.state.lang == .fr ? "Enregistrer & Tester" : "Save & Test") {
                    store.setServerBaseUrl(serverUrlDraft)
                    Task { await store.checkServerHealth() }
                }
                .buttonStyle(CrumbTonalButtonStyle(bg: palette.accentSoft, fg: palette.accent))

                Button(store.state.lang == .fr ? "Tout synchroniser" : "Sync All") {
                    store.setServerBaseUrl(serverUrlDraft)
                    Task { await store.syncAllBakes() }
                }
                .buttonStyle(CrumbTonalButtonStyle(bg: palette.accent, fg: palette.onAccent))
            }

            if let health = store.healthStatus {
                Text("Connected • schema v\(health.schemaVersion)")
                    .font(.caption)
                    .foregroundStyle(palette.success)
            }
        }
        .padding(16)
    }

    private func modeLabel(_ mode: ThemeMode) -> String {
        switch mode {
        case .system: return "Auto"
        case .light: return store.state.lang == .fr ? "Clair" : "Light"
        case .dark: return store.state.lang == .fr ? "Sombre" : "Dark"
        }
    }
}
