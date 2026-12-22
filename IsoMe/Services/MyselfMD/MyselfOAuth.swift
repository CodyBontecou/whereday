import AuthenticationServices
import CryptoKit
import Foundation

/// Sign-in for "Connect to myself.md": OAuth 2.0 authorization code + PKCE (S256) in the system browser sheet.
/// The access token only creates a connection and is never stored (myself.md `docs/cloud/app-api.md` §1).
enum MyselfOAuth {
    static var issuer: URL { MyselfClient.server.appendingPathComponent("auth/realms/myselfmd") }
    static let clientID = "whereday-phone"
    static let redirectURI = "whereday://myself-md/oauth"
    static let callbackScheme = "whereday"
    static let scope = "myselfmd.connect"
    static var resource: String { MyselfClient.server.appendingPathComponent("v1").absoluteString }

    /// Providers the Connect screen offers, sent as `kc_idp_hint` (the name myself.md's sign-in already reads). Unknown or
    /// missing values fall back to the provider chooser.
    enum Provider: String, Sendable { case apple, google }

    struct Endpoints: Decodable, Equatable, Sendable {
        let authorization: URL
        let token: URL
        enum CodingKeys: String, CodingKey {
            case authorization = "authorization_endpoint"
            case token = "token_endpoint"
        }
    }

    struct PKCE: Equatable, Sendable {
        let verifier: String
        let challenge: String

        /// 32 random bytes as base64url (43 characters), as RFC 7636 recommends.
        static func make() -> PKCE {
            var bytes = [UInt8](repeating: 0, count: 32)
            _ = SecRandomCopyBytes(kSecRandomDefault, bytes.count, &bytes)
            return PKCE(verifier: base64URL(Data(bytes)))
        }

        init(verifier: String) {
            self.verifier = verifier
            challenge = MyselfOAuth.base64URL(Data(SHA256.hash(data: Data(verifier.utf8))))
        }
    }

    enum Failure: Error, Equatable, Sendable {
        case canceled
        case stateMismatch
        case denied(String)
        case discovery
        case tokenExchange(status: Int)
    }

    static func base64URL(_ data: Data) -> String {
        data.base64EncodedString().replacingOccurrences(of: "+", with: "-").replacingOccurrences(of: "/", with: "_").replacingOccurrences(of: "=", with: "")
    }

    static func randomState() -> String {
        var bytes = [UInt8](repeating: 0, count: 16)
        _ = SecRandomCopyBytes(kSecRandomDefault, bytes.count, &bytes)
        return base64URL(Data(bytes))
    }

    static func authorizationURL(endpoints: Endpoints, pkce: PKCE, state: String, provider: Provider?) -> URL {
        var components = URLComponents(url: endpoints.authorization, resolvingAgainstBaseURL: false)!
        var items = (components.queryItems ?? []) + [
            URLQueryItem(name: "response_type", value: "code"),
            URLQueryItem(name: "client_id", value: clientID),
            URLQueryItem(name: "redirect_uri", value: redirectURI),
            URLQueryItem(name: "scope", value: scope),
            URLQueryItem(name: "resource", value: resource),
            URLQueryItem(name: "state", value: state),
            URLQueryItem(name: "code_challenge", value: pkce.challenge),
            URLQueryItem(name: "code_challenge_method", value: "S256"),
        ]
        if let provider, !MyselfClient.isStaging { items.append(URLQueryItem(name: "kc_idp_hint", value: provider.rawValue)) }
        components.queryItems = items
        return components.url!
    }

    /// The code from the redirect, after checking `state`. An `error` in the redirect is the person declining or the server refusing.
    static func code(from callback: URL, expectedState: String) throws -> String {
        let items = URLComponents(url: callback, resolvingAgainstBaseURL: false)?.queryItems ?? []
        func value(_ name: String) -> String? { items.first { $0.name == name }?.value }
        guard value("state") == expectedState else { throw Failure.stateMismatch }
        if let error = value("error") { throw error == "access_denied" ? Failure.canceled : Failure.denied(error) }
        guard let code = value("code"), !code.isEmpty else { throw Failure.denied("missing_code") }
        return code
    }

    static func tokenRequest(endpoints: Endpoints, code: String, pkce: PKCE) -> URLRequest {
        var request = URLRequest(url: endpoints.token)
        request.httpMethod = "POST"
        request.setValue("application/x-www-form-urlencoded", forHTTPHeaderField: "Content-Type")
        var form = URLComponents()
        form.queryItems = [
            URLQueryItem(name: "grant_type", value: "authorization_code"),
            URLQueryItem(name: "code", value: code),
            URLQueryItem(name: "redirect_uri", value: redirectURI),
            URLQueryItem(name: "client_id", value: clientID),
            URLQueryItem(name: "code_verifier", value: pkce.verifier),
            URLQueryItem(name: "resource", value: resource),
        ]
        // `+` would read as a space in a form body.
        request.httpBody = Data((form.percentEncodedQuery ?? "").replacingOccurrences(of: "+", with: "%2B").utf8)
        return request
    }

    static func discover(session: URLSession = .shared) async throws -> Endpoints {
        let url = issuer.appendingPathComponent(".well-known/openid-configuration")
        guard let (data, response) = try? await session.data(from: url),
              (response as? HTTPURLResponse)?.statusCode == 200,
              let endpoints = try? JSONDecoder().decode(Endpoints.self, from: data),
              endpoints.authorization.scheme == "https", endpoints.token.scheme == "https" else { throw Failure.discovery }
        return endpoints
    }

    static func exchange(code: String, pkce: PKCE, endpoints: Endpoints, session: URLSession = .shared) async throws -> String {
        let (data, response) = try await session.data(for: tokenRequest(endpoints: endpoints, code: code, pkce: pkce))
        let status = (response as? HTTPURLResponse)?.statusCode ?? 0
        guard status == 200,
              let token = (try? JSONSerialization.jsonObject(with: data) as? [String: Any])?["access_token"] as? String,
              !token.isEmpty else { throw Failure.tokenExchange(status: status) }
        return token
    }

    /// Runs the browser sheet and returns an access token. The existing myself.md browser sign-in is reused.
    @MainActor
    static func signIn(provider: Provider?, anchor: ASPresentationAnchor, session: URLSession = .shared) async throws -> String {
        let endpoints = try await discover(session: session)
        let pkce = PKCE.make()
        let state = randomState()
        let url = authorizationURL(endpoints: endpoints, pkce: pkce, state: state, provider: provider)
        let callback: URL = try await withCheckedThrowingContinuation { continuation in
            let context = PresentationContext(anchor: anchor)
            let web = ASWebAuthenticationSession(url: url, callbackURLScheme: callbackScheme) { url, error in
                withExtendedLifetime(context) {
                    if let url { continuation.resume(returning: url) }
                    else if let error = error as? ASWebAuthenticationSessionError, error.code == .canceledLogin { continuation.resume(throwing: Failure.canceled) }
                    else { continuation.resume(throwing: error ?? Failure.canceled) }
                }
            }
            web.presentationContextProvider = context
            web.prefersEphemeralWebBrowserSession = false
            if !web.start() { continuation.resume(throwing: Failure.canceled) }
        }
        let code = try code(from: callback, expectedState: state)
        return try await exchange(code: code, pkce: pkce, endpoints: endpoints, session: session)
    }

    private final class PresentationContext: NSObject, ASWebAuthenticationPresentationContextProviding {
        let anchor: ASPresentationAnchor
        init(anchor: ASPresentationAnchor) { self.anchor = anchor }
        func presentationAnchor(for session: ASWebAuthenticationSession) -> ASPresentationAnchor { anchor }
    }
}
