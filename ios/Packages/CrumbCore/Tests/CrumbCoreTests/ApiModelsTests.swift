import XCTest
@testable import CrumbCore
#if canImport(FoundationNetworking)
import FoundationNetworking
#endif

private final class MockHTTPTransport: HTTPTransport, @unchecked Sendable {
    var nextStatusCode: Int = 200
    var nextBody: Data = Data()
    var handler: ((URLRequest) -> (Int, Data))?
    var recordedRequests: [URLRequest] = []

    func perform(_ request: URLRequest) async throws -> (Data, HTTPURLResponse) {
        recordedRequests.append(request)
        let (status, body) = handler?(request) ?? (nextStatusCode, nextBody)
        let response = HTTPURLResponse(
            url: request.url!,
            statusCode: status,
            httpVersion: "HTTP/1.1",
            headerFields: ["Content-Type": "application/json"]
        )!
        return (body, response)
    }
}

final class ApiModelsTests: XCTestCase {

    func testDecodeExpandedV4StatsResponse() throws {
        let json = """
        {
          "total_bakes": 5,
          "completed_bakes": 4,
          "active_bakes": 1,
          "total_loaves": 7,
          "total_flour_grams": 3800,
          "total_dough_weight_grams": 7400,
          "avg_flour_grams": 760.0,
          "avg_hydration_pct": 74.5,
          "avg_prep_time_minutes": 1150.0,
          "total_photos": 2,
          "flour_mix_totals": {
            "white_wheat_grams": 2000.0,
            "wholemeal_grams": 1400.0,
            "rye_grams": 400.0,
            "spelt_grams": 0.0,
            "seed_grams": 120.0
          },
          "preset_breakdown": [{"preset_id": "classic_country", "bake_count": 3, "total_flour_grams": 2400}],
          "seed_breakdown": [],
          "recent_series": [],
          "total_batches": 3,
          "completed_loaves": 6,
          "avg_bulk_minutes": 295.5,
          "avg_ambient_temp_c": 22.5,
          "avg_cold_proof_minutes": 840.0,
          "avg_bake_minutes": 50.0,
          "cadence": {
            "bakes_last_7_days": 2,
            "bakes_last_30_days": 3,
            "loaves_last_30_days": 5,
            "current_weekly_streak": 2,
            "longest_weekly_streak": 4
          },
          "weekly_loaf_output": [{"week": "2026-W52", "loaves": 3, "flour_grams": 1800}],
          "fermentation_velocity_points": [
            {"bake_uuid": "u1", "cooked_date": "2026-12-25T10:00:00Z", "ambient_temp_c": 22.0, "bulk_minutes": 300, "hydration_pct": 72.0, "preset_id": "classic_country"}
          ],
          "cold_proof_distribution": {"under_8h": 0, "optimal_8_16h": 2, "optimal_16_24h": 2, "over_24h": 0},
          "single_vs_multi_loaf": {"single_loaf_batches": 1, "multi_loaf_batches": 2, "total_batches": 3},
          "hydration_sweet_spot": {"min_pct": 72.0, "max_pct": 78.0, "avg_pct": 74.5, "most_common_pct": 75.0},
          "outcome_breakdown": [{"outcome": "great", "count": 3}]
        }
        """
        let stats = try JSONDecoder().decode(BakeStatsResponse.self, from: Data(json.utf8))
        XCTAssertEqual(stats.totalBatches, 3)
        XCTAssertEqual(stats.completedLoaves, 6)
        XCTAssertEqual(stats.cadence?.currentWeeklyStreak, 2)
        XCTAssertEqual(stats.coldProofDistribution?.optimal8_16h, 2)
        XCTAssertEqual(stats.singleVsMultiLoaf?.multiLoafBatches, 2)
        XCTAssertEqual(stats.hydrationSweetSpot?.mostCommonPct, 75.0)
        XCTAssertEqual(stats.fermentationVelocityPoints?.count, 1)
    }

