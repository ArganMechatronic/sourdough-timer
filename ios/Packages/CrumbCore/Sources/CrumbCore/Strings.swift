import Foundation

public struct CrumbStrings: Sendable {
    public let appTitle: String
    public let appSubtitle: String
    public let tabTimer: String
    public let tabRecipe: String
    public let tabStats: String
    public let tabSocial: String

    public let stagePrepShort: String
    public let stageBulkShort: String
    public let stageShape1Short: String
    public let stageFridgeShort: String
    public let stageBakeShort: String
    public let stageCoolShort: String

    public let btnStart: String
    public let btnPause: String
    public let btnResume: String
    public let btnReset: String
    public let btnDone: String
    public let elapsedLabel: String
    public let remainingLabel: String
    public let expectedFinishLabel: String

    public let flourAmountLabel: String
    public let loafCountLabel: String
    public let hydrationLabel: String
    public let ambientTempLabel: String
    public let autoDetectTempBtn: String
    public let seedsLabel: String
    public let flourMixLabel: String

    public let shapingTitle: String
    public let shapingRestDesc: String
    public let proceedToColdProofBtn: String
    public let coldProofTitle: String
    public let coldProofDesc: String
    public let putInFridgeBtn: String
    public let bakeOneLoafBtn: String
    public let bakeAllLoavesBtn: String
    public let ovenTitle: String
    public let ovenClosedLabel: String
    public let ovenOpenLabel: String
    public let ovenUpsideDownLabel: String
    public let moveToCoolingBtn: String
    public let completedTitle: String
    public let coolingTitle: String
    public let bakeNameLabel: String
    public let bakeNameHint: String
    public let startNewBakeBtn: String
    public let syncNowBtn: String

    public let statsTitle: String
    public let statsTotalBatches: String
    public let statsTotalLoaves: String
    public let statsTotalFlour: String
    public let statsAvgHydration: String
    public let statsAvgBulk: String
    public let statsAvgColdProof: String
    public let statsWeeklyStreak: String
    public let statsColdProofDist: String
    public let statsSingleVsMulti: String
    public let statsHydrationSweetSpot: String
    public let statsRecentBakes: String

    public let socialTitle: String
    public let signInGoogleBtn: String
    public let signOutBtn: String
    public let guestModeNote: String
    public let leaderboardTitle: String
    public let familyTitle: String
    public let createFamilyBtn: String
    public let joinFamilyBtn: String
    public let leaveFamilyBtn: String
    public let familyActiveBakesTitle: String

    public let settingsTitle: String
    public let serverUrlLabel: String
    public let languageLabel: String
    public let themeLabel: String
    public let christmasModeLabel: String
    public let feedReminderLabel: String

    public func perLoafWeightLabel(loaves: Int, singleGrams: Int, totalGrams: Int, isFr: Bool) -> String {
        if loaves > 1 {
            return isFr
                ? "Diviser en \(loaves) pâtons • ~\(singleGrams)g chacun (\(totalGrams)g total)"
                : "Divide into \(loaves) loaves • ~\(singleGrams)g each (\(totalGrams)g total)"
        } else {
            return isFr
                ? "1 pain • ~\(singleGrams)g / pain"
                : "1 loaf • ~\(singleGrams)g / loaf"
        }
    }

    public func stageLabel(_ stage: BakeStage) -> String {
        switch stage {
        case .preparation: return stagePrepShort
        case .bulkFermentation: return stageBulkShort
        case .firstShaping: return stageShape1Short
        case .coldProof: return stageFridgeShort
        case .baking: return stageBakeShort
        case .completed: return stageCoolShort
        }
    }

    public static func forLang(_ lang: AppLanguage) -> CrumbStrings {
        lang == .fr ? fr : en
    }

