import XCTest
import UIKit
@testable import CrumbApp
import CrumbCore

private final class MockHTTPTransport: HTTPTransport, @unchecked Sendable {
    struct RecordedRequest {
        let method: String
        let url: URL
        let body: Data?
    }

    private let lock = NSLock()
    private var _requests: [RecordedRequest] = []
    private let handler: (URLRequest) throws -> (Data, HTTPURLResponse)

    var requests: [RecordedRequest] {
        lock.lock()
        defer { lock.unlock() }
        return _requests
    }

    init(handler: @escaping (URLRequest) throws -> (Data, HTTPURLResponse)) {
        self.handler = handler
    }

    func perform(_ request: URLRequest) async throws -> (Data, HTTPURLResponse) {
        lock.lock()
        _requests.append(RecordedRequest(
            method: request.httpMethod ?? "GET",
            url: request.url!,
            body: request.httpBody
        ))
        lock.unlock()
        return try handler(request)
    }
}

@MainActor
final class CrumbAppTests: XCTestCase {

    private func makeTempDir(_ prefix: String) -> URL {
        let dir = FileManager.default.temporaryDirectory
            .appendingPathComponent("\(prefix)_\(UUID().uuidString)", isDirectory: true)
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        return dir
    }

    private func makeStore(
        transport: HTTPTransport? = nil,
        dir: URL,
        preferredLanguages: [String] = ["en-US"]
    ) -> AppStateStore {
        let client = transport.map { CrumbApiClient(transport: $0) } ?? CrumbApiClient()
        let photoService = PhotoStorageService(photosDirectory: dir.appendingPathComponent("photos", isDirectory: true))
        return AppStateStore(
            apiClient: client,
            photoStorageService: photoService,
            storageUrl: dir.appendingPathComponent("state.json"),
            defaultPreferredLanguages: preferredLanguages,
            enableAudioFeedback: false
        )
    }

    // MARK: - Preserved Core Tests

    func testDoneStepBakeNameClearedOnNewBake() {
        let tmpUrl = FileManager.default.temporaryDirectory
            .appendingPathComponent("crumb_test_\(UUID().uuidString).json")
        defer { try? FileManager.default.removeItem(at: tmpUrl) }

        let store = AppStateStore(storageUrl: tmpUrl, enableAudioFeedback: false)
        store.activeRoute = .stats
        store.updateBakeName("Sunday Country Batch")
        XCTAssertEqual(store.activeBake.name, "Sunday Country Batch")

        store.startNewBakeAfterCompletion()
        XCTAssertEqual(store.activeBake.name, "")
        XCTAssertEqual(store.activeBake.bakeStage, .preparation)
        XCTAssertEqual(store.activeRoute, .timeline)
    }

    func testVersionAwareFamilyMergeUpdatesOnlyNewerVersion() throws {
        let tmpUrl = FileManager.default.temporaryDirectory
            .appendingPathComponent("crumb_merge_\(UUID().uuidString).json")
        defer { try? FileManager.default.removeItem(at: tmpUrl) }

        let store = AppStateStore(storageUrl: tmpUrl, enableAudioFeedback: false)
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
        let tmpDir = makeTempDir("crumb_lang_tests")
        defer { try? FileManager.default.removeItem(at: tmpDir) }

        let esStore = AppStateStore(
            storageUrl: tmpDir.appendingPathComponent("es.json"),
            defaultPreferredLanguages: ["es-ES"],
            enableAudioFeedback: false
        )
        XCTAssertEqual(esStore.state.lang, .en)

        let jaStore = AppStateStore(
            storageUrl: tmpDir.appendingPathComponent("ja.json"),
            defaultPreferredLanguages: ["ja", "fr"],
            enableAudioFeedback: false
        )
        XCTAssertEqual(jaStore.state.lang, .en)

        let emptyThenDeStore = AppStateStore(
            storageUrl: tmpDir.appendingPathComponent("de.json"),
            defaultPreferredLanguages: ["", "  ", "de-DE"],
            enableAudioFeedback: false
        )
        XCTAssertEqual(emptyThenDeStore.state.lang, .en)

        let emptyThenFrCaStore = AppStateStore(
            storageUrl: tmpDir.appendingPathComponent("fr_ca.json"),
            defaultPreferredLanguages: ["", "  ", "fr-CA"],
            enableAudioFeedback: false
        )
        XCTAssertEqual(emptyThenFrCaStore.state.lang, .fr)

        // Persisted state overrides device locale
        let persistedUrl = tmpDir.appendingPathComponent("persisted.json")
        let initialFrenchStore = AppStateStore(
            storageUrl: persistedUrl,
            defaultPreferredLanguages: ["fr-FR"],
            enableAudioFeedback: false
        )
        initialFrenchStore.setLanguage(.fr)
        let reloadedStore = AppStateStore(
            storageUrl: persistedUrl,
            defaultPreferredLanguages: ["en-US"],
            enableAudioFeedback: false
        )
        XCTAssertEqual(reloadedStore.state.lang, .fr)
    }

