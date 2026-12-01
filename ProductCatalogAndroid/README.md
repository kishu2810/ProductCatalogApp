# Product Catalog (Android)

Native Android app in Kotlin and Jetpack Compose (Material 3) that signs in against the public [DummyJSON](https://dummyjson.com) API, browses its product catalog, and lets the user add, edit, delete and annotate products during a session.

## Requirements

| | |
|---|---|
| Minimum Android version | **Android 7.0 (API 24)** — `minSdk 24` |
| Target / compile SDK | API 36 |
| JDK | 17 |
| Build | Gradle 9.4.1 (wrapper included), Android Gradle Plugin 9.2.1, Kotlin 2.2.10 |
| Network | Internet access to `https://dummyjson.com` and `https://cdn.dummyjson.com` |

## Setup and run

1. Install Android Studio (or the Android SDK command-line tools) with SDK Platform 36 and JDK 17.
2. Clone the repository and open the `ProductCatalogAndroid/` folder (run the commands below from inside it). Android Studio creates `local.properties` with your SDK path; on the command line create it yourself:
   ```
   sdk.dir=/path/to/Android/sdk
   ```
3. Build and install the debug app on a running emulator or connected device:
   ```bash
   ./gradlew installDebug
   ```
   Or open the project in Android Studio and press **Run**.
4. Sign in with any user from DummyJSON's public demo user list at <https://dummyjson.com/users> (for example username `emilys`; the matching password is listed there). These are public test accounts; no credentials are stored in this repository.

### Debug APK

The APK is a build output and is **not committed**. Build it with:

```bash
./gradlew assembleDebug
```

It is written to `app/build/outputs/apk/debug/app-debug.apk` and can be installed with `adb install -r app/build/outputs/apk/debug/app-debug.apk`.

### Tests

```bash
./gradlew testDebugUnitTest          # JVM unit tests (no network, fake repositories)
./gradlew connectedDebugAndroidTest  # instrumented tests; needs a running emulator/device
```

Note: `connectedDebugAndroidTest` uninstalls the app afterwards, which also removes the stored login session.

## Features

- **Authentication** — `POST /auth/login`; access/refresh tokens encrypted with an AES-256/GCM key held in the Android Keystore and stored in app-private preferences. The session is restored on cold start; logout clears the tokens and returns to Login. A bearer-token interceptor adds `Authorization` to API requests.
- **Product listing** — Material 3 cards (thumbnail, title, category, price, shortened description), adaptive grid for wider screens, loading / empty / error-with-retry states, pull-to-refresh.
- **Pagination** — page size 10 using `limit`/`skip`; the next offset and "has more" come from the API's `skip`, `limit` and `total`. Duplicate page requests are prevented and duplicate product ids are never appended.
- **Category filtering** — horizontally scrolling chips from `GET /products/categories` plus *All Categories*; switching resets pagination and loads `GET /products/category/{slug}`.
- **Add / edit** — form with name, description, category dropdown and image. Only the name is required (validated as non-blank, max 100 characters); description, category and image are optional. Saving state and clear API error messages. `POST /products/add` and `PUT /products/{id}`. Tap a product card to edit it with its current values pre-filled.
- **Delete** — swipe a product row to the left. `DELETE /products/{id}`; the row shows *Deleting…* and is removed only after a successful response. On failure it stays and an error is shown. Repeated swipes on a row being deleted are ignored.
- **Image selection** — Android system Photo Picker (no storage permissions). Cancelling leaves the form unchanged. Images are shown locally and **never uploaded**.
- **Freehand annotation** — *Annotate* on the form opens an editor over the selected image: draw with a finger, **Undo** (last stroke), **Clear**, **Save**, **Cancel** (asks before discarding strokes; the original image is always kept). Saving renders the strokes into a real PNG at the image's resolution in the app's private `files/annotations/` directory and returns its `file://` URI to the form; it is then shown in the form and on the product card.
- **Pinch-to-zoom** — tap a product thumbnail (or the form's image preview) to open a full-screen viewer: two-finger pinch zoom (1×–5×), panning while zoomed (clamped to the image edges), double-tap to zoom in / reset, and a **Reset zoom** button. Gestures live on this separate screen, so list scrolling and swipe-to-delete are unaffected.

## Architecture

MVVM with a small manual DI container (`AppContainer`), one shared Retrofit/OkHttp client, repositories returning `ApiResult`, and ViewModels exposing `StateFlow` to stateless Compose screens.

```
app/src/main/java/com/productcatalog/android/
├── data/
│   ├── api/          ApiService (Retrofit), AuthInterceptor, NetworkModule
│   ├── image/        AnnotationExporter (renders strokes, writes PNG)
│   ├── local/        TokenManager, KeystoreTokenManager
│   ├── model/        API DTOs and app models (Product, ProductDraft, …)
│   └── repository/   AuthRepository, ProductRepository, BaseRepository
├── navigation/       AppNavHost, Destination
├── ui/
│   ├── auth/         Login screen + ViewModel
│   ├── products/     Listing, cards, swipe-to-delete, ProductViewModel
│   ├── productform/  Add/edit form + ViewModel + validator
│   ├── annotation/   Drawing editor, stroke model, AnnotationViewModel
│   ├── imageviewer/  Zoom viewer, ZoomMath (pure transform logic)
│   └── components/, theme/
└── utils/
```

Annotation strokes are stored in image-relative coordinates (0–1), and the drawing surface always has the image's exact aspect ratio, so strokes stay aligned on any screen size, after rotation, and in the exported file.

## DummyJSON limitations (important)

DummyJSON **simulates** writes:

- `POST /products/add`, `PUT /products/{id}` and `DELETE /products/{id}` return realistic responses but **nothing is stored on the server**. The app applies successful results to the current session only (they survive refresh, pagination and category changes, and are gone after logout or an app restart). The UI says "for this session" and never claims the server saved anything.
- Every add returns id `195`. The app gives session-created products unique local ids and marks them *Added this session*.
- The server does not know session-created products (`PUT`/`DELETE` return 404), so editing or deleting them is applied locally without an API call.
- Images (picked or annotated) are never sent to DummyJSON; it has no upload endpoint.

## Known limitations

- Session changes and annotated images are not persisted across app restarts or process death. Annotated PNG files remain in `files/annotations/` and are not cleaned up automatically.
- Products added in a session have a price of `$0.00` (the form has no price field).
- A server product edited into a different category is not shown when filtering by its *new* category (the server still lists it under the old one).
- A single stroke colour and width; annotation is limited to the selected image (no drawing on a blank canvas).
- In landscape the annotation drawing area is small on phones because of the toolbar height.
- The zoom level resets when the viewer is resized (e.g. on rotation).

## Testing status

All manual verification was performed on an **Android Emulator only** (`Medium_Phone_API_36.0`, Android 16 / API 36, phone form factor). **No physical device was used.**

Automated:

- 105 JVM unit tests (auth, interceptor, repositories, product list/pagination/categories, add/edit/delete, form validation, image-picker cancellation, annotation strokes/undo/clear/save/errors, zoom math).
- 6 instrumented tests on the emulator: the real annotation exporter writes a valid PNG with the strokes in private storage, fails cleanly for a missing image and never modifies the original; the real zoom viewer responds to injected two-finger pinch, caps zoom at 5×, pans while zoomed and resets.

Verified manually on the emulator: login, session restore, listing, pagination, category filter, pull-to-refresh, add (with picked image), edit, swipe-to-delete (success, offline failure, slow network *Deleting…* state, duplicate swipe ignored), Photo Picker select and cancel, annotation draw / undo / clear / cancel / save (preview in form and on card, file present in app storage), annotation screen rotation, double-tap zoom, panning, reset zoom, logout and login.

**Not fully tested:**

- Pinch-to-zoom with two fingers *in the running app*: `adb` cannot inject multi-touch on this non-rooted emulator, so the two-finger pinch was verified only by the instrumented Compose test of the viewer screen. Double-tap zoom, panning and reset were tested in the running app.
- Android versions below API 36 (including the Photo Picker fallback on older devices), tablets/foldables, dark theme, TalkBack, and process-death restoration.

## Next steps

- Persist session products and annotations locally (e.g. Room) and clean up unused annotation files.
- Price and stock fields in the form; colour/width choices and redo in the annotation editor.
- Optional camera capture as an additional image source.
- Token refresh using the stored refresh token, and UI tests for the full navigation flow.
- Test on physical devices and older API levels.
