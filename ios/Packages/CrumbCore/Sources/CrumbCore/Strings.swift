import Foundation

public struct CrumbStrings: Equatable, Sendable {
    public let lang: AppLanguage

    public init(lang: AppLanguage) {
        self.lang = lang
    }

    public static let fr = CrumbStrings(lang: .fr)
    public static let en = CrumbStrings(lang: .en)

    public static func forLang(_ lang: AppLanguage) -> CrumbStrings {
        lang == .fr ? fr : en
    }

    private var isFr: Bool { lang == .fr }

    // MARK: - Brand, Chrome & Navigation

    public var appTitle: String { "Crumb" }
    public var appSubtitle: String { "Make loaf, not war" }
    public var soundOn: String { isFr ? "Son" : "Sound" }
    public var soundOff: String { isFr ? "Muet" : "Muted" }
    public var themeSystem: String { isFr ? "Auto" : "Auto" }
    public var themeLight: String { isFr ? "Clair" : "Light" }
    public var themeDark: String { isFr ? "Sombre" : "Dark" }
    public var themeToggleDesc: String { isFr ? "Changer le thème" : "Switch theme" }

    public func themeLabel(_ mode: ThemeMode) -> String {
        switch mode {
        case .system: return themeSystem
        case .light: return themeLight
        case .dark: return themeDark
        }
    }

    public var tabTimer: String { isFr ? "Minuteur" : "Timer" }
    public var tabRecipe: String { isFr ? "Recette" : "Recipe" }
    public var tabStats: String { isFr ? "Stats" : "Stats" }
    public var tabSocial: String { isFr ? "Famille" : "Family" }

    // MARK: - Stage Stepper & Timeline

    public var stagePrepShort: String { isFr ? "Prépa" : "Prep" }
    public var stageBulkShort: String { isFr ? "Pointage" : "Bulk" }
    public var stageShape1Short: String { isFr ? "Façonnage" : "Shaping" }
    public var stageShape2Short: String { "Banneton" }
    public var stageFridgeShort: String { isFr ? "Frigo" : "Fridge" }
    public var stageBakeShort: String { isFr ? "Four" : "Oven" }
    public var stageCoolShort: String { isFr ? "Grille" : "Cool" }
    public var stageDoneShort: String { isFr ? "Fini" : "Done" }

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

    public func timelineViewingBanner(_ activeLabel: String) -> String {
        isFr ? "Étape active : \(activeLabel)" : "Active step: \(activeLabel)"
    }

    public var timelineReturnActiveBtn: String { isFr ? "Revenir" : "Return" }
    public var previewStageTag: String { isFr ? "Aperçu" : "Preview" }
    public var previewCompletedTag: String { isFr ? "Terminée" : "Completed" }

    // MARK: - Multi-Bake Switcher

    public var addBakeBtn: String { isFr ? "Nouveau pain" : "New bake" }
    public var removeBakeTitle: String { isFr ? "Supprimer ce pain ?" : "Remove this bake?" }
    public func removeBakeDesc(_ bakeName: String) -> String {
        isFr
            ? "Les minuteurs et alarmes programmées de \(bakeName) seront annulés."
            : "Timers and scheduled alarms for \(bakeName) will be cancelled."
    }
    public var removeBakeConfirm: String { isFr ? "Supprimer" : "Remove" }
    public func toastBakeAdded(_ name: String) -> String { isFr ? "\(name) ajouté." : "\(name) added." }
    public func toastBakeRemoved(_ name: String) -> String { isFr ? "\(name) supprimé." : "\(name) removed." }
    public var toastMaxBakes: String {
        isFr ? "Nombre maximum de pains simultanés atteint." : "Maximum number of concurrent bakes reached."
    }

    // MARK: - Common Buttons & Timer Status

    public var btnStart: String { isFr ? "Démarrer" : "Start" }
    public var btnPause: String { isFr ? "Pause" : "Pause" }
    public var btnResume: String { isFr ? "Reprendre" : "Resume" }
    public var btnRestart: String { isFr ? "Relancer" : "Restart" }
    public var btnReset: String { isFr ? "Réinitialiser" : "Reset" }
    public var btnDone: String { isFr ? "Terminer" : "Done" }
    public var cancelBtn: String { isFr ? "Annuler" : "Cancel" }
    public var confirmReset: String { isFr ? "Réinitialiser" : "Reset" }
    public var closeBtn: String { isFr ? "Fermer" : "Close" }
    public var saveBtn: String { isFr ? "Enregistrer" : "Save" }
    public var ackBtn: String { isFr ? "OK, c'est fait" : "Done" }
    public var silenceBtn: String { isFr ? "Couper la sonnerie" : "Silence alarm" }

    public var elapsedLabel: String { isFr ? "Écoulé" : "Elapsed" }
    public var remainingLabel: String { isFr ? "Restant" : "Remaining" }
    public var expectedFinishLabel: String { isFr ? "Fin prévue" : "Expected finish" }
    public var expectedFinishSub: String { isFr ? "Fin de fermentation" : "Bulk fermentation target" }

    public var statusIdle: String { isFr ? "Prêt à démarrer" : "Ready to start" }
    public var statusRunning: String { isFr ? "Fermentation en cours" : "Fermentation running" }
    public var statusShapingRunning: String { isFr ? "Repos en cours" : "Bench rest running" }
    public var statusShapingFinished: String { isFr ? "Repos terminé" : "Rest complete" }
    public var statusBakingRunning: String { isFr ? "Cuisson en cours" : "Baking" }
    public var statusOvenPaused: String { isFr ? "Four en pause" : "Oven paused" }
    public var statusPaused: String { isFr ? "En pause" : "Paused" }
    public var statusFinished: String { isFr ? "Fermentation terminée" : "Fermentation complete" }
    public var statusCoolingRunning: String { isFr ? "Refroidissement" : "Cooling on rack" }
    public var statusCoolingFinished: String { isFr ? "Prêt à trancher" : "Ready to slice" }

    public var resetModalTitle: String { isFr ? "Réinitialiser la panification ?" : "Reset current bake?" }
    public var resetModalDesc: String {
        isFr
            ? "La progression en cours et les alarmes programmées seront remises à zéro."
            : "The current bake progress and scheduled alarms will be cleared."
    }

    // MARK: - Stage Info & Preparation / Recipe

    public var stageInfoDesc: String { isFr ? "Conseils d'étape" : "Stage tips" }
    public var prepTipsTitle: String { isFr ? "Farines et levain" : "Flour & starter notes" }

    public func prepFlourTip(whiteG: Int, wholeG: Int, ryeG: Int) -> String {
        isFr
            ? "Mélange recommandé : \(whiteG)g blé blanche, \(wholeG)g complète ou grand épeautre, \(ryeG)g seigle."
            : "Recommended blend: \(whiteG)g white wheat, \(wholeG)g wholemeal or spelt, \(ryeG)g rye."
    }

