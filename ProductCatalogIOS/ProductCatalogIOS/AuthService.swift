import Foundation

enum AuthError: LocalizedError {
    case invalidCredentials(String)
    case network
    case server
    case invalidResponse

    var errorDescription: String? {
        switch self {
        case .invalidCredentials(let message):
            return message
        case .network:
            return "Unable to connect. Please check your internet connection and try again."
        case .server:
            return "Something went wrong on the server. Please try again later."
        case .invalidResponse:
            return "Received an unexpected response. Please try again."
        }
    }
}

struct AuthService {
    private let loginURL = URL(string: "https://dummyjson.com/auth/login")!
    private let session: URLSession

    init(session: URLSession = .shared) {
        self.session = session
    }

    func login(username: String, password: String) async throws -> LoginResponse {
        var request = URLRequest(url: loginURL)
        request.httpMethod = "POST"
        request.setValue("application/json", forHTTPHeaderField: "Content-Type")
        request.httpBody = try JSONEncoder().encode(LoginRequest(username: username, password: password))

        let data: Data
        let response: URLResponse
        do {
            (data, response) = try await session.data(for: request)
        } catch {
            throw AuthError.network
        }

        guard let httpResponse = response as? HTTPURLResponse else {
            throw AuthError.invalidResponse
        }

        switch httpResponse.statusCode {
        case 200...299:
            do {
                return try JSONDecoder().decode(LoginResponse.self, from: data)
            } catch {
                throw AuthError.invalidResponse
            }
        case 400...499:
            let message = (try? JSONDecoder().decode(APIErrorResponse.self, from: data))?.message
            throw AuthError.invalidCredentials(message ?? "Invalid username or password.")
        default:
            throw AuthError.server
        }
    }
}
