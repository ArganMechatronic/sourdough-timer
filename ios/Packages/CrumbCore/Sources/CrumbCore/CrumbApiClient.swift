import Foundation
#if canImport(FoundationNetworking)
import FoundationNetworking
#endif

public protocol HTTPTransport: Sendable {
    func perform(_ request: URLRequest) async throws -> (Data, HTTPURLResponse)
}

public final class URLSessionHTTPTransport: HTTPTransport, @unchecked Sendable {
    private let session: URLSession

    public init(timeoutSeconds: TimeInterval = 8.0) {
        let config = URLSessionConfiguration.default
        config.timeoutIntervalForRequest = timeoutSeconds
        config.timeoutIntervalForResource = timeoutSeconds
        config.requestCachePolicy = .reloadIgnoringLocalCacheData
        self.session = URLSession(configuration: config)
    }

    public func perform(_ request: URLRequest) async throws -> (Data, HTTPURLResponse) {
        #if canImport(FoundationNetworking)
        return try await withCheckedThrowingContinuation { continuation in
            let task = session.dataTask(with: request) { data, response, error in
                if let error = error {
                    continuation.resume(throwing: error)
                    return
                }
                guard let httpResponse = response as? HTTPURLResponse else {
                    continuation.resume(throwing: CrumbApiError.invalidResponse)
                    return
                }
                continuation.resume(returning: (data ?? Data(), httpResponse))
            }
            task.resume()
        }
        #else
        let (data, response) = try await session.data(for: request)
        guard let httpResponse = response as? HTTPURLResponse else {
            throw CrumbApiError.invalidResponse
        }
        return (data, httpResponse)
        #endif
    }
}

public enum CrumbApiError: Error, Equatable, Sendable {
    case invalidUrl
    case invalidResponse
    case unauthorized(String)
    case forbidden(String)
    case notFound(String)
    case versionConflict(PersistedBakeRecord?)
    case httpError(statusCode: Int, message: String)
    case offline(String)
    case decodingError(String)
}

public final class CrumbApiClient: Sendable {
    private let transport: HTTPTransport

    public init(transport: HTTPTransport = URLSessionHTTPTransport()) {
        self.transport = transport
    }

    private func encodeJSON<T: Encodable>(_ value: T) throws -> Data {
        try JSONEncoder().encode(value)
    }

    private func decodeJSON<T: Decodable>(_ type: T.Type, from data: Data) throws -> T {
        try JSONDecoder().decode(type, from: data)
    }

    public static func normalizeBaseUrl(_ rawUrl: String) -> String {
        let trimmed = rawUrl.trimmingCharacters(in: .whitespacesAndNewlines)
            .trimmingCharacters(in: CharacterSet(charactersIn: "/"))
        if trimmed.isEmpty { return "http://127.0.0.1:8765" }
        if trimmed.lowercased().hasPrefix("http://") || trimmed.lowercased().hasPrefix("https://") {
            return trimmed
        }
        return "http://\(trimmed)"
    }

    // MARK: - Health & Core Bakes

    public func checkHealth(baseUrl: String) async throws -> ServerHealthStatus {
        try await request(
            baseUrl: baseUrl,
            path: "/health",
            method: "GET",
            token: nil
        )
    }

    public func listBakes(baseUrl: String, token: String? = nil) async throws -> [PersistedBakeRecord] {
        let response: BakeListResponse = try await request(
            baseUrl: baseUrl,
            path: "/api/v1/bakes",
            method: "GET",
            token: token
        )
        return response.bakes
    }

    public func submitBake(
        baseUrl: String,
        payload: BakeSyncPayload,
        token: String? = nil
    ) async throws -> PersistedBakeRecord {
        let body = try encodeJSON(payload)
        return try await request(
            baseUrl: baseUrl,
            path: "/api/v1/bakes",
            method: "POST",
            body: body,
            token: token
        )
    }

    public func upsertBake(
        baseUrl: String,
        payload: BakeSyncPayload,
        token: String? = nil
    ) async throws -> PersistedBakeRecord {
        let encodedUuid = payload.bakeUuid.addingPercentEncoding(withAllowedCharacters: .urlPathAllowed) ?? payload.bakeUuid
        let body = try encodeJSON(payload)
        return try await request(
            baseUrl: baseUrl,
            path: "/api/v1/bakes/\(encodedUuid)",
            method: "PUT",
            body: body,
            token: token
        )
    }