    // MARK: - M2 Foreground Triggers, Alert Ack/Silence & Timers

    func testForegroundTriggersAndAckSilence() {
        let tmpDir = makeTempDir("crumb_fg_triggers")
        defer { try? FileManager.default.removeItem(at: tmpDir) }
        let store = makeStore(dir: tmpDir)

        // 1. Autolyse trigger + ack
        let t0: Int64 = 1_700_000_000_000
        store.state.bakes[0].bakeStage = .preparation
        store.state.bakes[0].status = .running
        store.state.bakes[0].startTimestamp = t0

        store.checkForegroundTriggers(nowMs: t0 + BakeConstants.autolyseDurationMs + 100)
        XCTAssertEqual(store.activeBake.status, .finished)
        XCTAssertEqual(store.activeBake.activeAlertId, BakeConstants.targetIdAutolyse)
        XCTAssertTrue(store.activeBake.triggeredIds.contains(BakeConstants.targetIdAutolyse))

        store.acknowledgeActiveAlert()
        XCTAssertNil(store.activeBake.activeAlertId)
        XCTAssertTrue(store.activeBake.checkedIds.contains(BakeConstants.targetIdAutolyse))

        // 2. Bulk fermentation fold 1 trigger + silence (does NOT check step)
        store.proceedToBulk()
        store.state.bakes[0].status = .running
        store.state.bakes[0].startTimestamp = t0
        let fold1Ms = store.activeBake.scaledBulkSteps(nowMs: t0)[0].offsetMs
        store.checkForegroundTriggers(nowMs: t0 + fold1Ms + 100)
        XCTAssertEqual(store.activeBake.activeAlertId, 1)

        store.silenceActiveAlert()
        XCTAssertNil(store.activeBake.activeAlertId)
        XCTAssertFalse(store.activeBake.checkedIds.contains(1))

        // 3. Baking phases + overtime +3m
        store.state.bakes[0].bakeStage = .baking
        store.state.bakes[0].status = .running
        store.state.bakes[0].startTimestamp = t0
        store.state.bakes[0].checkedIds = []
        store.state.bakes[0].triggeredIds = []
        store.state.bakes[0].activeAlertId = nil
        let timings = store.activeBake.currentTimings(nowMs: t0)

        // Phase closed complete
        store.checkForegroundTriggers(nowMs: t0 + timings.ovenPhaseEndOffsetMs(.closed) + 100)
        XCTAssertEqual(store.activeBake.ovenPhase, .open)
        XCTAssertEqual(store.activeBake.activeAlertId, BakeConstants.targetIdOvenClosed)

        // Stage finished -> upsideDown
        store.checkForegroundTriggers(nowMs: t0 + timings.totalBakingDurationMs + 100)
        XCTAssertEqual(store.activeBake.status, .finished)
        XCTAssertEqual(store.activeBake.ovenPhase, .upsideDown)
        XCTAssertEqual(store.activeBake.activeAlertId, BakeConstants.targetIdOvenUpsideDown)

        // Silence final phase, then verify +3m overtime triggers
        store.silenceActiveAlert()
        XCTAssertNil(store.activeBake.activeAlertId)
        store.checkForegroundTriggers(nowMs: t0 + timings.totalBakingDurationMs + BakeConstants.ovenOvertimeDelayMs + 100)
        XCTAssertEqual(store.activeBake.activeAlertId, BakeConstants.targetIdOvenOvertime)

        store.acknowledgeActiveAlert()
        XCTAssertNil(store.activeBake.activeAlertId)
        XCTAssertTrue(store.activeBake.checkedIds.contains(BakeConstants.targetIdOvenOvertime))

        // 4. Cooling finish trigger
        store.moveToCooling()
        store.state.bakes[0].startTimestamp = t0
        let coolDur = store.activeBake.currentStageDurationMs(nowMs: t0)
        store.checkForegroundTriggers(nowMs: t0 + coolDur + 100)
        XCTAssertEqual(store.activeBake.status, .finished)
        XCTAssertEqual(store.activeBake.activeAlertId, BakeConstants.targetIdCooling)
    }