    public func prepStarterTip(minStarterG: Int, maxStarterG: Int, waterG: Int, flourG: Int) -> String {
        isFr
            ? "Levain du matin : \(minStarterG)–\(maxStarterG)g levain mature + \(waterG)g eau + \(flourG)g farine."
            : "Morning starter: \(minStarterG)–\(maxStarterG)g mature starter + \(waterG)g water + \(flourG)g flour."
    }

    public var bulkFoldTip: String {
        isFr
            ? "Effectuez 6 séries de rabats régulièrement espacées pendant le pointage pour renforcer le gluten."
            : "Perform 6 evenly spaced sets of stretch & folds across bulk fermentation to build gluten strength."
    }

    public var seedSoakerTip: String {
        isFr
            ? "Graines : faites-les tremper dans 1:1 d'eau tiède pendant l'autolyse puis incorporez au 2e rabat."
            : "Seeds: soak 1:1 in warm water during autolyse, then fold or laminate in during the 2nd fold."
    }

    public var ambientTempTip: String {
        isFr
            ? "Le pointage s'adapte à la température, au mélange de farines et à l'hydratation : ~5h00 à 22°C en campagne, plus court au chaud ou riche en seigle."
            : "Bulk fermentation adapts to temperature, flour blend, and hydration: ~5h00 at 22°C for Classic Country, faster when warmer or higher in rye and hydration."
    }

    public var dynamicBulkAdaptHint: String {
        isFr
            ? "Le pointage se recalcule automatiquement selon les relevés de température et la météo horaire."
            : "Bulk time automatically recalculates from temperature readings and hourly weather forecasts."
    }

    public var ingredientsTitle: String { isFr ? "Ingrédients" : "Ingredients" }
    public var ingredientsHint: String { isFr ? "Cochez chaque ingrédient" : "Check off each ingredient" }
    public var prepTitle: String { isFr ? "Étapes de préparation" : "Preparation steps" }
    public var prepHint: String { isFr ? "Du levain jusqu'au refroidissement" : "From starter feed to cooling" }
    public var prepMixingTitle: String { isFr ? "Mise en pâte" : "Mixing & Starter" }
    public var proceedToBulkBtn: String { isFr ? "Passer au pointage" : "Continue to Bulk" }
    public var goToTimer: String { isFr ? "Ouvrir le minuteur" : "Open Bake Timer" }

    public var flourAmountLabel: String { isFr ? "Farine totale" : "Total flour" }
    public var flourInputHint: String { "100 – 10000 g" }
    public var loafCountLabel: String { isFr ? "Nombre de pains" : "Loaf count" }
    public var scalingLockedNote: String {
        isFr
            ? "Réinitialisez la cuisson en cours pour modifier la farine ou le nombre de pains."
            : "Reset the active bake to change flour weight or loaf count."
    }

    public func loafSingleWeightReadout(loaves: Int, singleGrams: Int, totalGrams: Int) -> String {
        if loaves > 1 {
            return isFr
                ? "\(loaves) pains • ~\(singleGrams)g / pain • \(totalGrams)g total"
                : "\(loaves) loaves • ~\(singleGrams)g / loaf • \(totalGrams)g total"
        } else {
            return isFr
                ? "1 pain • ~\(totalGrams)g de pâte"
                : "1 loaf • ~\(totalGrams)g dough"
        }
    }

    public func prepBatchSummary(flourGrams: Int, loaves: Int, doughGrams: Int) -> String {
        if loaves > 1 {
            return isFr
                ? "\(flourGrams)g farine • \(loaves) pains • ~\(doughGrams)g"
                : "\(flourGrams)g flour • \(loaves) loaves • ~\(doughGrams)g"
        } else {
            return isFr
                ? "\(flourGrams)g farine • 1 pain • ~\(doughGrams)g"
                : "\(flourGrams)g flour • 1 loaf • ~\(doughGrams)g"
        }
    }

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

    public var flourMixLabel: String { isFr ? "Mélange de farines & graines" : "Flour & seed blend" }
    public var presetClassic: String { isFr ? "Campagne" : "Classic" }
    public var presetTartine: String { "Tartine 90/10" }
    public var presetWholemeal: String { isFr ? "Complet" : "Wholemeal" }
    public var presetRye: String { isFr ? "Seigle & Blé" : "Rye & Wheat" }
    public var presetSeeded: String { isFr ? "Aux Graines" : "Seeded" }
    public var presetCustom: String { isFr ? "Personnalisé" : "Custom" }

    public func presetLabel(_ preset: FlourMixPreset) -> String {
        switch preset {
        case .classicCountry: return presetClassic
        case .tartineCountry: return presetTartine
        case .wholemealHearth: return presetWholemeal
        case .ryeWheat: return presetRye
        case .seededMultigrain: return presetSeeded
        }
    }

    public var flourWhiteLabel: String { isFr ? "Blé blanche" : "White wheat" }
    public var flourWholemealLabel: String { isFr ? "Complète" : "Wholemeal" }
    public var flourRyeLabel: String { isFr ? "Seigle" : "Rye" }
    public var flourSpeltLabel: String { isFr ? "Grand épeautre" : "Spelt" }
    public var seedsLabel: String { isFr ? "Graines" : "Seeds" }
    public var hydrationLabel: String { isFr ? "Hydratation" : "Hydration" }

    public var ambientTempLabel: String { isFr ? "Temp. ambiante" : "Room temp" }
    public var autoDetectTempBtn: String { isFr ? "Météo locale" : "Local weather" }
    public var ambientTempDetectDesc: String {
        isFr ? "Estimer via météo locale ou capteur" : "Estimate from local weather or sensor"
    }
    public func ambientTempBulkEst(_ duration: String) -> String {
        isFr ? "Pointage ~\(duration)" : "Bulk ~\(duration)"
    }
    public func toastTempFromSensor(_ temp: String) -> String {
        isFr ? "Capteur ambiant : \(temp)" : "Ambient sensor: \(temp)"
    }
    public func toastTempFromWeather(outdoor: String, kitchen: String) -> String {
        isFr
            ? "Extérieur \(outdoor) • cuisine estimée \(kitchen)"
            : "Outside \(outdoor) • est. kitchen \(kitchen)"
    }
    public var toastTempUnavailable: String {
        isFr
            ? "Impossible d'estimer la température. Ajustez manuellement."
            : "Could not detect temperature. Adjust manually."
    }

