import XCTest
@testable import CrumbApp
import CrumbCore

@MainActor
final class CrumbAppTests: XCTestCase {

    func testDoneStepBakeNameClearedOnNewBake() {
        let tmpUrl = FileManager.default.temporaryDirectory
            .appendingPathComponent("crumb_test_\(UUID().uuidString).json")
        defer { try? FileManager.default.removeItem(at: tmpUrl) }

        let store = AppStateStore(storageUrl: tmpUrl)
        store.updateBakeName("Sunday Country Batch")
        XCTAssertEqual(store.activeBake.name, "Sunday Country Batch")

        store.startNewBakeAfterCompletion()
        XCTAssertEqual(store.activeBake.name, "")
        XCTAssertEqual(store.activeBake.bakeStage, .preparation)
    }

    func testVersionAwareFamilyMergeUpdatesOnlyNewerVersion() throws {
        let tmpUrl = FileManager.default.temporaryDirectory
            .appendingPathComponent("crumb_merge_\(UUID().uuidString).json")
        defer { try? FileManager.default.removeItem(at: tmpUrl) }

        let store = AppStateStore(storageUrl: tmpUrl)
        let uuid = store.activeBake.serverUuid.isEmpty ? "bake-uuid-1" : store.activeBake.serverUuid
        store.state.bakes[0].serverUuid = uuid
        store.state.bakes[0].version = 2

        let olderJson = """
        {
          "id": 1,
          "bake_uuid": "\(uuid)",
          "bread_cooked": "Stale Bake",
          "date": "2026-12-28T00:00:00Z",
          "weight_grams": 971,
          "prep_time_minutes": 60,
          "loaf_count": 1,
          "created_at": "2026-12-28T00:00:00Z",
          "bake_stage": "bulk_fermentation",
          "version": 1
        }
        """
        let older = try JSONDecoder().decode(PersistedBakeRecord.self, from: Data(olderJson.utf8))
        store.mergeRemoteFamilyBakes([older])
        XCTAssertEqual(store.activeBake.version, 2)

        let newerJson = """
        {
          "id": 1,
          "bake_uuid": "\(uuid)",
          "bread_cooked": "Shared Family Bake",
          "date": "2026-12-28T00:00:00Z",
          "weight_grams": 971,
          "prep_time_minutes": 90,
          "loaf_count": 1,
          "created_at": "2026-12-28T00:00:00Z",
          "bake_stage": "bulk_fermentation",
          "checked_steps": [1, 2],
          "version": 5,
          "last_updated_by_name": "Argan"
        }
        """
        let newer = try JSONDecoder().decode(PersistedBakeRecord.self, from: Data(newerJson.utf8))
        store.mergeRemoteFamilyBakes([newer])
        XCTAssertEqual(store.activeBake.version, 5)
        XCTAssertEqual(store.activeBake.checkedIds, [1, 2])
        XCTAssertEqual(store.activeBake.lastUpdatedByName, "Argan")
    }

    func testOpenMeteoWeatherParsingIncludesHourlyForecast() {
        let json = """
        {
          "current": { "temperature_2m": 16.0 },
          "hourly": {
            "time": [1735400000, 1735403600],
            "temperature_2m": [17.0, 21.0]
          }
        }
        """
        let reading = AmbientTempService.parseOpenMeteoResponse(Data(json.utf8))
        XCTAssertNotNil(reading)
        XCTAssertEqual(reading?.outdoorTempC, 16.0)
        XCTAssertEqual(reading?.forecastPoints.count, 2)
    }
}
