import SwiftUI

struct ProductDetailView: View {
    @StateObject private var viewModel: ProductDetailViewModel

    init(productID: Int) {
        _viewModel = StateObject(wrappedValue: ProductDetailViewModel(productID: productID))
    }

    var body: some View {
        content
            .navigationTitle("Details")
            .navigationBarTitleDisplayMode(.inline)
            .task {
                await viewModel.loadIfNeeded()
            }
    }

    @ViewBuilder
    private var content: some View {
        switch viewModel.state {
        case .idle, .loading:
            ProgressView("Loading details...")
        case .failed(let message):
            VStack(spacing: 12) {
                Image(systemName: "exclamationmark.triangle")
                    .font(.largeTitle)
                    .foregroundColor(.orange)
                Text(message)
                    .multilineTextAlignment(.center)
                    .foregroundColor(.secondary)
            }
            .padding(24)
        case .loaded(let product):
            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    AsyncImage(url: product.thumbnail) { phase in
                        switch phase {
                        case .success(let image):
                            image
                                .resizable()
                                .scaledToFit()
                        case .failure:
                            Image(systemName: "photo")
                                .font(.largeTitle)
                                .foregroundColor(.secondary)
                        default:
                            ProgressView()
                        }
                    }
                    .frame(maxWidth: .infinity)
                    .frame(height: 260)
                    .background(Color(.secondarySystemBackground))
                    .clipShape(RoundedRectangle(cornerRadius: 12))

                    Text(product.title)
                        .font(.title2)
                        .fontWeight(.bold)

                    Text(product.category.capitalized)
                        .font(.subheadline)
                        .foregroundColor(.secondary)

                    Text(product.price, format: .currency(code: "USD"))
                        .font(.title3)
                        .fontWeight(.semibold)

                    Text(product.description)
                        .font(.body)
                }
                .padding()
            }
        }
    }
}
