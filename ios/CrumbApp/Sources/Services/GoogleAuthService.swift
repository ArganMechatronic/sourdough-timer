import Foundation
import AuthenticationServices
import CryptoKit
import UIKit

enum GoogleAuthError: LocalizedError {
    case notConfigured
    case cancelled
    case missingCode
    case tokenExchangeFailed(String)

    var errorDescription: String? {
        switch self {
        case .notConfigured:
            return "Google iOS Client ID is not configured. Copy Config/Signing.xcconfig.example to Config/Signing.xcconfig to enable Google Sign-In."
        case .cancelled:
            return "Sign-in cancelled."
        case .missingCode:
            return "Authorization code missing from Google callback."
        case .tokenExchangeFailed(let msg):
            return msg
        }
    }
}

/// Zero-dependency OAuth 2.0 PKCE client for Google OIDC via ASWebAuthenticationSession.
/// Reads parameterized `GOOGLE_IOS_CLIENT_ID` and `GOOGLE_IOS_URL_SCHEME` from Info.plist.
@MainActor
final class GoogleAuthService: NSObject, ASWebAuthenticationPresentationContextProviding {
    private var authSession: ASWebAuthenticationSession?

    static var clientId: String {
        (Bundle.main.object(forInfoDictionaryKey: "GOOGLE_IOS_CLIENT_ID") as? String ?? "")
            .trimmingCharacters(in: .whitespacesAndNewlines)
    }

    static var urlScheme: String {
        (Bundle.main.object(forInfoDictionaryKey: "GOOGLE_IOS_URL_SCHEME") as? String ?? "")
            .trimmingCharacters(in: .whitespacesAndNewlines)
    }

    static var isConfigured: Bool {
        !clientId.isEmpty &&
        !clientId.contains("placeholder") &&
        !urlScheme.isEmpty &&
        !urlScheme.contains("placeholder")
    }

    func signInAndGetIdToken() async throws -> String {
        let cid = Self.clientId
        let scheme = Self.urlScheme
        guard Self.isConfigured else {
            throw GoogleAuthError.notConfigured
        }

        let verifier = randomURLSafeString(length: 64)
        let challenge = codeChallengeS256(for: verifier)
        let redirectUri = "\(scheme):/oauthredirect"

        var components = URLComponents(string: "https://accounts.google.com/o/oauth2/v2/auth")!
        components.queryItems = [
            URLQueryItem(name: "client_id", value: cid),
            URLQueryItem(name: "redirect_uri", value: redirectUri),
            URLQueryItem(name: "response_type", value: "code"),
            URLQueryItem(name: "scope", value: "openid email profile"),
            URLQueryItem(name: "code_challenge", value: challenge),
            URLQueryItem(name: "code_challenge_method", value: "S256")
        ]

        let callbackUrl = try await runWebAuth(url: components.url!, callbackScheme: scheme)
        guard let queryItems = URLComponents(url: callbackUrl, resolvingAgainstBaseAddress: false)?.queryItems,
              let code = queryItems.first(where: { $0.name == "code" })?.value,
              !code.isEmpty else {
            throw GoogleAuthError.missingCode
        }

        return try await exchangeCodeForIdToken(
            code: code,
            codeVerifier: verifier,
            clientId: cid,
            redirectUri: redirectUri
        )
    }

    private func runWebAuth(url: URL, callbackScheme: String) async throws -> URL {
        try await withCheckedThrowingContinuation { continuation in
            let session = ASWebAuthenticationSession(url: url, callbackURLScheme: callbackScheme) { callbackUrl, error in
                if let error {
                    let nsErr = error as NSError
                    if nsErr.domain == ASWebAuthenticationSessionErrorDomain &&
                        nsErr.code == ASWebAuthenticationSessionError.canceledLogin.rawValue {
                        continuation.resume(throwing: GoogleAuthError.cancelled)
                    } else {
                        continuation.resume(throwing: error)
                    }
                    return
                }
                guard let callbackUrl else {
                    continuation.resume(throwing: GoogleAuthError.missingCode)
                    return
                }
                continuation.resume(returning: callbackUrl)
            }
            session.presentationContextProvider = self
            session.prefersEphemeralWebBrowserSession = false
            self.authSession = session
            session.start()
        }
    }

    private func exchangeCodeForIdToken(
        code: String,
        codeVerifier: String,
        clientId: String,
        redirectUri: String
    ) async throws -> String {
        var req = URLRequest(url: URL(string: "https://oauth2.googleapis.com/token")!)
        req.httpMethod = "POST"
        req.setValue("application/x-www-form-urlencoded", forHTTPHeaderField: "Content-Type")

        var bodyComps = URLComponents()
        bodyComps.queryItems = [
            URLQueryItem(name: "client_id", value: clientId),
            URLQueryItem(name: "code", value: code),
            URLQueryItem(name: "code_verifier", value: codeVerifier),
            URLQueryItem(name: "grant_type", value: "authorization_code"),
            URLQueryItem(name: "redirect_uri", value: redirectUri)
        ]
        req.httpBody = bodyComps.percentEncodedQuery?.data(using: .utf8)

        let (data, response) = try await URLSession.shared.data(for: req)
        guard let http = response as? HTTPURLResponse, (200...299).contains(http.statusCode),
              let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              let idToken = json["id_token"] as? String, !idToken.isEmpty else {
            throw GoogleAuthError.tokenExchangeFailed("Unable to retrieve Google ID token.")
        }
        return idToken
    }

    nonisolated func presentationAnchor(for session: ASWebAuthenticationSession) -> ASPresentationAnchor {
        MainActor.assumeIsolated {
            UIApplication.shared.connectedScenes
                .compactMap { $0 as? UIWindowScene }
                .flatMap(\.windows)
                .first(where: \.isKeyWindow) ?? ASPresentationAnchor()
        }
    }

    private func randomURLSafeString(length: Int) -> String {
        var bytes = [UInt8](repeating: 0, count: length)
        _ = SecRandomCopyBytes(kSecRandomDefault, bytes.count, &bytes)
        return Data(bytes).base64EncodedString()
            .replacingOccurrences(of: "+", with: "-")
            .replacingOccurrences(of: "/", with: "_")
            .replacingOccurrences(of: "=", with: "")
    }

    private func codeChallengeS256(for verifier: String) -> String {
        let digest = SHA256.hash(data: Data(verifier.utf8))
        return Data(digest).base64EncodedString()
            .replacingOccurrences(of: "+", with: "-")
            .replacingOccurrences(of: "/", with: "_")
            .replacingOccurrences(of: "=", with: "")
    }
}