    // MARK: - M2 Sync, Photos, Restore, Auth & Family

    func testSyncSpecificBakesFailureAndPhotoUploadSuccess() async throws {
        let tmpDir = makeTempDir("crumb_sync_photo")
        defer { try? FileManager.default.removeItem(at: tmpDir) }

        // 1. Offline failure sets syncStatus = .failed and lastSyncError
        let failingTransport = MockHTTPTransport { _ in
            throw URLError(.notConnectedToInternet)
        }
        let offlineStore = makeStore(transport: failingTransport, dir: tmpDir)
        await offlineStore.syncActiveBake()
        XCTAssertEqual(offlineStore.activeBake.syncStatus, .failed)
        XCTAssertNotNil(offlineStore.activeBake.lastSyncError)

        // 2. Success path syncs bake AND uploads attached photo
        let successTransport = MockHTTPTransport { req in
            let urlStr = req.url?.absoluteString ?? ""
            if urlStr.contains("/photo") {
                let json = """
                {
                  "id": 1,
                  "photo_uuid": "p-1",
                  "bake_uuid": "bake-uuid-sync",
                  "mime_type": "image/jpeg",
                  "file_size_bytes": 123,
                  "sha256_hex": "abc",
                  "width_px": 100,
                  "height_px": 100,
                  "caption": "Crumb",
                  "is_primary": true,
                  "url": "/api/v1/bakes/bake-uuid-sync/photo",
                  "created_at": "2026-12-30T00:00:00Z"
                }
                """
                let resp = HTTPURLResponse(url: req.url!, statusCode: 200, httpVersion: nil, headerFields: nil)!
                return (Data(json.utf8), resp)
            } else {
                let json = """
                {
                  "synced_count": 1,
                  "bakes": [
                    {
                      "id": 1,
                      "bake_uuid": "bake-uuid-sync",
                      "bread_cooked": "Country Loaf",
                      "date": "2026-12-30T00:00:00Z",
                      "weight_grams": 971,
                      "prep_time_minutes": 300,
                      "loaf_count": 1,
                      "created_at": "2026-12-30T00:00:00Z",
                      "version": 4
                    }
                  ]
                }
                """
                let resp = HTTPURLResponse(url: req.url!, statusCode: 200, httpVersion: nil, headerFields: nil)!
                return (Data(json.utf8), resp)
            }
        }
        let onlineDir = makeTempDir("crumb_sync_online")
        defer { try? FileManager.default.removeItem(at: onlineDir) }
        let onlineStore = makeStore(transport: successTransport, dir: onlineDir)
        onlineStore.state.bakes[0].serverUuid = "bake-uuid-sync"

        let renderer = UIGraphicsImageRenderer(size: CGSize(width: 2400, height: 1200))
        let bigImage = renderer.image { ctx in
            UIColor.orange.setFill()
            ctx.fill(CGRect(x: 0, y: 0, width: 2400, height: 1200))
        }
        onlineStore.attachLoafPhoto(image: bigImage)
        let savedPath = onlineStore.activeBake.localPhotoPath
        XCTAssertNotNil(savedPath)
        let loadedImg = onlineStore.loadLocalPhotoImage(at: savedPath)
        XCTAssertNotNil(loadedImg)
        XCTAssertEqual(max(loadedImg?.size.width ?? 0, loadedImg?.size.height ?? 0), 1600, accuracy: 2.0)

        await onlineStore.syncActiveBake()
        XCTAssertEqual(onlineStore.activeBake.syncStatus, .synced)
        XCTAssertNil(onlineStore.activeBake.lastSyncError)
        XCTAssertTrue(onlineStore.activeBake.photoSynced)
        XCTAssertEqual(onlineStore.activeBake.version, 4)
        XCTAssertTrue(successTransport.requests.contains(where: { $0.url.path.contains("/photo") }))

        // Clear photo removes disk file
        onlineStore.clearLoafPhoto()
        XCTAssertNil(onlineStore.activeBake.localPhotoPath)
        if let savedPath {
            XCTAssertFalse(FileManager.default.fileExists(atPath: savedPath))
        }
    }

