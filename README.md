# Product Catalog App: Mobile Developer Assessment

This repository holds the three tasks of the *Mobile Developer Assessment: Product Catalog App* practical test. All three use the public [DummyJSON](https://dummyjson.com) API.

| Task | Folder | Platform and stack | AI tools |
|---|---|---|---|
| 1 | [`ProductCatalogAndroid/`](ProductCatalogAndroid/) | Android, Kotlin, Jetpack Compose (Material 3), MVVM, Retrofit/OkHttp, Coroutines/StateFlow | Allowed; used. See [`AI_PROMPT_LOG.md`](ProductCatalogAndroid/AI_PROMPT_LOG.md) |
| 2 | [`ProductCatalogIOS/`](ProductCatalogIOS/) | iOS, Swift, SwiftUI, URLSession, Codable, async/await | **Not allowed, but used.** See below |
| 3 | [`RNProductCatalogApp/`](RNProductCatalogApp/) | React Native 0.88 (TypeScript) with a custom native camera module in Kotlin and Swift | Allowed; used. See [`AI_PROMPT_LOG.md`](RNProductCatalogApp/AI_PROMPT_LOG.md) |

```
ProductCatalogApp/
├── ProductCatalogAndroid/   Task 1: Android app (Gradle project)
├── ProductCatalogIOS/       Task 2: iOS app (Xcode project)
├── RNProductCatalogApp/     Task 3: React Native app (android/ + ios/ + src/)
└── README.md
```

Each project has its own README with full setup steps, the features built, verification notes, what was skipped and next steps.

## Minimum platform versions

| Project | Android | iOS |
|---|---|---|
| Task 1: Android | 7.0 (API 24) | n/a |
| Task 2: iOS | n/a | 15.0 |
| Task 3: React Native | 7.0 (API 24) | 15.1 |

## How to run

**Task 1: Android** (JDK 17, Android SDK 36):

```sh
cd ProductCatalogAndroid
./gradlew installDebug        # or ./gradlew assembleDebug → app/build/outputs/apk/debug/app-debug.apk
```

**Task 2: iOS** (Xcode; built with 27.2): open `ProductCatalogIOS/ProductCatalogIOS.xcodeproj`, choose the `ProductCatalogIOS` scheme and a simulator, then press Run.

**Task 3: React Native** (Node 22/24 LTS, Yarn 1.22, JDK 17, Xcode + CocoaPods for iOS):

```sh
cd RNProductCatalogApp
yarn install
yarn start                    # keep Metro running, then in another terminal:
yarn android                  # or: bundle install && (cd ios && bundle exec pod install) && yarn ios
```

## Task 2: iOS implementation

Details are in [`ProductCatalogIOS/README.md`](ProductCatalogIOS/README.md).

* **Login:** DummyJSON `POST /auth/login`, with an error message on failure.
* **Product list:** thumbnail, name and category, with a loading state, an error state with Retry, and an empty state.
* **Swipe-to-delete:** `DELETE /products/{id}`. The row is removed only after a successful response; on failure an alert is shown and the row stays.
* **Product details:** tapping a product opens a detail screen fetched with `GET /products/{id}`.
* **Networking:** `URLSession` with `Codable` models and `async`/`await`. The view models are `@MainActor` `ObservableObject`s.

## Known limitations (summary)

The project READMEs list these in full.

* **Task 1:**
  * Images come from the system Photo Picker only. There is no camera capture, so there is no runtime permission to handle.
  * Add, edit and delete changes last only for the current session, because DummyJSON doesn't store them.
  * Manual testing was done on one API 36 emulator only.
  * A two-finger pinch was tested only by an instrumented test, not by hand in the running app.
* **Task 2:**
  * The access token isn't stored or sent on later requests.
  * There's no pagination: the app shows DummyJSON's default first page of 30 products.
  * There are no unit or UI tests.
  * It hasn't been tested on a physical iPhone; only the simulator was used.
  * Add, edit, filtering, camera, image editing and extra gestures were not built, because they are outside Task 2's scope.
* **Task 3:**
  * iOS photo capture has not been tested. The available simulators have no camera device, so the module returns `E_NO_CAMERA_HARDWARE`. The iOS permission flow on the final build also still needs a physical iPhone.
  * Login is implemented and tested in the API layer, but not wired into the UI.

## AI usage and Task 2 compliance

* **Tasks 1 and 3** were built with Claude Code (Claude Opus 5.5). Each project's `AI_PROMPT_LOG.md` lists the tools, the key prompts, and AI mistakes with how they were found and fixed.
* **Task 2:** the assessment says no AI tools may be used. **The local Claude Code session records show that Claude Code generated the Task 2 code, so Task 2 does not meet that rule.** This repository therefore does not claim that Task 2 was written without AI.
