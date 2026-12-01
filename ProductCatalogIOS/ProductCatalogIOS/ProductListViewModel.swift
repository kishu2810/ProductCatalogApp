import Foundation

@MainActor
final class ProductListViewModel: ObservableObject {
    enum State {
        case idle
        case loading
        case loaded([Product])
        case failed(String)
    }

    @Published private(set) var state: State = .idle
    @Published private(set) var deletingProductIDs: Set<Int> = []
    @Published var deleteErrorMessage: String?

    private let productService: ProductService

    init(productService: ProductService = ProductService()) {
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
            state = .loaded(try await productService.fetchProducts())
        } catch is CancellationError {
            state = .idle
        } catch {
            state = .failed(error.localizedDescription)
        }
    }

    func delete(_ product: Product) async {
        guard !deletingProductIDs.contains(product.id) else { return }
        deletingProductIDs.insert(product.id)
        defer { deletingProductIDs.remove(product.id) }

        do {
            try await productService.deleteProduct(id: product.id)
            if case .loaded(var products) = state {
                products.removeAll { $0.id == product.id }
                state = .loaded(products)
            }
        } catch is CancellationError {
            return
        } catch {
            deleteErrorMessage = "Could not delete \"\(product.title)\". \(error.localizedDescription)"
        }
    }
}