    public var autolyseTitle: String { "Autolyse" }
    public var autolyseOptionalTag: String { isFr ? "Optionnel" : "Optional" }
    public var autolyseDoneLabel: String { isFr ? "Prêt pour le levain" : "Ready for starter" }
    public var alertAutolyseTitle: String { isFr ? "Autolyse terminée !" : "Autolyse complete!" }
    public func alertAutolyseSub(minutes: Int, clock: String) -> String {
        isFr ? "Autolyse — \(minutes) min terminée à \(clock)" : "Autolyse — \(minutes) min finished at \(clock)"
    }
    public func ongoingAutolyseSubtitle(_ clock: String) -> String {
        isFr ? "Autolyse • fin à \(clock)" : "Autolyse • finishes at \(clock)"
    }

    // MARK: - Bulk Fermentation & Schedule

    public var scheduleTitle: String { isFr ? "Programme de fermentation" : "Fermentation schedule" }
    public func validatedCount(_ done: Int, total: Int) -> String {
        isFr ? "\(done) / \(total) validées" : "\(done) / \(total) done"
    }
    public var nextStepPrefix: String { isFr ? "Prochaine étape : " : "Next step: " }
    public func scheduledAt(clock: String, offset: String) -> String {
        isFr ? "Prévue à \(clock) • \(offset)" : "Scheduled at \(clock) • \(offset)"
    }
    public var allDoneTitle: String {
        isFr ? "Toutes les étapes sont terminées" : "All steps completed"
    }
    public var allDoneSub: String {
        isFr ? "Ta pâte est prête pour le façonnage !" : "Your dough is ready for shaping!"
    }
    public func startEst(_ clock: String) -> String {
        isFr ? "Départ estimé : \(clock)" : "Estimated start: \(clock)"
    }
    public func startReal(_ clock: String) -> String {
        isFr ? "Départ : \(clock)" : "Started: \(clock)"
    }
    public var stepValidated: String { isFr ? "Validé" : "Done" }
    public var stepReached: String { isFr ? "Heure atteinte" : "Time reached" }
    public func stepIn(_ duration: String) -> String {
        isFr ? "Dans \(duration)" : "In \(duration)"
    }
    public var badgeDone: String { isFr ? "Terminée" : "Done" }
    public var badgeDue: String { isFr ? "À faire !" : "Due now!" }
    public var badgeCurrent: String { isFr ? "En cours" : "Up next" }
    public var badgeUpcoming: String { isFr ? "À venir" : "Upcoming" }

    public func expectedFinishGenericBulkSub(_ duration: String) -> String {
        isFr ? "Fin de fermentation • \(duration)" : "Bulk fermentation • \(duration)"
    }
    public func dynamicBulkForecastLabel(_ pointsCount: Int) -> String {
        isFr ? "Prévision horaire active (\(pointsCount) pts)" : "Hourly forecast active (\(pointsCount) pts)"
    }
    public var dynamicBulkLiveTempLabel: String { isFr ? "Temp. pointage" : "Bulk temp" }
    public func dynamicBulkRecalculated(_ duration: String) -> String {
        isFr ? "Pointage recalculé : ~\(duration)" : "Bulk recalculated: ~\(duration)"
    }
    public var proceedFirstShapingBtn: String {
        isFr ? "Passer au façonnage" : "Proceed to Shaping"
    }

    // MARK: - Shaping & Cold Proof

    public var shapingTitle: String { isFr ? "Façonnage" : "Shaping" }
    public var firstShapingTitle: String { isFr ? "Façonnage" : "Shaping" }
    public var shapingRestDesc: String {
        isFr
            ? "Façonnez votre pâte en boule, couvrez et laissez détendre."
            : "Shape dough into a tight round, cover, and let rest."
    }
    public func firstShapingDesc(_ minutes: Int) -> String {
        isFr
            ? "Façonnez la pâte, couvrez et laissez reposer \(minutes) min."
            : "Shape dough into a round, cover, and wait \(minutes) min."
    }
    public func firstShapingWaitLabel(_ minutes: Int) -> String {
        isFr ? "Repos couvert • \(minutes) min" : "Covered rest • \(minutes) min"
    }
    public var firstShapingDoneTitle: String { isFr ? "Détente terminée" : "Shaping rest complete" }
    public var firstShapingDoneSub: String {
        isFr
            ? "La pâte est prête pour le façonnage en banneton."
            : "Your dough is relaxed and ready for banneton shaping."
    }
    public var expectedFinishRestLabel: String { isFr ? "Fin du repos" : "Rest finishes" }
    public func expectedFinishRestSub(_ minutes: Int) -> String {
        isFr ? "Détente après façonnage • \(minutes) min" : "Covered shaping rest • \(minutes) min"
    }
    public var proceedToColdProofBtn: String { isFr ? "Banneton & Frigo" : "Banneton & Fridge" }
    public var proceedSecondShapingBtn: String { isFr ? "Banneton & Frigo" : "Banneton & Fridge" }

    public func shapingPerLoafReadout(loaves: Int, singleGrams: Int, totalGrams: Int) -> String {
        if loaves > 1 {
            return isFr
                ? "Divisez en \(loaves) pâtons • ~\(singleGrams)g chacun (\(totalGrams)g total)"
                : "Divide into \(loaves) loaves • ~\(singleGrams)g each (\(totalGrams)g total)"
        } else {
            return isFr ? "~\(singleGrams)g / pain" : "~\(singleGrams)g / loaf"
        }
    }

    public func coldProofShapePerLoaf(loaves: Int, singleGrams: Int) -> String {
        if loaves > 1 {
            return isFr
                ? "Façonnez \(loaves) pâtons • ~\(singleGrams)g chacun"
                : "Shape \(loaves) loaves • ~\(singleGrams)g each"
        } else {
            return isFr ? "Façonnez le pâton • ~\(singleGrams)g" : "Shape 1 loaf • ~\(singleGrams)g"
        }
    }

    public var secondShapingTitle: String { "Banneton" }
    public var secondShapingDesc: String {
        isFr
            ? "Façonnez votre pâton en tension et placez-le dans le banneton fariné avant le réfrigérateur."
            : "Shape the loaf with surface tension and place it in a floured banneton before going into the fridge."
    }
    public func secondShapingStep1(loaves: Int, singleGrams: Int) -> String {
        if loaves > 1 {
            return isFr
                ? "Façonnez les \(loaves) pâtons (~\(singleGrams)g chacun) en bâtard ou en miche."
                : "Shape all \(loaves) loaves (~\(singleGrams)g each) into tight batards or rounds."
        } else {
            return isFr
                ? "Façonnez le pâton en bâtard ou en miche bien tendue."
                : "Shape the dough into a tight batard or round with good surface tension."
        }
    }
    public var secondShapingStep2: String {
        isFr
            ? "Placez soudure vers le haut dans un banneton fariné, farine de riz recommandée, et couvrez."
            : "Place seam-side up in a floured banneton, rice flour preferred, and cover."
    }

