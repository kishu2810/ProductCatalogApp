import Foundation

@MainActor
final class ProductDetailViewModel: ObservableObject {
    enum State {
        case idle
        case loading
        case loaded(ProductDetail)
        case failed(String)
    }

    @Published private(set) var state: State = .idle

    private let productID: Int
    private let productService: ProductService

    init(productID: Int, productService: ProductService = ProductService()) {
        self.productID = productID
        self.productService = productService
    }

    func loadIfNeeded() async {
        guard case .idle = state else { return }
        await load()
    }

    func load() async {
        if case .loading = state { return }
        state = .loading

        do {
            state = .loaded(try await productService.fetchProduct(id: productID))
        } catch is CancellationError {
            state = .idle
        } catch {
            state = .failed(error.localizedDescription)
        }
    }
}
