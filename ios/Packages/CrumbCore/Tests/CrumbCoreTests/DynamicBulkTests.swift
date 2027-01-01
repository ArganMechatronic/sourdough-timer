import XCTest
@testable import CrumbCore

final class DynamicBulkTests: XCTestCase {

    func testClassic22CBaselineMatches300Minutes() {
        let proj = ScalingCalculator.projectDynamicBulk(
            flourGrams: 500,
            loafCount: 1,
            flourMix: .default,
            currentTempC: 22.0,
            elapsedMs: 0,
            nowMs: 1_700_000_000_000,
            tempSamples: [],
            forecastPoints: []
        )
        XCTAssertEqual(proj.projectedTotalBulkMinutes, 300)
        XCTAssertEqual(proj.steps.count, 7)
        XCTAssertEqual(proj.steps.last?.minutes, 300)
    }

    func testBulkMixFactorAppliedOnceWithoutDoubleCounting() {
        let ryeMix = FlourMixPreset.ryeWheat.toConfig()
        let staticTimings = ScalingCalculator.timings(
            flourGrams: 500,
            loafCount: 1,
            ambientTempC: 22.0,
            flourMix: ryeMix
        )
        let proj = ScalingCalculator.projectDynamicBulk(
            flourGrams: 500,
            loafCount: 1,
            flourMix: ryeMix,
            currentTempC: 22.0,
            elapsedMs: 0,
            nowMs: 1_700_000_000_000,
            tempSamples: [],
            forecastPoints: []
        )
        XCTAssertEqual(proj.projectedTotalBulkMinutes, staticTimings.bulkMinutes)
    }

    func testPiecewisePastAndPauseSafety() {
        // 120 min elapsed at 18°C, then temperature rises to 26°C
        // Stage-elapsed ms ignores wall-clock PAUSE gaps.
        let elapsedMs: Int64 = 120 * 60_000
        let samples = [
            TempSample(elapsedMs: 0, tempC: 18.0),
            TempSample(elapsedMs: 120 * 60_000, tempC: 26.0)
        ]
        let projCoolStartWarmLater = ScalingCalculator.projectDynamicBulk(
            flourGrams: 500,
            loafCount: 1,
            flourMix: .default,
            currentTempC: 26.0,
            elapsedMs: elapsedMs,
            nowMs: 1_700_000_000_000,
            tempSamples: samples,
            forecastPoints: []
        )
        let projAll26C = ScalingCalculator.projectDynamicBulk(
            flourGrams: 500,
            loafCount: 1,
            flourMix: .default,
            currentTempC: 26.0,
            elapsedMs: elapsedMs,
            nowMs: 1_700_000_000_000,
            tempSamples: [TempSample(elapsedMs: 0, tempC: 26.0)],
            forecastPoints: []
        )
        // Because the first 2h ran at 18°C, total bulk must take longer than if all 2h had been at 26°C
        XCTAssertGreaterThan(projCoolStartWarmLater.projectedTotalBulkMinutes, projAll26C.projectedTotalBulkMinutes)
        XCTAssertLessThan(projCoolStartWarmLater.accumulatedProgress, projAll26C.accumulatedProgress)
    }

    func testForecastIntegrationShortensBulkWhenKitchenWarmsAndFallsBackAfterHorizon() {
        let nowMs: Int64 = 1_700_000_000_000
        let constantProj = ScalingCalculator.projectDynamicBulk(
            flourGrams: 500,
            loafCount: 1,
            flourMix: .default,
            currentTempC: 19.0,
            elapsedMs: 0,
            nowMs: nowMs,
            tempSamples: [TempSample(elapsedMs: 0, tempC: 19.0)],
            forecastPoints: []
        )
        // Single 1h slot at 26°C starting at nowMs; after +1h it must fall back to currentTempC (19°C)
        let oneHourWarmSlot = [
            HourlyTempForecast(epochMs: nowMs, kitchenTempC: 26.0)
        ]
        let shortWarmProj = ScalingCalculator.projectDynamicBulk(
            flourGrams: 500,
            loafCount: 1,
            flourMix: .default,
            currentTempC: 19.0,
            elapsedMs: 0,
            nowMs: nowMs,
            tempSamples: [TempSample(elapsedMs: 0, tempC: 19.0)],
            forecastPoints: oneHourWarmSlot
        )
        // Faster than pure 19°C, yet slower than a full 26°C bake because hours 2+ fall back to 19°C
        XCTAssertLessThan(shortWarmProj.projectedTotalBulkMinutes, constantProj.projectedTotalBulkMinutes)
        let pure26Minutes = ScalingCalculator.timings(flourGrams: 500, loafCount: 1, ambientTempC: 26.0).bulkMinutes
        XCTAssertGreaterThan(shortWarmProj.projectedTotalBulkMinutes, pure26Minutes)
    }

    func testCompletionInPastUsesPastCompletionTime() {
        // At 26°C, classic country bulk finishes in ~215m. After 300m elapsed, completionMsInPast should be ~215m, not 300m.
        let nowMs: Int64 = 1_700_000_000_000
        let expected26 = ScalingCalculator.timings(flourGrams: 500, loafCount: 1, ambientTempC: 26.0).bulkMinutes
        let proj = ScalingCalculator.projectDynamicBulk(
            flourGrams: 500,
            loafCount: 1,
            flourMix: .default,
            currentTempC: 26.0,
            elapsedMs: 300 * 60_000,
            nowMs: nowMs,
            tempSamples: [TempSample(elapsedMs: 0, tempC: 26.0)],
            forecastPoints: []
        )
        XCTAssertGreaterThanOrEqual(proj.accumulatedProgress, 1.0)
        XCTAssertEqual(proj.remainingMs, 0)
        XCTAssertEqual(proj.projectedTotalBulkMinutes, expected26)
    }