    func testSendFamilyActionMergesParentBakeAndForce() async throws {
        let tmpDir = makeTempDir("crumb_family_action")
        defer { try? FileManager.default.removeItem(at: tmpDir) }

        let parentUuid = "parent-uuid-1"
        let childUuid = "child-uuid-2"

        let transport = MockHTTPTransport { req in
            let path = req.url?.path ?? ""
            if path.contains("/actions") {
                let json = """
                {
                  "bake": {
                    "id": 2,
                    "bake_uuid": "\(childUuid)",
                    "bread_cooked": "Child Loaf",
                    "date": "2026-12-30T00:00:00Z",
                    "weight_grams": 971,
                    "prep_time_minutes": 600,
                    "loaf_count": 1,
                    "created_at": "2026-12-30T00:00:00Z",
                    "bake_stage": "baking",
                    "parent_bake_uuid": "\(parentUuid)",
                    "version": 1
                  },
                  "parent_bake": {
                    "id": 1,
                    "bake_uuid": "\(parentUuid)",
                    "bread_cooked": "Parent Batch",
                    "date": "2026-12-30T00:00:00Z",
                    "weight_grams": 971,
                    "prep_time_minutes": 600,
                    "loaf_count": 1,
                    "flour_grams": 500,
                    "created_at": "2026-12-30T00:00:00Z",
                    "bake_stage": "cold_proof",
                    "version": 3
                  }
                }
                """
                let resp = HTTPURLResponse(url: req.url!, statusCode: 200, httpVersion: nil, headerFields: nil)!
                return (Data(json.utf8), resp)
            } else {
                let json = """
                {
                  "family": null,
                  "bakes": [],
                  "count": 0
                }
                """
                let resp = HTTPURLResponse(url: req.url!, statusCode: 200, httpVersion: nil, headerFields: nil)!
                return (Data(json.utf8), resp)
            }
        }

        let store = makeStore(transport: transport, dir: tmpDir)
        store.state.authToken = "tok-123"
        store.state.currentFamily = FamilyInfo(id: 1, familyUuid: "fam-1", name: "Home", inviteCode: "ABC123", role: "owner", members: [])
        store.state.bakes[0].serverUuid = parentUuid
        store.state.bakes[0].loafCount = 2
        store.state.bakes[0].flourGrams = 1000
        store.state.bakes[0].bakeStage = .coldProof
        store.state.bakes[0].version = 3

        let remoteTarget = PersistedBakeRecord(
            id: 1,
            bakeUuid: parentUuid,
            loafCount: 2,
            flourGrams: 1000,
            bakeStage: BakeStage.coldProof.code,
            version: 3
        )
        await store.sendFamilyAction(
            bake: remoteTarget,
            request: FamilyActionRequest(action: "split_loaf", expectedVersion: 3)
        )

        // Force-merged even though version stayed 3!
        XCTAssertEqual(store.state.bakes[0].loafCount, 1)
        XCTAssertEqual(store.state.bakes[0].flourGrams, 500)
    }

