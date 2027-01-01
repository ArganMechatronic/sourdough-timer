import XCTest
@testable import CrumbCore

final class ScalingAndWorkflowTests: XCTestCase {

    func testShapingPerLoafWeightSingleAndMultiLoaf() {
        let single = ScalingCalculator.ingredients(flourGrams: 500, loafCount: 1)
        // 500 flour + 360 water + 11 salt + 100 starter = 971g
        XCTAssertEqual(single.totalDoughWeightGrams, 971)
        XCTAssertEqual(single.singleLoafDoughWeightGrams, 971)

        let multi = ScalingCalculator.ingredients(flourGrams: 1500, loafCount: 3)
        XCTAssertEqual(multi.totalDoughWeightGrams, 2913)
        XCTAssertEqual(multi.singleLoafDoughWeightGrams, Int((2913.0 / 3.0).rounded()))
        XCTAssertEqual(multi.singleLoafDoughWeightGrams, 971)

        let strings = CrumbStrings.forLang(.en)
        let label = strings.perLoafWeightLabel(
            loaves: multi.loafCount,
            singleGrams: multi.singleLoafDoughWeightGrams,
            totalGrams: multi.totalDoughWeightGrams,
            isFr: false
        )
        XCTAssertTrue(label.contains("~971g"))
        XCTAssertTrue(label.contains("3 loaves"))
    }

    func testAfterResetClearsDoneStepBakeNameAndLineage() {
        let namedFinished = BakeSession(
            id: "bake-1",
            slot: 0,
            name: "Christmas Batch",
            flourGrams: 600,
            loafCount: 1,
            bakeStage: .completed,
            status: .finished,
            serverUuid: "old-uuid",
            parentBakeUuid: "parent-uuid",
            batchUuid: "batch-uuid",
            tempSamples: [TempSample(elapsedMs: 0, tempC: 23.0)],
            forecastPoints: [HourlyTempForecast(epochMs: 1_700_000_000_000, kitchenTempC: 22.0)]
        )
        let reset = namedFinished.afterReset(nowMs: 1_700_001_000_000)
        XCTAssertEqual(reset.name, "")
        XCTAssertEqual(reset.bakeStage, .preparation)
        XCTAssertEqual(reset.status, .idle)
        XCTAssertNil(reset.parentBakeUuid)
        XCTAssertEqual(reset.batchUuid, "")
        XCTAssertTrue(reset.tempSamples.isEmpty)
        XCTAssertTrue(reset.forecastPoints.isEmpty)
        XCTAssertNotEqual(reset.serverUuid, "old-uuid")
    }

    func testSplitOneLoafToBakingPreservesParentChildLineage() {
        let parent = BakeSession(
            id: "bake-1",
            slot: 0,
            name: "Weekend 3-Loaf",
            flourGrams: 1500,
            loafCount: 3,
            bakeStage: .coldProof,
            fridgeStartTimestamp: 1_700_000_000_000,
            status: .running,
            serverUuid: "parent-uuid-123"
        )
        let result = BakeWorkflow.splitOneLoafToBaking(
            bakes: [parent],
            bakeId: parent.id,
            nowMs: 1_700_043_200_000
        )
        XCTAssertNotNil(result)
        guard let split = result else { return }

        XCTAssertEqual(split.bakes.count, 2)
        XCTAssertEqual(split.parent.loafCount, 2)
        XCTAssertEqual(split.parent.flourGrams, 1000)
        XCTAssertEqual(split.parent.batchUuid, "parent-uuid-123")

        XCTAssertEqual(split.child.loafCount, 1)
        XCTAssertEqual(split.child.flourGrams, 500)
        XCTAssertEqual(split.child.bakeStage, .baking)
        XCTAssertEqual(split.child.parentBakeUuid, "parent-uuid-123")
        XCTAssertEqual(split.child.batchUuid, "parent-uuid-123")
        XCTAssertEqual(split.child.coldProofActualMinutes, 720)
    }

    func testFlourMixRebalancingSumsTo100() {
        let adjusted = FlourMixConfig.default.adjustFlourPct(target: .rye, deltaPct: 12)
        XCTAssertEqual(adjusted.whiteWheatPct + adjusted.wholemealPct + adjusted.ryePct, 100)
        XCTAssertEqual(adjusted.ryePct, 20)
        XCTAssertEqual(adjusted.presetId, FlourMixConfig.customPresetId)
    }

    func testAppLanguageFromCodeDefaultsToEnglishWhenUnsupported() {
        XCTAssertEqual(AppLanguage.fromCode("fr"), .fr)
        XCTAssertEqual(AppLanguage.fromCode("FR"), .fr)
        XCTAssertEqual(AppLanguage.fromCode("fr-CA"), .fr)
        XCTAssertEqual(AppLanguage.fromCode("fr_FR"), .fr)
        XCTAssertEqual(AppLanguage.fromCode(" fr-FR "), .fr)

        XCTAssertEqual(AppLanguage.fromCode("en"), .en)
        XCTAssertEqual(AppLanguage.fromCode("EN"), .en)
        XCTAssertEqual(AppLanguage.fromCode("en-US"), .en)
        XCTAssertEqual(AppLanguage.fromCode("es"), .en)
        XCTAssertEqual(AppLanguage.fromCode("ja"), .en)
        XCTAssertEqual(AppLanguage.fromCode("de"), .en)
        XCTAssertEqual(AppLanguage.fromCode(""), .en)
        XCTAssertEqual(AppLanguage.fromCode("   "), .en)
        XCTAssertEqual(AppLanguage.fromCode(nil), .en)
    }