    func testBakeSyncPayloadEncodesV4Fields() throws {
        let session = BakeSession(
            id: "bake-2",
            slot: 1,
            name: "Split Loaf",
            flourGrams: 500,
            loafCount: 1,
            bakeStage: .bulkFermentation,
            serverUuid: "child-uuid",
            parentBakeUuid: "parent-uuid",
            batchUuid: "batch-uuid",
            version: 3,
            shareWithFamily: true,
            lastUpdatedByName: "Argan",
            ambientTempC: 24.0,
            tempSamples: [TempSample(elapsedMs: 0, tempC: 22.0), TempSample(elapsedMs: 3_600_000, tempC: 24.0)],
            forecastPoints: [HourlyTempForecast(epochMs: 1_700_003_600_000, kitchenTempC: 23.5)]
        )
        let payload = BakeSyncPayload.from(bake: session, lang: .en, nowMs: 1_700_000_000_000, includeExpectedVersion: true)
        XCTAssertEqual(payload.version, 3)
        XCTAssertEqual(payload.lastUpdatedByName, "Argan")

        let defaultPayload = BakeSyncPayload(
            bakeUuid: "u-def",
            breadCooked: "Default",
            date: "2026-12-28T00:00:00Z",
            weightGrams: 971,
            prepTimeMinutes: 0,
            loafCount: 1
        )
        XCTAssertEqual(defaultPayload.version, 1)
        XCTAssertEqual(defaultPayload.lastUpdatedByName, "")

        let data = try JSONEncoder().encode(payload)
        let dict = try JSONSerialization.jsonObject(with: data) as? [String: Any]
        XCTAssertEqual(dict?["parent_bake_uuid"] as? String, "parent-uuid")
        XCTAssertEqual(dict?["batch_uuid"] as? String, "batch-uuid")
        XCTAssertEqual(dict?["version"] as? Int, 3)
        XCTAssertEqual(dict?["expected_version"] as? Int, 3)
        XCTAssertEqual(dict?["last_updated_by_name"] as? String, "Argan")
        XCTAssertEqual((dict?["temp_samples"] as? [[String: Any]])?.count, 2)
        XCTAssertEqual((dict?["forecast_points"] as? [[String: Any]])?.count, 1)
    }

    func testReconstructFlourMixZeroRyeAndZeroWholemealRoundTrip() throws {
        // Tartine 90/10 has 90% white wheat, 10% wholemeal, 0% rye
        let tartineSession = BakeSession(
            id: "bake-tartine",
            flourGrams: 1000,
            loafCount: 2,
            serverUuid: "tartine-uuid",
            flourMix: FlourMixPreset.tartineCountry.toConfig()
        )
        let tartinePayload = BakeSyncPayload.from(bake: tartineSession, lang: .en, nowMs: 1_700_000_000_000)
        let tartineRecord = PersistedBakeRecord(
            id: 1,
            bakeUuid: tartinePayload.bakeUuid,
            breadCooked: tartinePayload.breadCooked,
            date: tartinePayload.date,
            weightGrams: tartinePayload.weightGrams,
            prepTimeMinutes: tartinePayload.prepTimeMinutes,
            loafCount: tartinePayload.loafCount,
            createdAt: tartinePayload.date,
            flourGrams: tartinePayload.flourGrams,
            presetId: tartinePayload.presetId,
            hydrationPct: tartinePayload.hydrationPct,
            ingredients: tartinePayload.ingredients
        )
        let restoredTartine = tartineRecord.toBakeSession()
        XCTAssertEqual(restoredTartine.flourMix.whiteWheatPct, 90)
        XCTAssertEqual(restoredTartine.flourMix.wholemealPct, 10)
        XCTAssertEqual(restoredTartine.flourMix.ryePct, 0)
        XCTAssertEqual(restoredTartine.flourMix.hydrationPct, 75.0)

        // Custom 100% white wheat (0% wholemeal, 0% rye)
        let customWhiteMix = FlourMixConfig(
            presetId: FlourMixConfig.customPresetId,
            whiteWheatPct: 100,
            wholemealPct: 0,
            ryePct: 0,
            seeds: [],
            hydrationPct: 79.0,
            basePresetHydrationPct: 72.0,
            hydrationCustomized: true
        )
        let customSession = BakeSession(
            id: "bake-custom-white",
            flourGrams: 500,
            loafCount: 1,
            serverUuid: "custom-white-uuid",
            flourMix: customWhiteMix
        )
        let customPayload = BakeSyncPayload.from(bake: customSession, lang: .en, nowMs: 1_700_000_000_000)
        let customRecord = PersistedBakeRecord(
            id: 2,
            bakeUuid: customPayload.bakeUuid,
            breadCooked: customPayload.breadCooked,
            date: customPayload.date,
            weightGrams: customPayload.weightGrams,
            prepTimeMinutes: customPayload.prepTimeMinutes,
            loafCount: customPayload.loafCount,
            createdAt: customPayload.date,
            flourGrams: customPayload.flourGrams,
            presetId: customPayload.presetId,
            hydrationPct: customPayload.hydrationPct,
            ingredients: customPayload.ingredients
        )
        let restoredCustom = customRecord.toBakeSession()
        XCTAssertEqual(restoredCustom.flourMix.whiteWheatPct, 100)
        XCTAssertEqual(restoredCustom.flourMix.wholemealPct, 0)
        XCTAssertEqual(restoredCustom.flourMix.ryePct, 0)
        XCTAssertEqual(restoredCustom.flourMix.hydrationPct, 79.0)
    }

