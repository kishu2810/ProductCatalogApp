import Foundation

struct Product: Decodable, Identifiable {
    let id: Int
    let title: String
    let category: String
    let thumbnail: URL
}

struct ProductResponse: Decodable {
    let products: [Product]
}

struct ProductDetail: Decodable {
    let id: Int
    let title: String
    let category: String
    let description: String
    let price: Double
    let thumbnail: URL
}

struct DeleteProductResponse: Decodable {
    let id: Int
    let isDeleted: Bool
}