    func testAppLanguageFromLocaleSkipsEmptyEntriesAndFallsBackToEnglish() {
        XCTAssertEqual(AppLanguage.fromLocale(preferredLanguages: ["en-US"]), .en)
        XCTAssertEqual(AppLanguage.fromLocale(preferredLanguages: ["es-ES", "fr-FR"]), .en)
        XCTAssertEqual(AppLanguage.fromLocale(preferredLanguages: ["ja-JP"]), .en)
        XCTAssertEqual(AppLanguage.fromLocale(preferredLanguages: ["de-DE"]), .en)
        XCTAssertEqual(AppLanguage.fromLocale(preferredLanguages: ["", "   ", "es"]), .en)

        XCTAssertEqual(AppLanguage.fromLocale(preferredLanguages: ["fr"]), .fr)
        XCTAssertEqual(AppLanguage.fromLocale(preferredLanguages: ["fr-CA"]), .fr)
        XCTAssertEqual(AppLanguage.fromLocale(preferredLanguages: ["fr_FR"]), .fr)
        XCTAssertEqual(AppLanguage.fromLocale(preferredLanguages: ["", "   ", "fr-CA"]), .fr)

        XCTAssertEqual(
            AppLanguage.fromLocale(preferredLanguages: [], locale: Locale(identifier: "es_ES")),
            .en
        )
        XCTAssertEqual(
            AppLanguage.fromLocale(preferredLanguages: ["  "], locale: Locale(identifier: "fr_FR")),
            .fr
        )
    }

    func testRestoreActiveBakesReplacesBlankAndDeduplicates() {
        let nowMs: Int64 = 1_700_000_000_000
        let pristineBlank = [BakeSession()]

        let completed = PersistedBakeRecord(
            id: 1,
            bakeUuid: "done-uuid",
            breadCooked: "Done Loaf",
            bakeStage: BakeStage.completed.code,
            timerStatus: TimerStatus.finished.code
        )
        let idlePrep = PersistedBakeRecord(
            id: 2,
            bakeUuid: "idle-prep-uuid",
            breadCooked: "Unstarted",
            bakeStage: BakeStage.preparation.code,
            timerStatus: TimerStatus.idle.code
        )
        let activeBulk = PersistedBakeRecord(
            id: 3,
            bakeUuid: "bulk-uuid",
            breadCooked: "Sunday Bulk",
            loafCount: 2,
            flourGrams: 1000,
            bakeStage: BakeStage.bulkFermentation.code,
            timerStatus: TimerStatus.running.code,
            stageStartMs: nowMs - 3_600_000,
            checkedSteps: [1],
            version: 2
        )
        let duplicateBulk = PersistedBakeRecord(
            id: 4,
            bakeUuid: "bulk-uuid",
            breadCooked: "Duplicate",
            bakeStage: BakeStage.bulkFermentation.code,
            timerStatus: TimerStatus.running.code
        )

        let restored = BakeWorkflow.restoreActiveBakes(
            existing: pristineBlank,
            remote: [completed, idlePrep, activeBulk, duplicateBulk],
            nowMs: nowMs
        )
        XCTAssertEqual(restored.count, 1)
        XCTAssertEqual(restored[0].serverUuid, "bulk-uuid")
        XCTAssertEqual(restored[0].name, "Sunday Bulk")
        XCTAssertEqual(restored[0].bakeStage, .bulkFermentation)
        XCTAssertEqual(restored[0].checkedIds, [1])

        // Existing active bake is preserved and remote duplicate is ignored
        let activeCold = PersistedBakeRecord(
            id: 5,
            bakeUuid: "fridge-uuid",
            breadCooked: "Cold Proof",
            bakeStage: BakeStage.coldProof.code,
            timerStatus: TimerStatus.running.code,
            fridgeStartMs: nowMs - 14_400_000
        )
        let merged = BakeWorkflow.restoreActiveBakes(
            existing: restored,
            remote: [activeBulk, activeCold],
            nowMs: nowMs
        )
        XCTAssertEqual(merged.count, 2)
        XCTAssertEqual(merged.map(\.serverUuid), ["bulk-uuid", "fridge-uuid"])
    }

