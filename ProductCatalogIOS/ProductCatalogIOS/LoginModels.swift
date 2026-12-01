import Foundation

struct LoginRequest: Encodable {
    let username: String
    let password: String
}

struct LoginResponse: Decodable {
    let id: Int
    let username: String
    let firstName: String
    let lastName: String
    let accessToken: String
}

struct APIErrorResponse: Decodable {
    let message: String
}