    func testApiClientHandlesFamilyActionAnd409Conflict() async throws {
        let transport = MockHTTPTransport()
        let client = CrumbApiClient(transport: transport)

        let conflictJson = """
        {
          "error": "Version conflict",
          "bake": {
            "id": 9,
            "bake_uuid": "b-1",
            "bread_cooked": "Country",
            "date": "2026-12-28T00:00:00Z",
            "weight_grams": 971,
            "prep_time_minutes": 120,
            "loaf_count": 1,
            "created_at": "2026-12-28T00:00:00Z",
            "version": 4,
            "last_updated_by_name": "Argan"
          }
        }
        """
        transport.nextStatusCode = 409
        transport.nextBody = Data(conflictJson.utf8)

        do {
            _ = try await client.sendFamilyAction(
                baseUrl: "http://127.0.0.1:8765",
                bakeUuid: "b-1",
                actionRequest: FamilyActionRequest(action: "toggle_fold", expectedVersion: 2, stepId: 1, checked: true),
                token: "tok-123"
            )
            XCTFail("Expected 409 conflict error")
        } catch let CrumbApiError.versionConflict(latest) {
            XCTAssertEqual(latest?.version, 4)
            XCTAssertEqual(latest?.lastUpdatedByName, "Argan")
            XCTAssertEqual(transport.recordedRequests.last?.value(forHTTPHeaderField: "Authorization"), "Bearer tok-123")
        }
    }

    func testApiClientGoogleAuthAndLeaderboard() async throws {
        let transport = MockHTTPTransport()
        let client = CrumbApiClient(transport: transport)

        transport.nextStatusCode = 200
        transport.nextBody = Data("""
        {
          "token": "session-abc",
          "expires_at": "2027-01-27T00:00:00Z",
          "user": {
            "user_uuid": "u-1",
            "email": "baker@example.com",
            "display_name": "Argan",
            "avatar_url": "",
            "leaderboard_opt_in": true,
            "family_id": 1,
            "family_name": "Kitchen"
          }
        }
        """.utf8)
        let auth = try await client.exchangeGoogleToken(baseUrl: "http://127.0.0.1:8765", idToken: "oidc-tok")
        XCTAssertEqual(auth.token, "session-abc")
        XCTAssertEqual(auth.user.familyName, "Kitchen")

        transport.nextBody = Data("""
        {
          "period": "30d",
          "entries": [
            {
              "rank": 1,
              "user_uuid": "u-1",
              "display_name": "Argan",
              "avatar_url": "",
              "total_loaves": 8,
              "total_batches": 5,
              "total_flour_grams": 4200,
              "current_weekly_streak": 3,
              "avg_hydration_pct": 75.0
            }
          ],
          "my_rank": 1
        }
        """.utf8)
        let lb = try await client.fetchLeaderboard(baseUrl: "http://127.0.0.1:8765", period: "30d", token: auth.token)
        XCTAssertEqual(lb.entries.first?.totalLoaves, 8)
        XCTAssertEqual(lb.myRank, 1)
    }