    func testResolveAlarmTargetCoversAllStageAlertIds() {
        let nowMs: Int64 = 1_700_000_000_000
        let strings = CrumbStrings.forLang(.en)

        let prepBake = BakeSession(bakeStage: .preparation, status: .running, startTimestamp: nowMs)
        let autolyse = BakeWorkflow.resolveAlarmTarget(bake: prepBake, alertId: BakeConstants.targetIdAutolyse, strings: strings, nowMs: nowMs)
        XCTAssertEqual(autolyse?.id, 10)
        XCTAssertTrue(autolyse?.isFinalInStage == true)
        XCTAssertTrue(autolyse?.isValid(for: prepBake) == true)

        let bulkBake = BakeSession(bakeStage: .bulkFermentation, status: .running, startTimestamp: nowMs)
        let fold1 = BakeWorkflow.resolveAlarmTarget(bake: bulkBake, alertId: 1, strings: strings, nowMs: nowMs)
        XCTAssertEqual(fold1?.id, 1)
        XCTAssertFalse(fold1?.stopsTimerOnTrigger ?? true)
        let bulkEnd = BakeWorkflow.resolveAlarmTarget(bake: bulkBake, alertId: 7, strings: strings, nowMs: nowMs)
        XCTAssertEqual(bulkEnd?.id, 7)
        XCTAssertTrue(bulkEnd?.stopsTimerOnTrigger == true)

        let shapeBake = BakeSession(bakeStage: .firstShaping, status: .running, startTimestamp: nowMs)
        let shapeTarget = BakeWorkflow.resolveAlarmTarget(bake: shapeBake, alertId: 11, strings: strings, nowMs: nowMs)
        XCTAssertEqual(shapeTarget?.id, 11)
        XCTAssertTrue(shapeTarget?.isFinalInStage == true)

        let ovenBake = BakeSession(bakeStage: .baking, status: .running, startTimestamp: nowMs)
        let closedTarget = BakeWorkflow.resolveAlarmTarget(bake: ovenBake, alertId: 21, strings: strings, nowMs: nowMs)
        XCTAssertEqual(closedTarget?.stopsTimerOnTrigger, false)
        XCTAssertEqual(closedTarget?.playsFinalChime, true)
        XCTAssertEqual(closedTarget?.isOvenSafetyAlarm, true)

        let finalOvenTarget = BakeWorkflow.resolveAlarmTarget(bake: ovenBake, alertId: 23, strings: strings, nowMs: nowMs)
        XCTAssertEqual(finalOvenTarget?.stopsTimerOnTrigger, true)

        let overtimeTarget = BakeWorkflow.resolveAlarmTarget(bake: ovenBake, alertId: 24, strings: strings, nowMs: nowMs)
        XCTAssertEqual(overtimeTarget?.isOvenSafetyAlarm, true)

        let coolBake = BakeSession(bakeStage: .completed, status: .running, startTimestamp: nowMs)
        let coolTarget = BakeWorkflow.resolveAlarmTarget(bake: coolBake, alertId: 31, strings: strings, nowMs: nowMs)
        XCTAssertEqual(coolTarget?.id, 31)
        XCTAssertTrue(coolTarget?.isValid(for: coolBake) == true)

        XCTAssertNil(BakeWorkflow.resolveAlarmTarget(bake: coolBake, alertId: 999, strings: strings, nowMs: nowMs))
    }

    func testStringsParityForEnAndFr() {
        for lang in [AppLanguage.en, AppLanguage.fr] {
            let s = CrumbStrings.forLang(lang)
            XCTAssertFalse(s.scoringGuideTitle.isEmpty)
            XCTAssertFalse(s.autolyseTitle.isEmpty)
            XCTAssertFalse(s.signInDevMockBtn.isEmpty)
            XCTAssertFalse(s.serverRestoreActiveBtn.isEmpty)
            XCTAssertFalse(s.ovenPauseConfirmTitle.isEmpty)
            XCTAssertFalse(s.statsCadenceTitle.isEmpty)
            XCTAssertFalse(s.toastRestoredBakes(2).isEmpty)
            XCTAssertFalse(s.bakeOneLoafLabel(remaining: 2).isEmpty)
            XCTAssertFalse(s.bakeAllLoavesLabel(total: 3).isEmpty)
        }
    }

    func testAppLanguageCodableResilienceDecodesUnknownToEnglish() throws {
        struct Wrapper: Codable, Equatable {
            let lang: AppLanguage
        }

        let frDecoded = try JSONDecoder().decode(Wrapper.self, from: Data("{\"lang\":\"fr\"}".utf8))
        XCTAssertEqual(frDecoded.lang, .fr)

        let frRegionDecoded = try JSONDecoder().decode(Wrapper.self, from: Data("{\"lang\":\"fr-CA\"}".utf8))
        XCTAssertEqual(frRegionDecoded.lang, .fr)

        let enDecoded = try JSONDecoder().decode(Wrapper.self, from: Data("{\"lang\":\"en\"}".utf8))
        XCTAssertEqual(enDecoded.lang, .en)

        let unsupportedDecoded = try JSONDecoder().decode(Wrapper.self, from: Data("{\"lang\":\"es\"}".utf8))
        XCTAssertEqual(unsupportedDecoded.lang, .en)

        let emptyDecoded = try JSONDecoder().decode(Wrapper.self, from: Data("{\"lang\":\"\"}".utf8))
        XCTAssertEqual(emptyDecoded.lang, .en)
    }
}
