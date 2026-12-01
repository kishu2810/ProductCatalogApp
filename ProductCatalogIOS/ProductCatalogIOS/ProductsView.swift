import SwiftUI

struct ProductsView: View {
    @StateObject private var viewModel = ProductListViewModel()

    var body: some View {
        NavigationView {
            content
                .navigationTitle("Products")
        }
        .navigationViewStyle(.stack)
        .task {
            await viewModel.loadIfNeeded()
        }
        .alert(
            "Delete Failed",
            isPresented: Binding(
                get: { viewModel.deleteErrorMessage != nil },
                set: { if !$0 { viewModel.deleteErrorMessage = nil } }
            ),
            actions: { Button("OK", role: .cancel) {} },
            message: { Text(viewModel.deleteErrorMessage ?? "") }
        )
    }

    @ViewBuilder
    private var content: some View {
        switch viewModel.state {
        case .idle, .loading:
            ProgressView("Loading products...")
        case .failed(let message):
            VStack(spacing: 12) {
                Image(systemName: "exclamationmark.triangle")
                    .font(.largeTitle)
                    .foregroundColor(.orange)
                Text(message)
                    .multilineTextAlignment(.center)
                    .foregroundColor(.secondary)
                Button("Retry") {
                    Task { await viewModel.load() }
                }
                .buttonStyle(.borderedProminent)
            }
            .padding(24)
        case .loaded(let products) where products.isEmpty:
            VStack(spacing: 12) {
                Image(systemName: "shippingbox")
                    .font(.largeTitle)
                    .foregroundColor(.secondary)
                Text("No products found")
                    .foregroundColor(.secondary)
            }
        case .loaded(let products):
            List(products) { product in
                let isDeleting = viewModel.deletingProductIDs.contains(product.id)
                NavigationLink(destination: ProductDetailView(productID: product.id)) {
                    ProductRow(product: product)
                }
                .swipeActions(edge: .trailing, allowsFullSwipe: false) {
                    if !isDeleting {
                        Button {
                            Task { await viewModel.delete(product) }
                        } label: {
                            Label("Delete", systemImage: "trash")
                        }
                        .tint(.red)
                    }
                }
            }
            .listStyle(.plain)
        }
    }
}

private struct ProductRow: View {
    let product: Product

    var body: some View {
        HStack(spacing: 12) {
            AsyncImage(url: product.thumbnail) { phase in
                switch phase {
                case .success(let image):
                    image
                        .resizable()
                        .scaledToFill()
                case .failure:
                    Image(systemName: "photo")
                        .foregroundColor(.secondary)
                default:
                    ProgressView()
                }
            }
            .frame(width: 60, height: 60)
            .background(Color(.secondarySystemBackground))
            .clipShape(RoundedRectangle(cornerRadius: 8))

            VStack(alignment: .leading, spacing: 4) {
                Text(product.title)
                    .font(.headline)
                Text(product.category.capitalized)
                    .font(.subheadline)
                    .foregroundColor(.secondary)
            }
        }
        .padding(.vertical, 4)
    }
}