    func testSignInLocalSuccessAnd404MockFallback() async throws {
        let transport = MockHTTPTransport()
        let client = CrumbApiClient(transport: transport)

        let sessionJson = Data("""
        {
          "token": "local-tok-1",
          "expires_at": "2027-01-30T00:00:00Z",
          "user": {
            "user_uuid": "u-local",
            "email": "argan@local.crumb",
            "display_name": "Argan",
            "avatar_url": "",
            "leaderboard_opt_in": true,
            "family_id": null,
            "family_name": null
          }
        }
        """.utf8)

        // Direct 200 on /api/v1/auth/local
        transport.nextStatusCode = 200
        transport.nextBody = sessionJson
        let direct = try await client.signInLocal(
            baseUrl: "http://192.168.1.105:8765",
            displayName: "Argan",
            email: "argan@local.crumb",
            leaderboardOptIn: true
        )
        XCTAssertEqual(direct.token, "local-tok-1")
        XCTAssertEqual(transport.recordedRequests.last?.url?.path, "/api/v1/auth/local")

        // 404 fallback to /api/v1/auth/google with mock:<sub>|<name>|<email>
        transport.handler = { req in
            if req.url?.path == "/api/v1/auth/local" {
                return (404, Data("{\"error\":\"Not found\"}".utf8))
            }
            return (200, sessionJson)
        }
        let fallback = try await client.signInLocal(
            baseUrl: "http://192.168.1.105:8765",
            displayName: "Argan Baker",
            email: nil,
            leaderboardOptIn: false
        )
        XCTAssertEqual(fallback.token, "local-tok-1")
        let googleReq = transport.recordedRequests.last
        XCTAssertEqual(googleReq?.url?.path, "/api/v1/auth/google")
        let googleBody = try XCTUnwrap(googleReq?.httpBody)
        let googleObj = try XCTUnwrap(try JSONSerialization.jsonObject(with: googleBody) as? [String: Any])
        XCTAssertEqual(googleObj["id_token"] as? String, "mock:argan-baker-local-crumb|Argan Baker|argan.baker@local.crumb")
        XCTAssertEqual(googleObj["leaderboard_opt_in"] as? Bool, false)
    }

    func testFetchBakePhotoBytesRelativeAbsoluteAndErrors() async throws {
        let transport = MockHTTPTransport()
        let client = CrumbApiClient(transport: transport)
        let fakeJpeg = Data([0xFF, 0xD8, 0xFF, 0xE0, 0x00, 0x10])

        transport.nextStatusCode = 200
        transport.nextBody = fakeJpeg

        let relBytes = try await client.fetchBakePhotoBytes(
            baseUrl: "http://192.168.1.105:8765",
            pathOrUrl: "/api/v1/bakes/b-1/photo",
            token: "tok-photo"
        )
        XCTAssertEqual(relBytes, fakeJpeg)
        XCTAssertEqual(
            transport.recordedRequests.last?.url?.absoluteString,
            "http://192.168.1.105:8765/api/v1/bakes/b-1/photo"
        )
        XCTAssertEqual(transport.recordedRequests.last?.value(forHTTPHeaderField: "Accept"), "image/*")
        XCTAssertEqual(transport.recordedRequests.last?.value(forHTTPHeaderField: "Authorization"), "Bearer tok-photo")

        let absBytes = try await client.fetchBakePhotoBytes(
            baseUrl: "http://192.168.1.105:8765",
            pathOrUrl: "https://cdn.example.com/photos/p1.jpg",
            token: nil
        )
        XCTAssertEqual(absBytes, fakeJpeg)
        XCTAssertEqual(
            transport.recordedRequests.last?.url?.absoluteString,
            "https://cdn.example.com/photos/p1.jpg"
        )

        transport.nextStatusCode = 403
        transport.nextBody = Data("{\"error\":\"Private bake\"}".utf8)
        do {
            _ = try await client.fetchBakePhotoBytes(baseUrl: "http://192.168.1.105:8765", pathOrUrl: "/api/v1/bakes/b-1/photo")
            XCTFail("Expected forbidden error")
        } catch let CrumbApiError.forbidden(msg) {
            XCTAssertEqual(msg, "Private bake")
        }

        transport.nextStatusCode = 404
        transport.nextBody = Data("{\"error\":\"Photo not found\"}".utf8)
        do {
            _ = try await client.fetchBakePhotoBytes(baseUrl: "http://192.168.1.105:8765", pathOrUrl: "/api/v1/bakes/b-1/photo")
            XCTFail("Expected notFound error")
        } catch let CrumbApiError.notFound(msg) {
            XCTAssertEqual(msg, "Photo not found")
        }
    }
}