    public var coldProofTitle: String { isFr ? "Banneton & Frigo" : "Banneton & Fridge" }
    public var coldProofDesc: String {
        isFr
            ? "Chronomètre de fermentation lente au réfrigérateur (fenêtre 8h–24h)."
            : "Cold proof chronometer in the refrigerator (recommended 8h–24h window)."
    }
    public var putInFridgeBtn: String { isFr ? "Mettre au frigo" : "Put in Fridge" }
    public var coldProofElapsedLabel: String {
        isFr ? "Temps au réfrigérateur" : "Time in refrigerator"
    }
    public var coldProofWindowLabel: String {
        isFr ? "Fenêtre recommandée : 8h à 24h" : "Recommended window: 8h–24h"
    }
    public var coldProofStatusUnder: String {
        isFr ? "Moins de 8h — fermentation lente en cours" : "Under 8h — cold fermentation in progress"
    }
    public var coldProofStatusOptimal: String {
        isFr ? "Optimal 8h–24h — prêt pour la cuisson" : "Optimal 8h–24h — ready to bake"
    }
    public var coldProofStatusOver: String {
        isFr ? "Plus de 24h — enfournez rapidement" : "Over 24h — bake soon"
    }
    public func coldProofStartedAt(_ clock: String) -> String {
        isFr ? "Mis au frigo à \(clock)" : "Put in fridge at \(clock)"
    }
    public var expectedFinishFridgeLabel: String { isFr ? "Fenêtre frigo" : "Target fridge window" }
    public var expectedFinishFridgeWindowValue: String { "8h–24h" }
    public var startBakingBtn: String { isFr ? "Démarrer la cuisson" : "Start Baking" }

    public var bakeOneLoafBtn: String { isFr ? "Cuire 1 pain" : "Bake 1 loaf" }
    public var bakeAllLoavesBtn: String {
        isFr ? "Cuire toute la fournée" : "Bake all loaves together"
    }
    public func bakeOneLoafLabel(remaining: Int) -> String {
        isFr ? "Cuire 1 pain • \(remaining) au frigo" : "Bake 1 loaf • \(remaining) stay in fridge"
    }
    public func bakeAllLoavesLabel(total: Int) -> String {
        isFr ? "Cuire les \(total) pains ensemble" : "Bake all \(total) loaves together"
    }
    public func fridgeLoavesBadge(_ count: Int) -> String {
        isFr ? "\(count) pains au frigo" : "\(count) loaves in fridge"
    }
    public func toastLoafSplitToOven(remaining: Int) -> String {
        isFr
            ? "1 pain prêt au four • \(remaining) restent au frigo."
            : "1 loaf ready for oven • \(remaining) stay in fridge."
    }

    // MARK: - Oven Baking & Scoring Guide

    public var ovenTitle: String { isFr ? "Cuisson au four" : "Oven Baking" }
    public var ovenClosedLabel: String { isFr ? "1. Cocotte fermée" : "1. Dutch oven closed" }
    public var ovenOpenLabel: String { isFr ? "2. Cocotte ouverte" : "2. Dutch oven open" }
    public var ovenUpsideDownLabel: String { isFr ? "3. Pain retourné" : "3. Upside down" }
    public var ovenPhaseClosedChip: String { isFr ? "1. Fermée" : "1. Closed" }
    public var ovenPhaseOpenChip: String { isFr ? "2. Ouverte" : "2. Open" }
    public var ovenPhaseUpsideDownChip: String { isFr ? "3. Retourné" : "3. Flipped" }

    public func ovenPhaseClosedDesc(minutes: Int, tempC: Int) -> String {
        isFr
            ? "Enfournez dans la cocotte préchauffée à \(tempC)°C, couvercle fermé pendant \(minutes) min."
            : "Load into preheated Dutch oven at \(tempC)°C, lid closed for \(minutes) min."
    }
    public func ovenPhaseOpenDesc(minutes: Int, tempC: Int) -> String {
        isFr
            ? "Retirez le couvercle et poursuivez à \(tempC)°C pendant \(minutes) min."
            : "Remove the lid and bake uncovered at \(tempC)°C for \(minutes) min."
    }
    public func ovenPhaseUpsideDownDesc(minutes: Int, tempC: Int) -> String {
        isFr
            ? "Sortez le pain de la cocotte et placez-le à l'envers sur la grille à \(tempC)°C pendant \(minutes) min."
            : "Remove loaf from Dutch oven and place upside down on rack at \(tempC)°C for \(minutes) min."
    }

    public var ovenAutoChainNote: String {
        isFr
            ? "Les 3 phases s'enchaînent automatiquement — aucune action requise pour lancer la suite."
            : "All 3 phases auto-advance continuously — no tap needed to start the next timer."
    }
    public var ovenMutedWarning: String {
        isFr
            ? "Le son est coupé : réactive-le pour entendre les alarmes du four."
            : "Alarm sound is muted — unmute so you don't miss oven alerts."
    }
    public var unmuteBtn: String { isFr ? "Activer le son" : "Unmute" }
    public var ovenOvertimeBannerTitle: String {
        isFr ? "Pain encore dans le four !" : "Bread still in the oven!"
    }
    public func ovenOvertimeBannerSub(_ minutes: Int) -> String {
        isFr
            ? "Rappel de sécurité automatique après +\(minutes) min si non confirmé."
            : "Automatic safety reminder fires at +\(minutes) min until confirmed."
    }
    public var ovenTakeOutBtn: String {
        isFr ? "Pain sorti du four — Terminer" : "Bread is out — Finish Bake"
    }
    public var finishBakeBtn: String { isFr ? "Terminer la cuisson" : "Finish Bake" }
    public var moveToCoolingBtn: String {
        isFr ? "Pain sorti — Grille" : "Bread is out — Cool"
    }
    public var moveToCoolingRackBtn: String {
        isFr ? "Pain sorti — Refroidir sur grille" : "Bread is out — Cool on rack"
    }
    public var ovenPauseConfirmTitle: String {
        isFr ? "Mettre le four en pause ?" : "Pause oven timer?"
    }
    public var ovenPauseConfirmDesc: String {
        isFr
            ? "Le pain est toujours dans le four. Les alarmes du four seront interrompues jusqu'à la reprise."
            : "Your bread is still in the oven. Oven alarms will stop until you resume."
    }
    public var ovenKeepRunningBtn: String { isFr ? "Continuer" : "Keep running" }
    public var expectedFinishOvenLabel: String { isFr ? "Fin de cuisson" : "Bake finish" }
    public func expectedFinishOvenSub(_ totalRemaining: String) -> String {
        isFr ? "Cuisson totale restante : \(totalRemaining)" : "Remaining total bake: \(totalRemaining)"
    }
    public func bakingMultiLoafNote(loaves: Int, singleGrams: Int) -> String {
        isFr
            ? "Fournée de \(loaves) pains • ~\(singleGrams)g/pain : cuisez en fournées successives ou avec plusieurs cocottes."
            : "Batch of \(loaves) loaves • ~\(singleGrams)g/loaf: bake sequentially or side-by-side in separate Dutch ovens."
    }

