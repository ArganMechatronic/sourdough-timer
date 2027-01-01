import SwiftUI
import CrumbCore

struct CrumbPalette: Sendable {
    let background: Color
    let surface: Color
    let surfaceWarm: Color
    let divider: Color
    let text: Color
    let textMuted: Color
    let accent: Color
    let accentLight: Color
    let accentSoft: Color
    let onAccent: Color
    let success: Color
    let successSoft: Color
    let alert: Color
    let alertSoft: Color
    let info: Color
    let infoSoft: Color
    let infoText: Color

    static func resolve(themeMode: ThemeMode, systemScheme: ColorScheme, christmasMode: Bool) -> CrumbPalette {
        let isDark: Bool
        switch themeMode {
        case .light: isDark = false
        case .dark: isDark = true
        case .system: isDark = (systemScheme == .dark)
        }

        if christmasMode {
            return isDark ? christmasDark : christmasLight
        }
        return isDark ? dark : light
    }

    static let light = CrumbPalette(
        background: Color(red: 0.980, green: 0.965, blue: 0.941), // #FAF6F0
        surface: .white,
        surfaceWarm: Color(red: 0.957, green: 0.929, blue: 0.886), // #F4EDE2
        divider: Color(red: 0.812, green: 0.753, blue: 0.671).opacity(0.45),
        text: Color(red: 0.173, green: 0.118, blue: 0.086), // #2C1E16
        textMuted: Color(red: 0.431, green: 0.357, blue: 0.306), // #6E5B4E
        accent: Color(red: 0.722, green: 0.420, blue: 0.153), // #B86B27
        accentLight: Color(red: 0.851, green: 0.557, blue: 0.243), // #D98E3E
        accentSoft: Color(red: 0.984, green: 0.941, blue: 0.894),
        onAccent: .white,
        success: Color(red: 0.184, green: 0.451, blue: 0.278),
        successSoft: Color(red: 0.914, green: 0.961, blue: 0.933),
        alert: Color(red: 0.769, green: 0.271, blue: 0.169),
        alertSoft: Color(red: 0.988, green: 0.925, blue: 0.910),
        info: Color(red: 0.169, green: 0.361, blue: 0.561),
        infoSoft: Color(red: 0.922, green: 0.953, blue: 0.980),
        infoText: Color(red: 0.169, green: 0.259, blue: 0.341) // #2B4257
    )

    static let dark = CrumbPalette(
        background: Color(red: 0.086, green: 0.067, blue: 0.051), // #16110D
        surface: Color(red: 0.129, green: 0.102, blue: 0.082),
        surfaceWarm: Color(red: 0.173, green: 0.133, blue: 0.106),
        divider: Color(red: 0.365, green: 0.298, blue: 0.243).opacity(0.45),
        text: Color(red: 0.961, green: 0.925, blue: 0.886),
        textMuted: Color(red: 0.722, green: 0.655, blue: 0.596),
        accent: Color(red: 0.878, green: 0.557, blue: 0.271),
        accentLight: Color(red: 0.941, green: 0.659, blue: 0.396), // #F0A865
        accentSoft: Color(red: 0.239, green: 0.169, blue: 0.114),
        onAccent: Color(red: 0.086, green: 0.067, blue: 0.051),
        success: Color(red: 0.294, green: 0.651, blue: 0.420),
        successSoft: Color(red: 0.114, green: 0.200, blue: 0.149),
        alert: Color(red: 0.898, green: 0.396, blue: 0.294),
        alertSoft: Color(red: 0.231, green: 0.118, blue: 0.098),
        info: Color(red: 0.420, green: 0.639, blue: 0.839),
        infoSoft: Color(red: 0.106, green: 0.165, blue: 0.220),
        infoText: Color(red: 0.796, green: 0.882, blue: 0.961) // #CBE1F5
    )

    static let christmasLight = CrumbPalette(
        background: light.background,
        surface: light.surface,
        surfaceWarm: light.surfaceWarm,
        divider: light.divider,
        text: light.text,
        textMuted: light.textMuted,
        accent: Color(red: 0.722, green: 0.196, blue: 0.180),
        accentLight: Color(red: 0.851, green: 0.337, blue: 0.306), // #D9564E
        accentSoft: Color(red: 0.988, green: 0.925, blue: 0.918),
        onAccent: .white,
        success: Color(red: 0.145, green: 0.420, blue: 0.271),
        successSoft: Color(red: 0.906, green: 0.957, blue: 0.925),
        alert: light.alert,
        alertSoft: light.alertSoft,
        info: light.info,
        infoSoft: light.infoSoft,
        infoText: light.infoText
    )

    static let christmasDark = CrumbPalette(
        background: dark.background,
        surface: dark.surface,
        surfaceWarm: dark.surfaceWarm,
        divider: dark.divider,
        text: dark.text,
        textMuted: dark.textMuted,
        accent: Color(red: 0.878, green: 0.353, blue: 0.314),
        accentLight: Color(red: 0.941, green: 0.486, blue: 0.447), // #F07C72
        accentSoft: Color(red: 0.231, green: 0.118, blue: 0.114),
        onAccent: .white,
        success: Color(red: 0.282, green: 0.659, blue: 0.439),
        successSoft: Color(red: 0.098, green: 0.196, blue: 0.141),
        alert: dark.alert,
        alertSoft: dark.alertSoft,
        info: dark.info,
        infoSoft: dark.infoSoft,
        infoText: dark.infoText
    )
}
