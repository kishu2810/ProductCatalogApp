import SwiftUI

struct ContentView: View {
    @State private var isLoggedIn = false

    var body: some View {
        if isLoggedIn {
            ProductsView()
        } else {
            LoginView { _ in
                isLoggedIn = true
            }
        }
    }
}