    func testRestoreActiveBakesFromServer() async {
        let tmpDir = makeTempDir("crumb_restore")
        defer { try? FileManager.default.removeItem(at: tmpDir) }

        let transport = MockHTTPTransport { req in
            let json = """
            {
              "bakes": [
                {
                  "id": 10,
                  "bake_uuid": "remote-active-1",
                  "bread_cooked": "Restored Country",
                  "date": "2026-12-30T00:00:00Z",
                  "weight_grams": 1165,
                  "prep_time_minutes": 120,
                  "loaf_count": 1,
                  "flour_grams": 600,
                  "created_at": "2026-12-30T00:00:00Z",
                  "bake_stage": "bulk_fermentation",
                  "timer_status": "paused",
                  "paused_elapsed_ms": 3600000,
                  "version": 2
                },
                {
                  "id": 11,
                  "bake_uuid": "remote-done-2",
                  "bread_cooked": "Finished Loaf",
                  "date": "2026-12-29T00:00:00Z",
                  "weight_grams": 971,
                  "prep_time_minutes": 900,
                  "loaf_count": 1,
                  "created_at": "2026-12-29T00:00:00Z",
                  "bake_stage": "completed",
                  "timer_status": "finished",
                  "version": 5
                }
              ]
            }
            """
            let resp = HTTPURLResponse(url: req.url!, statusCode: 200, httpVersion: nil, headerFields: nil)!
            return (Data(json.utf8), resp)
        }

        let store = makeStore(transport: transport, dir: tmpDir)
        await store.restoreActiveBakesFromServer()

        XCTAssertEqual(store.state.bakes.count, 1)
        XCTAssertEqual(store.activeBake.serverUuid, "remote-active-1")
        XCTAssertEqual(store.activeBake.bakeStage, .bulkFermentation)
        XCTAssertEqual(store.activeBake.flourGrams, 600)
    }

    func testSignInLocalAndFallback() async {
        let tmpDir = makeTempDir("crumb_local_signin")
        defer { try? FileManager.default.removeItem(at: tmpDir) }

        let transport = MockHTTPTransport { req in
            let path = req.url?.path ?? ""
            if path.contains("/api/v1/auth/local") {
                let resp = HTTPURLResponse(url: req.url!, statusCode: 404, httpVersion: nil, headerFields: nil)!
                return (Data("{\"error\":\"Not found\"}".utf8), resp)
            } else if path.contains("/api/v1/auth/google") {
                let json = """
                {
                  "token": "local-session-token",
                  "expires_at": "2027-01-30T00:00:00Z",
                  "user": {
                    "user_uuid": "user-1",
                    "email": "argan@local.crumb",
                    "display_name": "Argan",
                    "avatar_url": "",
                    "leaderboard_opt_in": true,
                    "family_id": null,
                    "family_name": null
                  }
                }
                """
                let resp = HTTPURLResponse(url: req.url!, statusCode: 200, httpVersion: nil, headerFields: nil)!
                return (Data(json.utf8), resp)
            } else if path.contains("/api/v1/leaderboard") {
                let json = """
                {
                  "period": "all",
                  "entries": [],
                  "my_rank": null
                }
                """
                let resp = HTTPURLResponse(url: req.url!, statusCode: 200, httpVersion: nil, headerFields: nil)!
                return (Data(json.utf8), resp)
            } else {
                let json = "{\"family\": null}"
                let resp = HTTPURLResponse(url: req.url!, statusCode: 200, httpVersion: nil, headerFields: nil)!
                return (Data(json.utf8), resp)
            }
        }

        let store = makeStore(transport: transport, dir: tmpDir)
        await store.signInLocal(displayName: "Argan")
        XCTAssertTrue(store.isSignedIn)
        XCTAssertEqual(store.state.authToken, "local-session-token")
        XCTAssertEqual(store.state.currentUser?.displayName, "Argan")
    }

    func testAddNewBakeCopiesActiveScalingAndMixAndNotificationIdsAreDeterministic() {
        let tmpDir = makeTempDir("crumb_multibake")
        defer { try? FileManager.default.removeItem(at: tmpDir) }
        let store = makeStore(dir: tmpDir)

        store.setFlourGrams(800)
        store.adjustFlourGrams(100)
        store.setLoafCount(2)
        store.selectFlourPreset(.tartineCountry)

        store.addNewBake()
        XCTAssertEqual(store.state.bakes.count, 2)
        XCTAssertEqual(store.activeBake.flourGrams, 900)
        XCTAssertEqual(store.activeBake.loafCount, 2)
        XCTAssertEqual(store.activeBake.flourMix.presetId, FlourMixPreset.tartineCountry.id)

        let ids = BakeNotificationManager.alarmIdentifiers(forBakeId: "bake-1")
        XCTAssertEqual(ids.count, 14)
        XCTAssertTrue(ids.contains(BakeNotificationManager.overtimeIdentifier(forBakeId: "bake-1")))
    }
}
