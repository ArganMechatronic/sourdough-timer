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

    func testPersistedAppStateCodableResilience() throws {
        let emptyDecoded = try JSONDecoder().decode(PersistedAppState.self, from: Data("{}".utf8))
        XCTAssertEqual(emptyDecoded.lang, .en)
        XCTAssertEqual(emptyDecoded.serverBaseUrl, "http://127.0.0.1:8765")

        let unsupportedLangJson = """
        {
          "lang": "ja",
          "muted": true,
          "serverBaseUrl": "http://192.168.1.50:8765"
        }
        """
        let unsupportedDecoded = try JSONDecoder().decode(
            PersistedAppState.self,
            from: Data(unsupportedLangJson.utf8)
        )
        XCTAssertEqual(unsupportedDecoded.lang, .en)
        XCTAssertTrue(unsupportedDecoded.muted)
        XCTAssertEqual(unsupportedDecoded.serverBaseUrl, "http://192.168.1.50:8765")

        let missingLangJson = """
        {
          "muted": true,
          "serverBaseUrl": "http://192.168.1.50:8765"
        }
        """
        let missingLangDecoded = try JSONDecoder().decode(
            PersistedAppState.self,
            from: Data(missingLangJson.utf8)
        )
        XCTAssertEqual(missingLangDecoded.lang, .en)
        XCTAssertTrue(missingLangDecoded.muted)
        XCTAssertEqual(missingLangDecoded.serverBaseUrl, "http://192.168.1.50:8765")

        let frenchJson = """
        {
          "lang": "fr",
          "muted": true
        }
        """
        let frenchDecoded = try JSONDecoder().decode(
            PersistedAppState.self,
            from: Data(frenchJson.utf8)
        )
        XCTAssertEqual(frenchDecoded.lang, .fr)
        XCTAssertTrue(frenchDecoded.muted)
    }

    func testAppStateStoreInitialLanguageResolution() {
        let tmpDir = FileManager.default.temporaryDirectory
            .appendingPathComponent("crumb_lang_tests_\(UUID().uuidString)", isDirectory: true)
        try? FileManager.default.createDirectory(at: tmpDir, withIntermediateDirectories: true)
        defer { try? FileManager.default.removeItem(at: tmpDir) }

        let esStore = AppStateStore(
            storageUrl: tmpDir.appendingPathComponent("es.json"),
            defaultPreferredLanguages: ["es-ES"]
        )
        XCTAssertEqual(esStore.state.lang, .en)

        let jaStore = AppStateStore(
            storageUrl: tmpDir.appendingPathComponent("ja.json"),
            defaultPreferredLanguages: ["ja", "fr"]
        )
        XCTAssertEqual(jaStore.state.lang, .en)

        let emptyThenDeStore = AppStateStore(
            storageUrl: tmpDir.appendingPathComponent("de.json"),
            defaultPreferredLanguages: ["", "  ", "de-DE"]
        )
        XCTAssertEqual(emptyThenDeStore.state.lang, .en)

        let emptyThenFrCaStore = AppStateStore(
            storageUrl: tmpDir.appendingPathComponent("fr_ca.json"),
            defaultPreferredLanguages: ["", "  ", "fr-CA"]
        )
        XCTAssertEqual(emptyThenFrCaStore.state.lang, .fr)

        // Persisted state overrides device locale
        let persistedUrl = tmpDir.appendingPathComponent("persisted.json")
        let initialFrenchStore = AppStateStore(
            storageUrl: persistedUrl,
            defaultPreferredLanguages: ["fr-FR"]
        )
        initialFrenchStore.setLanguage(.fr)
        let reloadedStore = AppStateStore(
            storageUrl: persistedUrl,
            defaultPreferredLanguages: ["en-US"]
        )
        XCTAssertEqual(reloadedStore.state.lang, .fr)
    }
}
