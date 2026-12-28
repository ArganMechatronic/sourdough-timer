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
}
