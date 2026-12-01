import SwiftUI

struct LoginView: View {
    @StateObject private var viewModel = LoginViewModel()
    let onLoginSuccess: (LoginResponse) -> Void

    var body: some View {
        VStack(spacing: 16) {
            Text("Product Catalog")
                .font(.largeTitle)
                .fontWeight(.bold)
                .padding(.bottom, 24)

            TextField("Username", text: $viewModel.username)
                .textContentType(.username)
                .textInputAutocapitalization(.never)
                .disableAutocorrection(true)
                .textFieldStyle(.roundedBorder)

            SecureField("Password", text: $viewModel.password)
                .textContentType(.password)
                .textFieldStyle(.roundedBorder)

            if let errorMessage = viewModel.errorMessage {
                Text(errorMessage)
                    .font(.footnote)
                    .foregroundColor(.red)
                    .multilineTextAlignment(.center)
            }

            Button {
                Task {
                    if let response = await viewModel.login() {
                        onLoginSuccess(response)
                    }
                }
            } label: {
                ZStack {
                    Text("Login")
                        .fontWeight(.semibold)
                        .opacity(viewModel.isLoading ? 0 : 1)
                    if viewModel.isLoading {
                        ProgressView()
                    }
                }
                .frame(maxWidth: .infinity)
                .padding(.vertical, 12)
            }
            .buttonStyle(.borderedProminent)
            .disabled(viewModel.isLoading)
        }
        .padding(24)
        .disabled(viewModel.isLoading)
    }
}