    public var scoringGuideBtn: String { isFr ? "Grignage" : "Scoring" }
    public var scoringGuideTitle: String { isFr ? "Modèles de grignage" : "Scoring Patterns" }
    public var scoringEarTitle: String { isFr ? "Grigne unique" : "Single Ear" }
    public var scoringEarTip: String {
        isFr
            ? "1 entaille profonde en arc à 30–45° sur le côté pour une belle grigne."
            : "1 deep curved slash at 30–45° along the side for a classic raised ear."
    }
    public var scoringCrossTitle: String { isFr ? "Croix" : "Cross" }
    public var scoringCrossTip: String {
        isFr
            ? "2 entailles perpendiculaires au centre pour une ouverture symétrique."
            : "2 perpendicular cuts across the center for an even, rustic bloom."
    }
    public var scoringSquareTitle: String { isFr ? "Carré / Polka" : "Square / Polka" }
    public var scoringSquareTip: String {
        isFr
            ? "4 coupes autour du sommet pour un développement équilibré et croustillant."
            : "4 framing cuts around the crown for balanced rise and crisp corners."
    }
    public var scoringWheatTitle: String { isFr ? "Épi" : "Wheat Stalk" }
    public var scoringWheatTip: String {
        isFr
            ? "1 grande coupe d'expansion + fines incisions en feuilles sur le côté."
            : "1 deep expansion slash paired with shallow angled leaf nicks."
    }
    public var scoringSpiralTitle: String { isFr ? "Courbe en S" : "S-Curve" }
    public var scoringSpiralTip: String {
        isFr
            ? "1 grande entaille fluide en S pour une double ouverture élégante."
            : "1 sweeping S-shaped slash across the top for a dramatic twin bloom."
    }

    // MARK: - Cooling, Completed & Photos

    public var coolingTitle: String {
        isFr ? "Refroidissement sur grille" : "Cool Down on Wire Rack"
    }
    public func coolingDesc(_ minutes: Int) -> String {
        isFr
            ? "Pose le pain sur une grille avec de l'air dessous pendant \(minutes) min avant de trancher."
            : "Place the loaf on a wire grid with an air gap underneath for \(minutes) min before slicing."
    }
    public var coolingAirGapTip: String {
        isFr
            ? "L'espace d'air sous la grille laisse la vapeur s'échapper pour garder une croûte bien croustillante."
            : "Keeping an air gap under the bread lets steam escape so the bottom crust stays crisp."
    }
    public var coolingDoneSub: String {
        isFr
            ? "Le pain a refroidi — tu peux le trancher et déguster !"
            : "Your loaf has cooled — ready to slice and enjoy!"
    }
    public var expectedFinishCoolingLabel: String { isFr ? "Prêt à trancher" : "Ready to slice" }
    public func expectedFinishCoolingSub(_ minutes: Int) -> String {
        isFr ? "Refroidissement sur grille • \(minutes) min" : "Wire rack cool down • \(minutes) min"
    }
    public var completeBakeBtn: String { isFr ? "Terminer la panification" : "Complete Bake" }

    public var completedTitle: String { isFr ? "Cuisson terminée !" : "Bake Completed!" }
    public var completedDesc: String {
        isFr ? "Bravo ! Votre pain au levain est prêt." : "Your sourdough bake is finished."
    }
    public var completedTotalPrepLabel: String {
        isFr ? "Temps total de préparation" : "Total preparation time"
    }
    public var completedBatchLabel: String { isFr ? "Fournée" : "Batch" }
    public var completedCoolingNote: String {
        isFr
            ? "Laissez refroidir sur une grille pendant au moins 1 heure avant de trancher."
            : "Let cool on a wire rack for at least 1 hour before slicing."
    }
    public func totalPrepMeta(_ duration: String) -> String {
        isFr ? "Préparation totale : \(duration)" : "Total prep: \(duration)"
    }

    public var bakeNameLabel: String { isFr ? "Nom du pain" : "Bake name" }
    public var bakeNameHint: String {
        isFr ? "Nom optionnel (ex: Campagne du dimanche)" : "Optional label (e.g., Sunday Country Loaf)"
    }
    public var startNewBakeBtn: String { isFr ? "Nouvelle cuisson" : "Start New Bake" }
    public var syncNowBtn: String { isFr ? "Synchroniser" : "Sync" }

    public var loafPhotoLabel: String { isFr ? "Photo du pain" : "Loaf photo" }
    public var photoCameraBtn: String { isFr ? "Appareil" : "Camera" }
    public var photoGalleryBtn: String { isFr ? "Galerie" : "Gallery" }
    public var photoReadyStatus: String { isFr ? "Photo prête à synchroniser" : "Photo ready to sync" }
    public var photoSyncedStatus: String { isFr ? "Photo synchronisée" : "Photo synced" }
    public var photoReplaceBtn: String { isFr ? "Remplacer" : "Replace" }
    public var photoRemoveBtn: String { isFr ? "Supprimer la photo" : "Remove photo" }
    public var photoPreviewTitle: String { isFr ? "Photo du pain" : "Loaf Photo" }
    public var photoDecodeError: String { isFr ? "Impossible d'afficher l'image." : "Unable to decode photo image." }
    public var photoLoadError: String {
        isFr ? "Impossible de charger la photo depuis le serveur." : "Unable to load photo from server."
    }
    public var photoUploadFailed: String { isFr ? "Échec de l'envoi de la photo." : "Photo upload failed." }
    public var toastPhotoAttached: String { isFr ? "Photo du pain ajoutée." : "Loaf photo attached." }
    public var toastPhotoRemoved: String { isFr ? "Photo supprimée." : "Photo removed." }
    public var toastPhotoError: String {
        isFr ? "Impossible de traiter cette photo." : "Unable to process selected photo."
    }

    // MARK: - Alerts & Toasts

