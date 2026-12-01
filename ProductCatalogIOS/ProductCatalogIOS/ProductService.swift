import Foundation

enum ProductError: LocalizedError {
    case network
    case notFound
    case server
    case invalidResponse

    var errorDescription: String? {
        switch self {
        case .network:
            return "Unable to connect. Please check your internet connection and try again."
        case .notFound:
            return "This product could not be found."
        case .server:
            return "Something went wrong on the server. Please try again later."
        case .invalidResponse:
            return "Received an unexpected response. Please try again."
        }
    }
}

struct ProductService {
    private let productsURL = URL(string: "https://dummyjson.com/products")!
    private let session: URLSession

    init(session: URLSession = .shared) {
        self.session = session
    }

    func fetchProducts() async throws -> [Product] {
        let data: Data
        let response: URLResponse
        do {
            (data, response) = try await session.data(from: productsURL)
        } catch let error as URLError where error.code == .cancelled {
            throw CancellationError()
        } catch is CancellationError {
            throw CancellationError()
        } catch {
            throw ProductError.network
        }

        guard let httpResponse = response as? HTTPURLResponse else {
            throw ProductError.invalidResponse
        }
        guard (200...299).contains(httpResponse.statusCode) else {
            throw ProductError.server
        }

        do {
            return try JSONDecoder().decode(ProductResponse.self, from: data).products
        } catch {
            throw ProductError.invalidResponse
        }
    }

    func fetchProduct(id: Int) async throws -> ProductDetail {
        let url = productsURL.appendingPathComponent(String(id))
        let data = try await perform(URLRequest(url: url))
        do {
            return try JSONDecoder().decode(ProductDetail.self, from: data)
        } catch {
            throw ProductError.invalidResponse
        }
    }

    func deleteProduct(id: Int) async throws {
        var request = URLRequest(url: productsURL.appendingPathComponent(String(id)))
        request.httpMethod = "DELETE"
        let data = try await perform(request)
        guard let result = try? JSONDecoder().decode(DeleteProductResponse.self, from: data),
              result.id == id, result.isDeleted else {
            throw ProductError.invalidResponse
        }
    }

    private func perform(_ request: URLRequest) async throws -> Data {
        let data: Data
        let response: URLResponse
        do {
            (data, response) = try await session.data(for: request)
        } catch let error as URLError where error.code == .cancelled {
            throw CancellationError()
        } catch is CancellationError {
            throw CancellationError()
        } catch {
            throw ProductError.network
        }

        guard let httpResponse = response as? HTTPURLResponse else {
            throw ProductError.invalidResponse
        }
        switch httpResponse.statusCode {
        case 200...299:
            return data
        case 404:
            throw ProductError.notFound
        default:
            throw ProductError.server
        }
    }
}
