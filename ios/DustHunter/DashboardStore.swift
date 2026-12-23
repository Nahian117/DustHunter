import Foundation
import Combine
import Security

struct DustReading: Decodable, Identifiable {
    let dust: Int
    let time: Int
    var level: String?

    var id: Int { time }
    var date: Date { Date(timeIntervalSince1970: TimeInterval(time)) }
}

struct RobotStatus: Decodable {
    let online: Bool
    let busy: Bool
    let state: String
    let nextCheck: Int
    let highCount: Int
    let alert: String
    let autoMode: Bool
    let threshold: Int
    let lastReading: DustReading?
    let readings: [DustReading]
}

@MainActor
final class DashboardStore: ObservableObject {
    @Published private(set) var isConnected = false
    @Published private(set) var status: RobotStatus?
    @Published var errorMessage: String?
    @Published var actionMessage: String?

    private let defaults = UserDefaults.standard
    private let keychain = CredentialStore()

    var savedServerURL: String { defaults.string(forKey: "serverURL") ?? "" }
    var savedUsername: String { defaults.string(forKey: "username") ?? "dusthunter" }

    init() {
        isConnected = keychain.password != nil && !savedServerURL.isEmpty
    }

    func connect(serverURL: String, username: String, password: String) async {
        let cleanedURL = serverURL.trimmingCharacters(in: .whitespacesAndNewlines)
            .trimmingCharacters(in: CharacterSet(charactersIn: "/"))
        guard let components = URLComponents(string: cleanedURL),
              ["http", "https"].contains(components.scheme?.lowercased() ?? ""),
              components.host != nil else {
            errorMessage = "Enter a valid http or https server URL."
            return
        }
        guard !username.isEmpty, !password.isEmpty else {
            errorMessage = "Enter the dashboard username and password."
            return
        }

        defaults.set(cleanedURL, forKey: "serverURL")
        defaults.set(username, forKey: "username")
        keychain.password = password
        isConnected = true
        errorMessage = nil
        await refresh()
    }

    func signOut() {
        keychain.password = nil
        status = nil
        isConnected = false
        errorMessage = nil
        actionMessage = nil
    }

    func refresh() async {
        guard isConnected else { return }
        do {
            let data = try await request(path: "/api/status", method: "GET")
            let decoder = JSONDecoder()
            decoder.keyDecodingStrategy = .convertFromSnakeCase
            status = try decoder.decode(RobotStatus.self, from: data)
            errorMessage = nil
        } catch {
            errorMessage = error.localizedDescription
        }
    }

    func sendCommand(_ name: String) async {
        do {
            _ = try await request(path: "/api/command?name=\(name)")
            actionMessage = "\(name.replacingOccurrences(of: "_", with: " ")) sent"
            await refresh()
        } catch {
            actionMessage = error.localizedDescription
        }
    }

    func setAutoMode(_ enabled: Bool) async {
        do {
            _ = try await request(path: "/api/auto?on=\(enabled)")
            await refresh()
        } catch {
            errorMessage = error.localizedDescription
        }
    }

    func setThreshold(_ value: Int) async {
        do {
            _ = try await request(path: "/api/threshold?value=\(value)")
            await refresh()
        } catch {
            errorMessage = error.localizedDescription
        }
    }

    func dismissAlert() async {
        do {
            _ = try await request(path: "/api/alert/dismiss")
            await refresh()
        } catch {
            errorMessage = error.localizedDescription
        }
    }

    private func request(path: String, method: String = "POST") async throws -> Data {
        guard let url = URL(string: savedServerURL + path) else {
            throw APIError.message("The server URL is invalid.")
        }
        guard let password = keychain.password else {
            isConnected = false
            throw APIError.message("Sign in again to continue.")
        }

        var request = URLRequest(url: url)
        request.httpMethod = method
        let credentials = "\(savedUsername):\(password)"
        request.setValue(
            "Basic \(Data(credentials.utf8).base64EncodedString())",
            forHTTPHeaderField: "Authorization"
        )

        let (data, response) = try await URLSession.shared.data(for: request)
        guard let response = response as? HTTPURLResponse else {
            throw APIError.message("The server returned an invalid response.")
        }
        guard (200..<300).contains(response.statusCode) else {
            if response.statusCode == 401 {
                isConnected = false
                throw APIError.message("Sign-in failed. Check your username and password.")
            }
            let detail = (try? JSONDecoder().decode(ErrorResponse.self, from: data).detail)
                ?? "Request failed (\(response.statusCode))."
            throw APIError.message(detail)
        }
        return data
    }
}

private struct ErrorResponse: Decodable {
    let detail: String
}

private enum APIError: LocalizedError {
    case message(String)
    var errorDescription: String? {
        if case let .message(text) = self { return text }
        return nil
    }
}

private final class CredentialStore {
    private let service = Bundle.main.bundleIdentifier ?? "com.nahian117.DustHunter"
    private let account = "dashboard-password"

    var password: String? {
        get {
            let query: [String: Any] = [
                kSecClass as String: kSecClassGenericPassword,
                kSecAttrService as String: service,
                kSecAttrAccount as String: account,
                kSecReturnData as String: true,
                kSecMatchLimit as String: kSecMatchLimitOne
            ]
            var result: CFTypeRef?
            guard SecItemCopyMatching(query as CFDictionary, &result) == errSecSuccess,
                  let data = result as? Data else { return nil }
            return String(data: data, encoding: .utf8)
        }
        set {
            let query: [String: Any] = [
                kSecClass as String: kSecClassGenericPassword,
                kSecAttrService as String: service,
                kSecAttrAccount as String: account
            ]
            SecItemDelete(query as CFDictionary)
            guard let newValue, let data = newValue.data(using: .utf8) else { return }
            var item = query
            item[kSecValueData as String] = data
            item[kSecAttrAccessible as String] = kSecAttrAccessibleWhenUnlockedThisDeviceOnly
            SecItemAdd(item as CFDictionary, nil)
        }
    }
}