    public func syncBakes(
        baseUrl: String,
        payloads: [BakeSyncPayload],
        token: String? = nil
    ) async throws -> BatchSyncResponse {
        struct BatchRequest: Encodable {
            let bakes: [BakeSyncPayload]
        }
        let body = try encodeJSON(BatchRequest(bakes: payloads))
        return try await request(
            baseUrl: baseUrl,
            path: "/api/v1/bakes/sync",
            method: "POST",
            body: body,
            token: token
        )
    }

    public func uploadBakePhoto(
        baseUrl: String,
        bakeUuid: String,
        photoData: Data,
        mimeType: String = "image/jpeg",
        caption: String = "",
        token: String? = nil
    ) async throws -> UploadedPhotoRecord {
        let encodedUuid = bakeUuid.addingPercentEncoding(withAllowedCharacters: .urlPathAllowed) ?? bakeUuid
        var path = "/api/v1/bakes/\(encodedUuid)/photo"
        let trimmedCaption = caption.trimmingCharacters(in: .whitespacesAndNewlines)
        if !trimmedCaption.isEmpty,
           let q = trimmedCaption.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) {
            path += "?caption=\(q)"
        }
        return try await request(
            baseUrl: baseUrl,
            path: path,
            method: "POST",
            body: photoData,
            contentType: mimeType,
            token: token
        )
    }

    public func fetchBakePhotoBytes(
        baseUrl: String,
        pathOrUrl: String,
        token: String? = nil
    ) async throws -> Data {
        let trimmedPath = pathOrUrl.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmedPath.isEmpty else {
            throw CrumbApiError.invalidUrl
        }
        let lower = trimmedPath.lowercased()
        let urlString: String
        if lower.hasPrefix("http://") || lower.hasPrefix("https://") {
            urlString = trimmedPath
        } else {
            let normalized = Self.normalizeBaseUrl(baseUrl)
            let relative = trimmedPath.drop(while: { $0 == "/" })
            urlString = "\(normalized)/\(relative)"
        }
        guard let url = URL(string: urlString) else {
            throw CrumbApiError.invalidUrl
        }
        var req = URLRequest(url: url)
        req.httpMethod = "GET"
        req.setValue("image/*", forHTTPHeaderField: "Accept")
        if let token = token?.trimmingCharacters(in: .whitespacesAndNewlines), !token.isEmpty {
            req.setValue("Bearer \(token)", forHTTPHeaderField: "Authorization")
        }

        let (data, response) = try await performTransport(req)
        let status = response.statusCode
        if (200...299).contains(status) {
            return data
        }
        throw mapErrorStatus(status, data: data)
    }

    public func fetchStats(
        baseUrl: String,
        limit: Int = 12,
        token: String? = nil
    ) async throws -> BakeStatsResponse {
        let safeLimit = min(max(limit, 1), 100)
        return try await request(
            baseUrl: baseUrl,
            path: "/api/v1/stats?limit=\(safeLimit)",
            method: "GET",
            token: token
        )
    }

    // MARK: - Auth, Profile, Leaderboard & User Stats

    public func exchangeGoogleToken(
        baseUrl: String,
        idToken: String,
        displayName: String? = nil,
        leaderboardOptIn: Bool = true
    ) async throws -> AuthSessionResponse {
        struct GoogleAuthRequest: Encodable {
            let idToken: String
            let displayName: String?
            let leaderboardOptIn: Bool

            enum CodingKeys: String, CodingKey {
                case idToken = "id_token"
                case displayName = "display_name"
                case leaderboardOptIn = "leaderboard_opt_in"
            }
        }
        let body = try encodeJSON(GoogleAuthRequest(
            idToken: idToken,
            displayName: displayName,
            leaderboardOptIn: leaderboardOptIn
        ))
        return try await request(
            baseUrl: baseUrl,
            path: "/api/v1/auth/google",
            method: "POST",
            body: body,
            token: nil
        )
    }

    public func signInLocal(
        baseUrl: String,
        displayName: String,
        email: String? = nil,
        leaderboardOptIn: Bool = true
    ) async throws -> AuthSessionResponse {
        struct LocalAuthRequest: Encodable {
            let displayName: String
            let email: String?
            let leaderboardOptIn: Bool

            enum CodingKeys: String, CodingKey {
                case displayName = "display_name"
                case email
                case leaderboardOptIn = "leaderboard_opt_in"
            }
        }
        let trimmedName = displayName.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanName = trimmedName.isEmpty ? "Crumb Baker" : trimmedName
        let trimmedEmail = email?.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanEmailParam = (trimmedEmail?.isEmpty == false) ? trimmedEmail : nil
        let body = try encodeJSON(LocalAuthRequest(
            displayName: cleanName,
            email: cleanEmailParam,
            leaderboardOptIn: leaderboardOptIn
        ))
        do {
            return try await request(
                baseUrl: baseUrl,
                path: "/api/v1/auth/local",
                method: "POST",
                body: body,
                token: nil
            )
        } catch CrumbApiError.notFound {
            let resolvedEmail = cleanEmailParam ?? {
                let slug = Self.slugify(cleanName, separator: ".")
                let base = slug.isEmpty ? "baker-\(Self.fnv1aHex(cleanName))" : slug
                return "\(base)@local.crumb"
            }()
            let subSlug = Self.slugify(resolvedEmail, separator: "-")
            let sub = subSlug.isEmpty ? "baker" : subSlug
            let mockToken = "mock:\(sub)|\(cleanName)|\(resolvedEmail)"
            return try await exchangeGoogleToken(
                baseUrl: baseUrl,
                idToken: mockToken,
                displayName: cleanName,
                leaderboardOptIn: leaderboardOptIn
            )
        }
    }

    private static func slugify(_ input: String, separator: String) -> String {
        let lowered = input.lowercased()
        var parts: [String] = []
        var current = ""
        for ch in lowered.unicodeScalars {
            if (ch.value >= 97 && ch.value <= 122) || (ch.value >= 48 && ch.value <= 57) {
                current.unicodeScalars.append(ch)
            } else if !current.isEmpty {
                parts.append(current)
                current = ""
            }
        }
        if !current.isEmpty {
            parts.append(current)
        }
        return parts.joined(separator: separator)
    }

    private static func fnv1aHex(_ input: String) -> String {
        var hash: UInt64 = 14695981039346656037
        for byte in input.utf8 {
            hash ^= UInt64(byte)
            hash = hash &* 1099511628211
        }
        return String(format: "%012llx", hash & 0xffffffffffff)
    }

    public func logout(baseUrl: String, token: String) async throws {
        struct LogoutResp: Decodable { let loggedOut: Bool; enum CodingKeys: String, CodingKey { case loggedOut = "logged_out" } }
        let _: LogoutResp = try await request(
            baseUrl: baseUrl,
            path: "/api/v1/auth/logout",
            method: "POST",
            body: Data("{}".utf8),
            token: token
        )
    }

    public func getMe(baseUrl: String, token: String) async throws -> CrumbUser {
        let env: UserEnvelope = try await request(
            baseUrl: baseUrl,
            path: "/api/v1/me",
            method: "GET",
            token: token
        )
        return env.user
    }

    public func updateMe(
        baseUrl: String,
        token: String,
        displayName: String? = nil,
        leaderboardOptIn: Bool? = nil
    ) async throws -> CrumbUser {
        struct PatchMeRequest: Encodable {
            let displayName: String?
            let leaderboardOptIn: Bool?
            enum CodingKeys: String, CodingKey {
                case displayName = "display_name"
                case leaderboardOptIn = "leaderboard_opt_in"
            }
        }
        let body = try encodeJSON(PatchMeRequest(displayName: displayName, leaderboardOptIn: leaderboardOptIn))
        let env: UserEnvelope = try await request(
            baseUrl: baseUrl,
            path: "/api/v1/me",
            method: "PATCH",
            body: body,
            token: token
        )
        return env.user
    }

    public func fetchLeaderboard(
        baseUrl: String,
        period: String = "all",
        token: String? = nil
    ) async throws -> LeaderboardResponse {
        let safePeriod = ["all", "30d", "7d"].contains(period) ? period : "all"
        return try await request(
            baseUrl: baseUrl,
            path: "/api/v1/leaderboard?period=\(safePeriod)",
            method: "GET",
            token: token
        )
    }

    public func fetchUserStats(
        baseUrl: String,
        userUuid: String,
        token: String? = nil
    ) async throws -> UserStatsResponse {
        let encoded = userUuid.addingPercentEncoding(withAllowedCharacters: .urlPathAllowed) ?? userUuid
        return try await request(
            baseUrl: baseUrl,
            path: "/api/v1/users/\(encoded)/stats",
            method: "GET",
            token: token
        )
    }

    // MARK: - Family Sharing

    public func createFamily(
        baseUrl: String,
        name: String,
        token: String
    ) async throws -> FamilyInfo {
        struct CreateReq: Encodable { let name: String }
        let body = try encodeJSON(CreateReq(name: name))
        let env: FamilyEnvelope = try await request(
            baseUrl: baseUrl,
            path: "/api/v1/families",
            method: "POST",
            body: body,
            token: token
        )
        guard let fam = env.family else { throw CrumbApiError.invalidResponse }
        return fam
    }

    public func joinFamily(
        baseUrl: String,
        inviteCode: String,
        token: String
    ) async throws -> FamilyInfo {
        struct JoinReq: Encodable {
            let inviteCode: String
            enum CodingKeys: String, CodingKey { case inviteCode = "invite_code" }
        }
        let body = try encodeJSON(JoinReq(inviteCode: inviteCode))
        let env: FamilyEnvelope = try await request(
            baseUrl: baseUrl,
            path: "/api/v1/families/join",
            method: "POST",
            body: body,
            token: token
        )
        guard let fam = env.family else { throw CrumbApiError.invalidResponse }
        return fam
    }

    public func getCurrentFamily(baseUrl: String, token: String) async throws -> FamilyInfo? {
        let env: FamilyEnvelope = try await request(
            baseUrl: baseUrl,
            path: "/api/v1/families/current",
            method: "GET",
            token: token
        )
        return env.family
    }

    public func leaveFamily(baseUrl: String, token: String) async throws {
        struct LeaveResp: Decodable { let left: Bool }
        let _: LeaveResp = try await request(
            baseUrl: baseUrl,
            path: "/api/v1/families/leave",
            method: "POST",
            body: Data("{}".utf8),
            token: token
        )
    }

    public func fetchFamilyBakes(baseUrl: String, token: String) async throws -> FamilyBakesResponse {
        try await request(
            baseUrl: baseUrl,
            path: "/api/v1/families/current/bakes",
            method: "GET",
            token: token
        )
    }

    public func sendFamilyAction(
        baseUrl: String,
        bakeUuid: String,
        actionRequest: FamilyActionRequest,
        token: String
    ) async throws -> FamilyActionResponse {
        let encoded = bakeUuid.addingPercentEncoding(withAllowedCharacters: .urlPathAllowed) ?? bakeUuid
        let body = try encodeJSON(actionRequest)
        return try await request(
            baseUrl: baseUrl,
            path: "/api/v1/families/current/bakes/\(encoded)/actions",
            method: "POST",
            body: body,
            token: token
        )
    }

    // MARK: - Core Request Execution

    private func request<T: Decodable>(
        baseUrl: String,
        path: String,
        method: String,
        body: Data? = nil,
        contentType: String = "application/json; charset=utf-8",
        token: String?
    ) async throws -> T {
        let normalized = Self.normalizeBaseUrl(baseUrl)
        guard let url = URL(string: "\(normalized)\(path)") else {
            throw CrumbApiError.invalidUrl
        }
        var req = URLRequest(url: url)
        req.httpMethod = method
        req.setValue("application/json", forHTTPHeaderField: "Accept")
        if let token = token?.trimmingCharacters(in: .whitespacesAndNewlines), !token.isEmpty {
            req.setValue("Bearer \(token)", forHTTPHeaderField: "Authorization")
        }
        if let body {
            req.httpBody = body
            req.setValue(contentType, forHTTPHeaderField: "Content-Type")
        }

        let (data, response) = try await performTransport(req)

        let status = response.statusCode
        if (200...299).contains(status) {
            do {
                return try decodeJSON(T.self, from: data)
            } catch {
                throw CrumbApiError.decodingError(error.localizedDescription)
            }
        }

        throw mapErrorStatus(status, data: data)
    }

    private func performTransport(_ req: URLRequest) async throws -> (Data, HTTPURLResponse) {
        do {
            return try await transport.perform(req)
        } catch let apiErr as CrumbApiError {
            throw apiErr
        } catch {
            throw CrumbApiError.offline(error.localizedDescription)
        }
    }

    private func mapErrorStatus(_ status: Int, data: Data) -> CrumbApiError {
        if status == 409 {
            let conflict = try? decodeJSON(ConflictErrorPayload.self, from: data)
            return .versionConflict(conflict?.bake)
        }
        let errMsg = extractErrorMessage(from: data) ?? "HTTP \(status)"
        switch status {
        case 401: return .unauthorized(errMsg)
        case 403: return .forbidden(errMsg)
        case 404: return .notFound(errMsg)
        default: return .httpError(statusCode: status, message: errMsg)
        }
    }

    private func extractErrorMessage(from data: Data) -> String? {
        guard let obj = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else {
            return String(data: data, encoding: .utf8)?.trimmingCharacters(in: .whitespacesAndNewlines)
        }
        return obj["error"] as? String
    }
}
