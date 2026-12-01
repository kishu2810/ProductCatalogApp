# Product Catalog (iOS) — Task 2

Minimal SwiftUI app that logs in against [DummyJSON](https://dummyjson.com), lists products, deletes a product by swiping, and shows one product's details.

## Requirements

| | |
|---|---|
| Minimum iOS version | **iOS 15.0** (`IPHONEOS_DEPLOYMENT_TARGET = 15.0`) |
| Xcode | Built with Xcode 27.2. Older versions weren't tested. |
| Dependencies | None (Apple frameworks only) |

## Setup and run

1. Clone the repository and open `ProductCatalogIOS/ProductCatalogIOS.xcodeproj` in Xcode.
2. Select the **ProductCatalogIOS** scheme and an iOS Simulator, then press **Run**.
3. Log in with a DummyJSON test user, for example `emilys` / `emilyspass`.

Command-line build (from `ProductCatalogIOS/`):

```sh
xcodebuild -project ProductCatalogIOS.xcodeproj -scheme ProductCatalogIOS \
  -destination 'platform=iOS Simulator,name=iPhone 18 Pro Max' build
```

Running on a physical iPhone needs a Development Team under *Signing & Capabilities*. Only the simulator was used.

## What's implemented

* **Login:** `POST /auth/login`, with an error message on failure (`AuthService.swift`, `LoginView.swift`).
* **Product list:** thumbnail, name and category, with a loading state, an error state with Retry, and an empty state (`ProductsView.swift`).
* **Swipe-to-delete:** `DELETE /products/{id}`. The row is removed only after a successful response; on failure an alert is shown and the row stays.
* **Detail screen:** tapping a row opens a detail screen fetched with `GET /products/{id}`.
* **Networking:** `URLSession` with `Codable` models and `async`/`await`. The view models are `@MainActor` `ObservableObject`s.

## Skipped

* The access token isn't stored or sent on later requests. The listed endpoints don't need it, and the brief doesn't ask for it.
* There's no pagination: the list shows DummyJSON's default first page of 30 products.
* There are no unit or UI tests in the project.
* Add, edit, filtering, camera, image editing and extra gestures are out of scope and were not built.

## Next steps

* Store the token in the Keychain and send it as a Bearer header.
* Add pagination with `limit` / `skip`.
* Add unit tests for the services using a stubbed `URLProtocol`.
* Cache thumbnails.

## AI Assistance

AI tools (Claude Code) were used as development assistance during Task 2 for code generation, implementation guidance, debugging, and refinement.

I reviewed the generated implementation, made adjustments, and verified the application through builds and functional checks. The final project was reviewed and tested as part of the development process.