    func testTemperatureSpikeClampsRemainingAndCheckedStepsMonotonically() {
        // After 200 min at 24°C, sudden spike to 32°C leaves very little remaining time
        let priorSteps = ScalingCalculator.scaledBulkSteps(flourGrams: 500, loafCount: 1, ambientTempC: 24.0)
        let proj = ScalingCalculator.projectDynamicBulk(
            flourGrams: 500,
            loafCount: 1,
            flourMix: .default,
            currentTempC: 32.0,
            elapsedMs: 200 * 60_000,
            nowMs: 1_700_000_000_000,
            tempSamples: [
                TempSample(elapsedMs: 0, tempC: 24.0),
                TempSample(elapsedMs: 200 * 60_000, tempC: 32.0)
            ],
            forecastPoints: [],
            checkedIds: [1, 2, 3, 4],
            triggeredIds: [1, 2, 3, 4],
            priorSteps: priorSteps
        )

        var previousMin = 0
        for step in proj.steps {
            XCTAssertGreaterThanOrEqual(step.minutes, previousMin)
            XCTAssertLessThanOrEqual(step.minutes, proj.projectedTotalBulkMinutes)
            previousMin = step.minutes
        }
        XCTAssertEqual(proj.steps.last?.minutes, proj.projectedTotalBulkMinutes)
    }

    func testColdAndHotDurationClampingScalesStepsCleanly() {
        let cold14 = ScalingCalculator.projectDynamicBulk(
            flourGrams: 500,
            loafCount: 1,
            flourMix: .default,
            currentTempC: 14.0,
            elapsedMs: 0,
            nowMs: 1_700_000_000_000,
            tempSamples: [],
            forecastPoints: []
        )
        XCTAssertEqual(cold14.projectedTotalBulkMinutes, ScalingCalculator.maxBulkMinutes) // 540
        XCTAssertEqual(cold14.steps.last?.minutes, 540)
        // Steps should be scaled evenly across 540m (~77, 154, ..., 540) rather than uncapped raw >540m
        XCTAssertLessThan(cold14.steps[0].minutes, 90)
        XCTAssertGreaterThan(cold14.steps[4].minutes, 340)

        let hot32 = ScalingCalculator.projectDynamicBulk(
            flourGrams: 500,
            loafCount: 1,
            flourMix: .default,
            currentTempC: 32.0,
            elapsedMs: 0,
            nowMs: 1_700_000_000_000,
            tempSamples: [],
            forecastPoints: []
        )
        XCTAssertEqual(hot32.projectedTotalBulkMinutes, ScalingCalculator.minBulkMinutes) // 150
        XCTAssertEqual(hot32.steps.last?.minutes, 150)
        var prev = 0
        for step in hot32.steps {
            XCTAssertGreaterThan(step.minutes, prev)
            XCTAssertLessThanOrEqual(step.minutes, 150)
            prev = step.minutes
        }
    }

    func testEarlyCheckedStepDuringHeatSpikeFollowsHeatedCurve() {
        // Started at 14°C, spiked to 32°C at 30m, fold 6 was checked early while elapsed is 30m
        let proj = ScalingCalculator.projectDynamicBulk(
            flourGrams: 500,
            loafCount: 1,
            flourMix: .default,
            currentTempC: 32.0,
            elapsedMs: 30 * 60_000,
            nowMs: 1_700_000_000_000,
            tempSamples: [
                TempSample(elapsedMs: 0, tempC: 14.0),
                TempSample(elapsedMs: 30 * 60_000, tempC: 32.0)
            ],
            forecastPoints: [],
            checkedIds: [6],
            triggeredIds: [],
            priorSteps: nil
        )
        let fold6 = proj.steps.first { $0.id == 6 }!
        XCTAssertLessThanOrEqual(fold6.minutes, proj.projectedTotalBulkMinutes)
        XCTAssertLessThan(proj.projectedTotalBulkMinutes, 200)
        var prev = 0
        for step in proj.steps {
            XCTAssertGreaterThanOrEqual(step.minutes, prev)
            prev = step.minutes
        }
    }

    func testRecordBulkTemperatureChangePreservesInitialSampleAndNextPendingStep() {
        let startMs: Int64 = 1_700_000_000_000
        let running = BakeWorkflow.startStageTimer(
            BakeSession(bakeStage: .bulkFermentation, ambientTempC: 20.0),
            nowMs: startMs
        )
        XCTAssertEqual(running.tempSamples, [TempSample(elapsedMs: 0, tempC: 20.0)])

        let oneHourLater = startMs + 60 * 60_000
        let updated = BakeWorkflow.recordBulkTemperatureChange(running, newTempC: 25.0, nowMs: oneHourLater)
        XCTAssertEqual(updated.ambientTempC, 25.0)
        XCTAssertEqual(updated.tempSamples.count, 2)
        XCTAssertEqual(updated.tempSamples.first?.tempC, 20.0)
        XCTAssertEqual(updated.tempSamples.last?.tempC, 25.0)

        let nextStep = updated.nextPendingScaledStep(nowMs: oneHourLater)
        XCTAssertNotNil(nextStep)
        XCTAssertGreaterThan(nextStep?.offsetMs ?? 0, 60 * 60_000)
        XCTAssertEqual(updated.effectiveStartTimestamp(nowMs: oneHourLater), startMs)
    }
}