    public static let fr = CrumbStrings(
        appTitle: "Crumb",
        appSubtitle: "Make loaf, not war",
        tabTimer: "Minuteur",
        tabRecipe: "Recette",
        tabStats: "Stats",
        tabSocial: "Famille",
        stagePrepShort: "Prépa",
        stageBulkShort: "Pointage",
        stageShape1Short: "Façonnage",
        stageFridgeShort: "Frigo",
        stageBakeShort: "Four",
        stageCoolShort: "Grille",
        btnStart: "Démarrer",
        btnPause: "Pause",
        btnResume: "Reprendre",
        btnReset: "Réinitialiser",
        btnDone: "Terminer",
        elapsedLabel: "Écoulé",
        remainingLabel: "Restant",
        expectedFinishLabel: "Fin prévue",
        flourAmountLabel: "Farine totale",
        loafCountLabel: "Nombre de pains",
        hydrationLabel: "Hydratation",
        ambientTempLabel: "Temp. ambiante",
        autoDetectTempBtn: "Météo locale",
        seedsLabel: "Graines",
        flourMixLabel: "Mélange de farines",
        shapingTitle: "Façonnage",
        shapingRestDesc: "Façonnez votre pâte en boule, couvrez et laissez détendre.",
        proceedToColdProofBtn: "Banneton & Frigo",
        coldProofTitle: "Banneton & Frigo",
        coldProofDesc: "Chronomètre de fermentation lente au réfrigérateur (fenêtre 8h–24h).",
        putInFridgeBtn: "Mettre au frigo",
        bakeOneLoafBtn: "Cuire 1 pain",
        bakeAllLoavesBtn: "Cuire toute la fournée",
        ovenTitle: "Cuisson au four",
        ovenClosedLabel: "1. Cocotte fermée",
        ovenOpenLabel: "2. Cocotte ouverte",
        ovenUpsideDownLabel: "3. Pain retourné",
        moveToCoolingBtn: "Pain sorti — Grille",
        completedTitle: "Cuisson terminée !",
        coolingTitle: "Refroidissement sur grille",
        bakeNameLabel: "Nom du pain",
        bakeNameHint: "Nom optionnel (ex: Campagne du dimanche)",
        startNewBakeBtn: "Nouvelle cuisson",
        syncNowBtn: "Synchroniser",
        statsTitle: "Statistiques",
        statsTotalBatches: "Fournées",
        statsTotalLoaves: "Pains",
        statsTotalFlour: "Farine totale",
        statsAvgHydration: "Hydratation moy.",
        statsAvgBulk: "Pointage moy.",
        statsAvgColdProof: "Frigo moy.",
        statsWeeklyStreak: "Série hebdo",
        statsColdProofDist: "Fenêtre frigo",
        statsSingleVsMulti: "Fournées 1 vs plusieurs pains",
        statsHydrationSweetSpot: "Zone d'hydratation",
        statsRecentBakes: "Cuissons récentes",
        socialTitle: "Classement & Famille",
        signInGoogleBtn: "Se connecter avec Google",
        signOutBtn: "Se déconnecter",
        guestModeNote: "Facultatif — la panification locale fonctionne hors ligne sans compte.",
        leaderboardTitle: "Classement des boulangers",
        familyTitle: "Partage Famille",
        createFamilyBtn: "Créer une famille",
        joinFamilyBtn: "Rejoindre avec un code",
        leaveFamilyBtn: "Quitter la famille",
        familyActiveBakesTitle: "Cuissons actives de la famille",
        settingsTitle: "Réglages",
        serverUrlLabel: "URL du serveur",
        languageLabel: "Langue",
        themeLabel: "Apparence",
        christmasModeLabel: "Mode Noël",
        feedReminderLabel: "Rappel levain"
    )

    public static let en = CrumbStrings(
        appTitle: "Crumb",
        appSubtitle: "Make loaf, not war",
        tabTimer: "Timer",
        tabRecipe: "Recipe",
        tabStats: "Stats",
        tabSocial: "Family",
        stagePrepShort: "Prep",
        stageBulkShort: "Bulk",
        stageShape1Short: "Shaping",
        stageFridgeShort: "Fridge",
        stageBakeShort: "Oven",
        stageCoolShort: "Cool",
        btnStart: "Start",
        btnPause: "Pause",
        btnResume: "Resume",
        btnReset: "Reset",
        btnDone: "Done",
        elapsedLabel: "Elapsed",
        remainingLabel: "Remaining",
        expectedFinishLabel: "Expected finish",
        flourAmountLabel: "Total flour",
        loafCountLabel: "Loaf count",
        hydrationLabel: "Hydration",
        ambientTempLabel: "Room temp",
        autoDetectTempBtn: "Local weather",
        seedsLabel: "Seeds",
        flourMixLabel: "Flour blend",
        shapingTitle: "Shaping",
        shapingRestDesc: "Shape dough into a tight round, cover, and let rest.",
        proceedToColdProofBtn: "Banneton & Fridge",
        coldProofTitle: "Banneton & Fridge",
        coldProofDesc: "Cold proof chronometer in the refrigerator (recommended 8h–24h window).",
        putInFridgeBtn: "Put in Fridge",
        bakeOneLoafBtn: "Bake 1 loaf",
        bakeAllLoavesBtn: "Bake all loaves together",
        ovenTitle: "Oven Baking",
        ovenClosedLabel: "1. Dutch oven closed",
        ovenOpenLabel: "2. Dutch oven open",
        ovenUpsideDownLabel: "3. Upside down",
        moveToCoolingBtn: "Bread is out — Cool",
        completedTitle: "Bake Completed!",
        coolingTitle: "Cool Down on Wire Rack",
        bakeNameLabel: "Bake name",
        bakeNameHint: "Optional label (e.g., Sunday Country Loaf)",
        startNewBakeBtn: "Start New Bake",
        syncNowBtn: "Sync",
        statsTitle: "Stats",
        statsTotalBatches: "Batches",
        statsTotalLoaves: "Loaves",
        statsTotalFlour: "Total flour",
        statsAvgHydration: "Avg hydration",
        statsAvgBulk: "Avg bulk",
        statsAvgColdProof: "Avg fridge",
        statsWeeklyStreak: "Weekly streak",
        statsColdProofDist: "Cold proof distribution",
        statsSingleVsMulti: "Single vs Multi-loaf batches",
        statsHydrationSweetSpot: "Hydration sweet spot",
        statsRecentBakes: "Recent Bakes",
        socialTitle: "Leaderboard & Family",
        signInGoogleBtn: "Sign in with Google",
        signOutBtn: "Sign out",
        guestModeNote: "Optional — core baking works 100% offline without signing in.",
        leaderboardTitle: "Baker Leaderboard",
        familyTitle: "Family Sharing",
        createFamilyBtn: "Create Family",
        joinFamilyBtn: "Join with Invite Code",
        leaveFamilyBtn: "Leave Family",
        familyActiveBakesTitle: "Family Active Bakes",
        settingsTitle: "Settings",
        serverUrlLabel: "Server URL",
        languageLabel: "Language",
        themeLabel: "Appearance",
        christmasModeLabel: "Christmas mode",
        feedReminderLabel: "Starter reminder"
    )
}