    public var alertFinalTitle: String {
        isFr ? "Fin de fermentation atteinte !" : "Bulk fermentation complete!"
    }
    public func alertStepTitle(_ stepName: String) -> String {
        isFr ? "\(stepName) — C'est le moment !" : "\(stepName) — Time to fold!"
    }
    public func alertSub(offset: String, clock: String) -> String {
        isFr ? "Jalon \(offset) atteint à \(clock)" : "Milestone \(offset) reached at \(clock)"
    }
    public var alertFirstShapingTitle: String {
        isFr ? "Façonnage terminé !" : "Shaping rest complete!"
    }
    public func alertFirstShapingSub(minutes: Int, clock: String) -> String {
        isFr ? "Façonnage — \(minutes) min terminé à \(clock)" : "Shaping — \(minutes) min ended at \(clock)"
    }
    public var alertOvenClosedTitle: String { isFr ? "Fin cuisson à couvert !" : "Covered bake complete!" }
    public var alertOvenOpenTitle: String { isFr ? "Fin cuisson à découvert !" : "Uncovered bake complete!" }
    public var alertOvenUpsideDownTitle: String { isFr ? "Cuisson finale terminée !" : "Final bake complete!" }
    public func alertOvenPhaseSub(minutes: Int, tempC: Int, clock: String) -> String {
        isFr
            ? "Phase \(minutes) min • \(tempC)°C terminée à \(clock)"
            : "\(minutes) min phase • \(tempC)°C ended at \(clock)"
    }
    public var alertOvenOvertimeTitle: String {
        isFr ? "Pain encore au four !" : "Bread still in the oven!"
    }
    public func alertOvenOvertimeSub(minutes: Int, clock: String) -> String {
        isFr
            ? "Sécurité : +\(minutes) min dépassées à \(clock) — sors le pain !"
            : "Safety check: +\(minutes) min overtime at \(clock) — take it out!"
    }
    public var alertCoolingTitle: String {
        isFr ? "Pain refroidi — prêt à trancher !" : "Bread cooled — ready to slice!"
    }
    public func alertCoolingSub(minutes: Int, clock: String) -> String {
        isFr ? "Refroidissement — \(minutes) min terminé à \(clock)" : "Cooling — \(minutes) min finished at \(clock)"
    }

    public var toastStarted: String {
        isFr ? "Fermentation lancée ! Alarmes programmées." : "Fermentation started! Alarms scheduled."
    }
    public var toastResumed: String { isFr ? "Minuteur repris." : "Timer resumed." }
    public var toastPaused: String { isFr ? "Minuteur en pause." : "Timer paused." }
    public var toastAlreadyZero: String { isFr ? "Le minuteur est déjà à zéro." : "Timer is already reset." }
    public var toastReset: String { isFr ? "Minuteur réinitialisé." : "Timer reset." }
    public var toastStepAck: String { isFr ? "Étape validée !" : "Step marked done!" }
    public var toastSilenced: String { isFr ? "Sonnerie coupée." : "Alarm silenced." }
    public var toastStageStarted: String { isFr ? "Étape démarrée ! Alarme programmée." : "Stage started! Alarm scheduled." }
    public var notifActionPause: String { isFr ? "Pause" : "Pause" }
    public var notifActionResume: String { isFr ? "Reprendre" : "Resume" }
    public func ongoingNextStepSubtitle(step: String, clock: String) -> String {
        isFr ? "Prochain : \(step) • \(clock)" : "Next: \(step) • \(clock)"
    }
    public func ongoingFirstShapingSubtitle(_ clock: String) -> String {
        isFr ? "Façonnage • fin à \(clock)" : "Shaping • ends at \(clock)"
    }
    public var ongoingColdProofSubtitle: String { isFr ? "Repos au froid" : "Cold proof" }
    public func ongoingOvenPhaseSubtitle(phase: String, tempC: Int, clock: String) -> String {
        isFr ? "\(phase) • \(tempC)°C • fin à \(clock)" : "\(phase) • \(tempC)°C • ends at \(clock)"
    }
    public var ongoingOvenOvertimeSubtitle: String {
        isFr ? "Cuisson terminée — sors le pain du four !" : "Baking finished — take bread out of the oven!"
    }
    public func ongoingCoolingSubtitle(_ clock: String) -> String {
        isFr ? "Sur grille • prêt à \(clock)" : "Cooling on rack • ready at \(clock)"
    }

    // MARK: - Stats

    public var statsTitle: String { isFr ? "Statistiques" : "Stats" }
    public var statsBackDesc: String { isFr ? "Retour" : "Back" }
    public var statsRefreshDesc: String { isFr ? "Actualiser" : "Refresh" }
    public var statsLoading: String { isFr ? "Chargement des statistiques…" : "Loading bake stats…" }
    public var statsEmptyTitle: String { isFr ? "Aucune cuisson synchronisée" : "No bakes synced yet" }
    public var statsEmptyDesc: String {
        isFr
            ? "Synchronise une cuisson vers le serveur local pour voir tes statistiques et graphiques."
            : "Sync a bake to your local server to unlock flour totals, hydration trends, and photo logs."
    }
    public var statsOfflineTitle: String { isFr ? "Serveur hors ligne" : "Server unreachable" }
    public var statsRetryBtn: String { isFr ? "Réessayer" : "Retry" }

    public var statsTotalBatches: String { isFr ? "Fournées" : "Batches" }
    public var statsTotalLoaves: String { isFr ? "Pains" : "Loaves" }
    public var statsTotalFlour: String { isFr ? "Farine totale" : "Total flour" }
    public var statsAvgHydration: String { isFr ? "Hydratation moy." : "Avg hydration" }
    public var statsAvgBulk: String { isFr ? "Pointage moy." : "Avg bulk" }
    public var statsAvgColdProof: String { isFr ? "Frigo moy." : "Avg cold proof" }
    public var statsWeeklyStreak: String { isFr ? "Série hebdo" : "Weekly streak" }
    public var statsColdProofDist: String { isFr ? "Fenêtre frigo" : "Cold proof distribution" }
    public var statsSingleVsMulti: String {
        isFr ? "Fournées 1 vs plusieurs pains" : "Single vs Multi-loaf batches"
    }
    public var statsHydrationSweetSpot: String {
        isFr ? "Zone d'hydratation" : "Hydration sweet spot"
    }
    public var statsRecentBakes: String { isFr ? "Cuissons récentes" : "Recent Bakes" }

