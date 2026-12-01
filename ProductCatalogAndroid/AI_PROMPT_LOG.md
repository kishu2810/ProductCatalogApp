# AI Prompt Log

## Tools used

- **Claude Code** (Anthropic CLI agent, model Claude Opus 5.5) — code generation, refactoring, test writing, running Gradle, and driving the Android Emulator.
- **Gradle wrapper** — `testDebugUnitTest`, `assembleDebug`, `connectedDebugAndroidTest`.
- **adb + Android Emulator** (`Medium_Phone_API_36.0`) — installing the app, UI automation (`input`, `uiautomator dump`), screenshots, network throttling, reading app-private files.
- **curl** — probing the real DummyJSON endpoints before relying on their behaviour.

All AI output was reviewed, built and tested; claims of verification below refer to tests and emulator runs actually performed.

## Important prompts

The work was done in five steps, each given as a written task to Claude Code.

| Step | Prompt (summary) | Outcome |
|---|---|---|
| 1 | "Build a native Android Product Catalog application using Kotlin … Inspect my current working directory and development environment … Use Kotlin, Jetpack Compose, MVVM, Coroutines, StateFlow, ViewModel, Repository pattern, Retrofit, JUnit … Configure DummyJSON base URL … Implement MainActivity, application theme, and basic navigation foundation … Do not implement product features yet. Do not implement login yet … Do not use mock API responses … Run `./gradlew assembleDebug`." | Compose + MVVM skeleton with manual DI (`AppContainer`), one Retrofit/OkHttp client (`BASE_URL` in `BuildConfig`), `BaseRepository.safeApiCall` error mapping, `ApiResult` / `UiState` models, placeholder navigation, `INTERNET` permission. `assembleDebug` succeeded; 5 unit tests passed. |
| 2 | "Implement complete login and authentication using the DummyJSON API … `POST /auth/login` … Implement a TokenManager abstraction … Store accessToken securely … Choose a secure storage implementation compatible with the project. Avoid introducing deprecated or incompatible libraries … OkHttp interceptor … `Authorization: Bearer <accessToken>` … Do not log authorization headers … unit tests … Do not claim emulator testing if only a build was performed." | `LoginRequest`/`LoginResponse`, `AuthRepository`, `AuthInterceptor`, `LoginScreen` + `AuthViewModel`, logout. Because `androidx.security-crypto` (EncryptedSharedPreferences) is deprecated, tokens are encrypted with an AES-256/GCM key held in the Android Keystore (`KeystoreTokenManager`). Logging set to BASIC with the `Authorization` header redacted. 30 unit tests passed; login verified on the `Medium_Phone_API_36.0` emulator. |

Steps 1–2 were run in an earlier Claude Code session (29 Nov 2026). The quotes above are excerpts from the prompts recorded in that session; "…" marks omitted text.
| 3 | "Implement a complete product listing screen using the real DummyJSON API … pagination with page size 10 … category filtering … pull-to-refresh … unit tests … verify on the emulator." | Listing, pagination, category chips, refresh, tests. |
| 4 | "Initialise Git with a baseline commit … implement add/edit (`POST /products/add`, `PUT /products/{id}`), Photo Picker image selection, swipe-to-delete (`DELETE /products/{id}`) … DummyJSON does not persist changes … do not claim it was saved." | Form, picker, swipe-to-delete, session overlay, 26 new tests, two commits. |
| 5 | "Implement freehand image annotation with Undo/Clear/Save/Cancel, saving a real annotated image to private storage … pinch-to-zoom with pan and reset … tests … README and AI prompt log … final commit." | Annotation editor + exporter, zoom viewer, unit + instrumented tests, documentation. |

Follow-up instructions that shaped the result: verify everything on the emulator and never claim a test that was not run; keep the existing architecture; no secrets in Git.

## Incorrect AI suggestions and how they were corrected

1. **Wrong conclusion about the DummyJSON API.** While probing `POST /products/add` and `PUT /products/1` with curl, the AI concluded that DummyJSON *ignores the request body*, which would have meant designing around a non-existent limitation.
   *Identified:* the `PUT` response returned the original title unchanged, which was inconsistent with DummyJSON's documentation. *Corrected:* the curl call had an unquoted `Content-Type` header; re-running with `-H 'Content-Type: application/json'` showed the body is echoed. The real limitations (every add returns id 195; `PUT`/`DELETE` on that id return 404) were then confirmed and handled.

2. **Navigation redirect that would close the product form on rotation.** The Step 2 auth redirect navigated to Products whenever the current route was not exactly `products`. When the add/edit form route was added, the AI noticed this would send a user on the form back to the list after any activity recreation (e.g. rotation). *Corrected:* the redirect now only switches when the current screen belongs to the other session state (Login vs. signed-in screens); rotation on the form and annotation screens was then verified on the emulator.

3. **Scroll position reset after rotation.** Earlier AI-generated listing code called `scrollToItem(0)` in a `LaunchedEffect` keyed on the selected category. *Identified:* in code review — the effect also runs on first composition, so after rotation it overrode the restored scroll position. *Corrected:* removed; a category change already replaces the grid with the full-screen loader, so it always starts at the top.

4. **Pagination cursor based on filtered items.** The next `skip` was computed from the number of products the app kept after dropping invalid ones. *Identified:* review against the requirement to use the API's `skip`/`limit`/`total`. *Corrected:* the cursor now advances by the API's `limit`, with a unit test for a page containing an invalid item.

5. **Unworkable verification plan for pinch-to-zoom.** The AI planned to inject a two-finger pinch on the emulator with `sendevent`. *Identified:* `Permission denied`, and `adb root` is unavailable on the Play Store emulator image. *Corrected:* added an instrumented Compose UI test that injects real multi-touch pinch/pan gestures into the viewer; double-tap zoom, pan and reset were checked in the running app. The README states that two-finger pinch was not performed by hand in the running app.

6. **Overlapping "Deleting…" indicator.** The first version drew the label directly over the card text. *Identified:* emulator screenshot during a throttled delete. *Corrected:* the indicator now sits on its own opaque pill. (The original state was captured on screen; the restyled pill was not re-captured because the follow-up delete completed too quickly.)
