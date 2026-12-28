import XCTest
@testable import CrumbCore
#if canImport(FoundationNetworking)
import FoundationNetworking
#endif

private final class MockHTTPTransport: HTTPTransport, @unchecked Sendable {
    var nextStatusCode: Int = 200
    var nextBody: Data = Data()
    var recordedRequests: [URLRequest] = []

    func perform(_ request: URLRequest) async throws -> (Data, HTTPURLResponse) {
        recordedRequests.append(request)
        let response = HTTPURLResponse(
            url: request.url!,
            statusCode: nextStatusCode,
            httpVersion: "HTTP/1.1",
            headerFields: ["Content-Type": "application/json"]
        )!
        return (nextBody, response)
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
            ambientTempC: 24.0,
            tempSamples: [TempSample(elapsedMs: 0, tempC: 22.0), TempSample(elapsedMs: 3_600_000, tempC: 24.0)],
            forecastPoints: [HourlyTempForecast(epochMs: 1_700_003_600_000, kitchenTempC: 23.5)]
        )
        let payload = BakeSyncPayload.from(bake: session, lang: .en, nowMs: 1_700_000_000_000, includeExpectedVersion: true)
        let data = try JSONEncoder().encode(payload)
        let dict = try JSONSerialization.jsonObject(with: data) as? [String: Any]
        XCTAssertEqual(dict?["parent_bake_uuid"] as? String, "parent-uuid")
        XCTAssertEqual(dict?["batch_uuid"] as? String, "batch-uuid")
        XCTAssertEqual(dict?["expected_version"] as? Int, 3)
        XCTAssertEqual((dict?["temp_samples"] as? [[String: Any]])?.count, 2)
        XCTAssertEqual((dict?["forecast_points"] as? [[String: Any]])?.count, 1)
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
}