    public var statsKpiTotalBakes: String { isFr ? "Cuissons terminées" : "Completed bakes" }
    public var statsKpiTotalFlour: String { isFr ? "Farine totale" : "Total flour" }
    public var statsKpiAvgHydration: String { isFr ? "Hydratation moy." : "Avg hydration" }
    public var statsKpiAvgPrep: String { isFr ? "Prépa moyenne" : "Avg prep time" }
    public var statsLoavesLabel: String { isFr ? "pains" : "loaves" }
    public var statsChartFlourTitle: String { isFr ? "Farine par cuisson" : "Flour Weight per Bake" }
    public var statsChartFlourSub: String { isFr ? "Dernières cuissons (g)" : "Recent bakes (g)" }
    public var statsChartMixTitle: String { isFr ? "Répartition farines & graines" : "Flour & Seed Mix" }
    public var statsChartMixSub: String { isFr ? "Cumul sur toutes les cuissons" : "Cumulative share across bakes" }
    public var statsRecentBakesTitle: String { isFr ? "Cuissons récentes" : "Recent Bakes" }
    public var statsViewPhotoDesc: String { isFr ? "Voir la photo" : "View photo" }
    public var statsAvgLabel: String { isFr ? "Moy." : "Avg" }

    public var statsBatchesLabel: String { isFr ? "Fournées" : "Batches" }
    public var statsCompletedLoavesLabel: String { isFr ? "Pains terminés" : "Completed loaves" }
    public var statsAvgBulkLabel: String { isFr ? "Pointage moy." : "Avg bulk" }
    public var statsAvgColdProofLabel: String { isFr ? "Frigo moy." : "Avg cold proof" }
    public var statsAvgBakeLabel: String { isFr ? "Cuisson moy." : "Avg bake" }
    public var statsAvgTempLabel: String { isFr ? "Temp. moy." : "Avg temp" }
    public var statsCadenceTitle: String { isFr ? "Rythme & Séries" : "Cadence & Streaks" }
    public var statsLast7DaysLabel: String { isFr ? "7 derniers jours" : "Last 7 days" }
    public var statsLast30DaysLabel: String { isFr ? "30 derniers jours" : "Last 30 days" }
    public var statsCurrentStreakLabel: String { isFr ? "Série hebdo actuelle" : "Current weekly streak" }
    public var statsLongestStreakLabel: String { isFr ? "Meilleure série" : "Best streak" }
    public var statsWeeklyOutputTitle: String { isFr ? "Pains par semaine" : "Weekly Loaf Output" }
    public var statsFermentationTitle: String { isFr ? "Température vs Pointage" : "Temp. vs. Bulk Time" }
    public var statsColdProofDistTitle: String { isFr ? "Durée au froid" : "Cold Proof Window" }
    public var statsColdUnder8h: String { "< 8h" }
    public var statsCold8To16h: String { "8–16h" }
    public var statsCold16To24h: String { "16–24h" }
    public var statsColdOver24h: String { "> 24h" }
    public var statsSingleVsMultiTitle: String {
        isFr ? "Fournées simples vs multiples" : "Single vs. Multi-Loaf Batches"
    }
    public var statsSingleBatchesLabel: String { isFr ? "1 pain" : "Single loaf" }
    public var statsMultiBatchesLabel: String { isFr ? "Multi-pains" : "Multi-loaf" }
    public var statsHydrationSweetSpotTitle: String { isFr ? "Zone d'hydratation" : "Hydration Sweet Spot" }
    public var statsOutcomesTitle: String { isFr ? "Résultats" : "Outcomes" }

    // MARK: - Social, Auth & Family

    public var socialTitle: String { isFr ? "Classement & Famille" : "Leaderboard & Family" }
    public var socialTabDesc: String { isFr ? "Classement et partage familial" : "Leaderboard and family sharing" }
    public var accountTitle: String { isFr ? "Compte Google (optionnel)" : "Google Account (optional)" }
    public var signInGoogleBtn: String { isFr ? "Se connecter avec Google" : "Sign in with Google" }
    public var signInDevMockBtn: String { isFr ? "Connexion test locale" : "Local test sign-in" }
    public var signOutBtn: String { isFr ? "Se déconnecter" : "Sign out" }
    public var guestModeNote: String {
        isFr
            ? "Facultatif — la panification locale fonctionne hors ligne sans compte."
            : "Optional — core baking works 100% offline without signing in."
    }
    public func accountSignedInAs(_ name: String) -> String {
        isFr ? "Connecté en tant que \(name)" : "Signed in as \(name)"
    }
    public var displayNameLabel: String { isFr ? "Nom affiché" : "Display name" }
    public var leaderboardOptInLabel: String {
        isFr ? "Apparaître dans le classement" : "Show on leaderboard"
    }
    public var leaderboardTitle: String { isFr ? "Classement des boulangers" : "Bakers Leaderboard" }
    public var leaderboardPeriodAll: String { isFr ? "Tout" : "All time" }
    public var leaderboardPeriod30d: String { isFr ? "30j" : "30d" }
    public var leaderboardPeriod7d: String { isFr ? "7j" : "7d" }
    public var leaderboardEmpty: String {
        isFr ? "Aucun boulanger inscrit pour cette période." : "No bakers opted in for this period yet."
    }
    public func leaderboardMyRank(_ rank: Int) -> String {
        isFr ? "Mon rang : #\(rank)" : "Your rank: #\(rank)"
    }
    public var leaderboardLoavesUnit: String { isFr ? "pains" : "loaves" }
    public var viewBakerStatsTitle: String { isFr ? "Statistiques du boulanger" : "Baker Stats" }
    public var bakerStatsPrivate: String {
        isFr ? "Ce profil est privé." : "This baker's stats are private."
    }

    public var familyTitle: String { isFr ? "Partage Famille" : "Family Sharing" }
    public var createFamilyBtn: String { isFr ? "Créer une famille" : "Create Family" }
    public var joinFamilyBtn: String { isFr ? "Rejoindre avec un code" : "Join with Invite Code" }
    public var leaveFamilyBtn: String { isFr ? "Quitter la famille" : "Leave family" }
    public var familyCreateTitle: String { isFr ? "Créer une famille" : "Create a family" }
    public var familyNameHint: String { isFr ? "Nom de la famille" : "Family name" }
    public var familyCreateShortBtn: String { isFr ? "Créer" : "Create" }
    public var familyJoinTitle: String { isFr ? "Rejoindre avec un code" : "Join with invite code" }
    public var familyInviteCodeHint: String { isFr ? "Code d'invitation" : "Invite code" }
    public var familyJoinShortBtn: String { isFr ? "Rejoindre" : "Join" }
    public func familyInviteCodeLabel(_ code: String) -> String {
        isFr ? "Code d'invitation : \(code)" : "Invite code: \(code)"
    }
    public var familyMembersLabel: String { isFr ? "Membres" : "Members" }
    public var familyActiveBakesTitle: String {
        isFr ? "Cuissons actives de la famille" : "Family Active Bakes"
    }
    public var familyNoActiveBakes: String {
        isFr ? "Aucune fournée familiale en cours." : "No active family bakes right now."
    }
    public func familyUpdatedBy(_ name: String) -> String {
        isFr ? "Mis à jour par \(name)" : "Updated by \(name)"
    }
    public var familyShareBakeLabel: String {
        isFr ? "Partager avec la famille" : "Share with family"
    }
    public var familyConflictResolved: String {
        isFr ? "Synchronisé avec la dernière version familiale." : "Synced with latest family update."
    }

    public func toastSignedIn(_ name: String) -> String {
        isFr ? "Connecté : \(name)" : "Signed in as \(name)"
    }
    public var toastSignedOut: String { isFr ? "Déconnecté (mode invité)." : "Signed out (guest mode)." }
    public func toastAuthFailed(_ msg: String) -> String {
        isFr ? "Échec de connexion : \(msg)" : "Sign-in failed: \(msg)"
    }
    public func toastFamilyCreated(_ name: String) -> String {
        isFr ? "Famille « \(name) » créée." : "Family \"\(name)\" created."
    }
    public func toastFamilyJoined(_ name: String) -> String {
        isFr ? "Famille « \(name) » rejointe." : "Joined family \"\(name)\"."
    }
    public var toastFamilyLeft: String { isFr ? "Vous avez quitté la famille." : "Left family." }
    public func toastFamilyError(_ msg: String) -> String {
        isFr ? "Erreur famille : \(msg)" : "Family error: \(msg)"
    }

    // MARK: - Settings, Server & Feed Reminder

    public var settingsTitle: String { isFr ? "Réglages" : "Settings" }
    public var serverUrlLabel: String { isFr ? "URL du serveur" : "Server URL" }
    public var languageLabel: String { isFr ? "Langue" : "Language" }
    public var themeLabel: String { isFr ? "Apparence" : "Appearance" }
    public var christmasModeLabel: String { isFr ? "Mode Noël" : "Christmas mode" }
    public var feedReminderLabel: String { isFr ? "Rappel levain" : "Starter reminder" }

    public var settingsLanguageLabel: String { isFr ? "Langue" : "Language" }
    public var settingsThemeLabel: String { isFr ? "Apparence" : "Appearance" }
    public var settingsSoundLabel: String { isFr ? "Son des alarmes" : "Alarm sound" }
    public var settingsRingtoneLabel: String { isFr ? "Sonnerie" : "Alarm tone" }
    public var defaultRingtoneLabel: String { isFr ? "Par défaut (iOS)" : "System default" }
    public var settingsChristmasModeSub: String {
        isFr ? "Bonnet de Noël & thème festif" : "Santa hat & festive theme"
    }
    public var settingsFeedReminderLabel: String {
        isFr ? "Rappel du levain" : "Starter feed reminder"
    }
    public func settingsFeedTimeAction(_ hhmm: String) -> String {
        isFr ? "Heure : \(hhmm)" : "Time: \(hhmm)"
    }
    public func feedReminderChipLabel(enabled: Bool, hhmm: String) -> String {
        if isFr {
            return enabled ? "Levain \(hhmm)" : "Levain désactivé"
        } else {
            return enabled ? "Feed \(hhmm)" : "Feed off"
        }
    }
    public var feedReminderDialogTitle: String {
        isFr ? "Rappel quotidien du levain" : "Daily Starter Feed Reminder"
    }
    public var feedReminderDialogDesc: String {
        isFr
            ? "Programme une notification quotidienne pour penser à nourrir ton levain."
            : "Schedule a daily notification reminding you to feed your sourdough starter."
    }
    public var feedReminderEnableLabel: String {
        isFr ? "Activer le rappel quotidien" : "Enable daily reminder"
    }
    public var feedReminderTimeLabel: String { isFr ? "Heure du rappel" : "Reminder time" }
    public var feedReminderNotifTitle: String {
        isFr ? "Nourrir le levain" : "Feed your sourdough starter"
    }
    public var feedReminderNotifBody: String {
        isFr ? "C'est l'heure du rafraîchi quotidien de ton levain." : "Time for your starter's daily refresh."
    }
    public var feedReminderFedAction: String { isFr ? "Nourri" : "Fed" }
    public func toastFeedReminderSaved(_ hhmm: String) -> String {
        isFr ? "Rappel du levain programmé à \(hhmm)." : "Starter feed reminder set for \(hhmm)."
    }
    public var toastFeedReminderDisabled: String {
        isFr ? "Rappel quotidien du levain désactivé." : "Daily starter feed reminder disabled."
    }

    public var settingsServerLabel: String { isFr ? "Serveur local" : "Local server" }
    public var serverDialogTitle: String { isFr ? "Serveur SQLite local" : "Local SQLite Server" }
    public var serverUrlHint: String {
        isFr ? "http://192.168.1.105:8765 ou IP locale" : "http://192.168.1.105:8765 or LAN IP"
    }
    public var serverTestConnectionBtn: String { isFr ? "Tester la connexion" : "Test Connection" }
    public var serverSyncAllBtn: String { isFr ? "Tout synchroniser" : "Sync All Bakes" }
    public var serverRestoreActiveBtn: String {
        isFr ? "Restaurer les cuissons en cours" : "Restore active bakes"
    }
    public func serverStatusConnected(_ schemaVersion: Int) -> String {
        isFr ? "Connecté • schéma v\(schemaVersion)" : "Connected • schema v\(schemaVersion)"
    }
    public var serverStatusChecking: String {
        isFr ? "Vérification…" : "Checking connection…"
    }
    public func serverStatusOffline(_ msg: String) -> String {
        isFr ? "Hors ligne : \(msg)" : "Offline: \(msg)"
    }
    public var syncStatusIdle: String { isFr ? "Non synchronisé" : "Not synced" }
    public var syncStatusSyncing: String { isFr ? "Synchronisation…" : "Syncing…" }
    public var syncStatusSynced: String { isFr ? "Synchronisé" : "Synced" }
    public var syncStatusFailed: String { isFr ? "Hors ligne" : "Offline" }
    public var toastServerSaved: String { isFr ? "URL du serveur enregistrée." : "Server URL saved." }
    public func toastSyncSuccess(_ count: Int) -> String {
        isFr ? "\(count) cuisson(s) synchronisée(s)." : "Synced \(count) bake(s)."
    }
    public func toastSyncFailed(_ msg: String) -> String {
        isFr ? "Échec de sync : \(msg)" : "Sync failed: \(msg)"
    }
    public func toastRestoredBakes(_ count: Int) -> String {
        isFr ? "\(count) cuisson(s) en cours restaurée(s)." : "Restored \(count) active bake(s)."
    }
    public var toastRestoreNoneFound: String {
        isFr ? "Aucune cuisson en cours à restaurer." : "No unfinished bakes found on server."
    }
    public func toastRestoreFailed(_ msg: String) -> String {
        isFr ? "Échec de restauration : \(msg)" : "Restore failed: \(msg)"
    }
}
