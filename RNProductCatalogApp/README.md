# ProductCatalogApp

React Native practical assessment (Task 3): a DummyJSON product screen backed by a typed API layer, plus a **custom native camera module written from scratch in Kotlin (Android) and Swift (iOS)**. No third-party camera or image-picker libraries are used.

| | |
|---|---|
| React Native | 0.88.1 (New Architecture, bridgeless, Hermes) |
| Language | TypeScript (JS), Kotlin (Android), Swift + Objective-C extern bridge (iOS) |
| Runtime deps | `react`, `react-native`, `react-native-safe-area-context` |
| API | <https://dummyjson.com> — `POST /auth/login`, `GET /products/{id}` |

---

## 1. Requirements

| Tool | Version used | Notes |
|---|---|---|
| Node.js | **22.13+ or 24.3+** (LTS recommended) | RN 0.88 rejects odd-numbered Node (e.g. 25.x). On Node 25 add `--ignore-engines` to `yarn install` — it works, but switch to an LTS version if you can. |
| Yarn | 1.22 | Intended package manager; `yarn.lock` is the lockfile used. A `package-lock.json` is also present but isn't required. Use one package manager (Yarn). The install and the `yarn test` / `lint` / `android` / `ios` runs in section 5 used Yarn. |
| JDK | 17 | |
| Android SDK | compileSdk 37, minSdk 24 | `ANDROID_HOME` must be set. |
| Xcode | Tested with 27.2 only | macOS only. Older Xcode versions weren't tested. |
| Ruby / Bundler / CocoaPods | CocoaPods 1.15+ | Installed via `bundle install` (Gemfile). |

## 2. Setup

```sh
git clone <repo> && cd <repo-folder>/RNProductCatalogApp   # the app lives in RNProductCatalogApp/
yarn install                 # Node 25.x: yarn install --ignore-engines

# iOS only
bundle install
cd ios && bundle exec pod install && cd ..
```

## 3. Run

Start Metro in one terminal and keep it running:

```sh
yarn start
```

### Android

```sh
yarn android                 # builds, installs on the running emulator/device, launches
```

Build an APK without a device:

```sh
cd android
./gradlew assembleDebug      # → android/app/build/outputs/apk/debug/app-debug.apk
```

Any emulator with a camera works (the default AVD "virtual scene" camera is fine).

### iOS

```sh
yarn ios                                         # default simulator
yarn ios --simulator "iPhone 18 Pro Max"         # specific simulator (the one tested)
```

Or open `ios/ProductCatalogApp.xcworkspace` (not the `.xcodeproj`) in Xcode and press Run.

* **Simulator camera:** photo capture needs a **physical iPhone**. The Xcode 27.2 simulators tested here report `isSourceTypeAvailable(.camera) == true` but expose **no capture device** (`AVCaptureDevice.default(for: .video) == nil`), so the shutter can't produce a photo. The module checks both at runtime and, on such a simulator, shows *"Camera unavailable — Camera hardware is not available in this iOS Simulator. Test photo capture on a physical iPhone."* (`E_NO_CAMERA_HARDWARE`) instead of opening a camera that can't capture.
* **Physical iPhone:** set a Development Team under *Signing & Capabilities* for the `ProductCatalogApp` target.

### Checks

```sh
yarn test          # Jest: API client, API modules, NativeCamera wrapper
yarn lint          # ESLint
npx tsc --noEmit   # TypeScript
```

---

## 4. Architecture

```
App.tsx
└── src/screens/ProductScreen.tsx      UI state: loading / error+retry / success, pull-to-refresh
    ├── src/components/ProductCard.tsx     title, price, description, thumbnail (with fallback)
    └── src/components/CameraButton.tsx    spinner while capturing, user-facing error messages
            │
            ▼
src/native/NativeCamera.ts             typed JS wrapper — identical API on both platforms
            │  NativeModules.NativeCameraModule.capturePhoto()
            ├──────────────────────────────────────────────┐
            ▼                                              ▼
android/.../camera/NativeCameraModule.kt      ios/ProductCatalogApp/NativeCameraModule.swift
android/.../camera/NativeCameraPackage.kt     ios/ProductCatalogApp/NativeCameraModule.m (RCT_EXTERN_MODULE)
(registered in MainApplication.kt)

src/api/apiClient.ts   shared fetch client (base URL, headers, token, timeout, abort, validation)
src/api/authApi.ts     login()            POST /auth/login
src/api/productApi.ts  getProductById()   GET  /products/{id}
src/types/index.ts     LoginRequest, LoginResponse, Product, ApiError
```

### API layer

* **One client** (`request<T>(path, validator, options)`) owns the base URL, JSON headers, optional `Authorization: Bearer`, a 15 s timeout and caller cancellation (`AbortSignal`). The timeout and cancellation cover the whole exchange, including reading the body.
* **Every failure is an `ApiError`** with a `kind`: `network`, `timeout`, `http` (with `status` and the server's `message` when present), `invalid_response`, `validation`, `cancelled`.
* **Responses are validated at runtime** by small type guards in each API module, so a malformed payload becomes `invalid_response` instead of crashing a component.
* **UI components never call `fetch`.** `ProductScreen` calls `getProductById`, ignores `cancelled` on unmount, and shows a retry state for everything else.

### Native camera module

| | Android (Kotlin) | iOS (Swift) |
|---|---|---|
| Camera UI | System camera app via `MediaStore.ACTION_IMAGE_CAPTURE` | `UIImagePickerController`, `sourceType = .camera` |
| Full resolution | `EXTRA_OUTPUT` → `FileProvider` URI (avoids the thumbnail-only result) | `.originalImage`, JPEG q=0.9 |
| Saved to | `context.filesDir/photos/IMG_<ts>_*.jpg` (app-private, no storage permission) | `Documents/photos/IMG_<ts>_*.jpg` |
| Native result | absolute path | `file://` URI |
| Permission | Runtime `CAMERA` via `PermissionAwareActivity`; *denied* vs *permanently denied* distinguished | `AVCaptureDevice` authorization; `.denied` / `.restricted` → blocked |
| Registration | `NativeCameraPackage` added in `MainApplication.kt` | `RCT_EXTERN_MODULE` in `NativeCameraModule.m` |

The modules are classic bridge modules (`ReactContextBaseJavaModule` / `RCT_EXTERN_MODULE`). Under RN 0.88's New Architecture they're served through the **TurboModule interop layer** (`useTurboModuleInterop = true` by default), so `NativeModules.NativeCameraModule` works in bridgeless mode on both platforms.

**JS contract (`src/native/NativeCamera.ts`):**

```ts
import NativeCamera from './src/native/NativeCamera';

const photoUri = await NativeCamera.capturePhoto(); // always a file:// URI
<Image source={{ uri: photoUri }} />
```

The wrapper normalizes Android's absolute path to a `file://` URI, validates the native result, and converts every rejection into a `NativeCameraError` with one of these codes, shared by Kotlin, Swift and TS:

| Code | Meaning |
|---|---|
| `E_CANCELLED` | User backed out of the camera. The UI ignores it silently. |
| `E_PERMISSION_DENIED` | User declined the permission prompt. |
| `E_PERMISSION_BLOCKED` | Permission permanently denied or restricted. The UI offers **Open Settings**. |
| `E_NO_CAMERA_HARDWARE` / `E_NO_CAMERA_APP` | Device has no camera / no camera app. |
| `E_IN_PROGRESS` | A capture is already running. |
| `E_FILE_CREATION_FAILED` / `E_CAPTURE_FAILED` | I/O failure / camera returned nothing. |
| `E_ACTIVITY_UNAVAILABLE` | No foreground Activity / view controller to present from. |
| `E_MODULE_UNAVAILABLE` | JS-only: the native module isn't linked into this binary. |

### Permissions

**`android/app/src/main/AndroidManifest.xml`**

```xml
<uses-permission android:name="android.permission.INTERNET" />
<uses-permission android:name="android.permission.CAMERA" />
<uses-feature android:name="android.hardware.camera.any" android:required="false" />
<queries>  <!-- Android 11+ package visibility: detect a camera app -->
  <intent><action android:name="android.media.action.IMAGE_CAPTURE" /></intent>
</queries>
<!-- inside <application>: FileProvider ${applicationId}.camera.fileprovider → res/xml/camera_file_paths.xml -->
```

**`ios/ProductCatalogApp/Info.plist`**

```xml
<key>NSCameraUsageDescription</key>
<string>ProductCatalogApp uses the camera to take product photos.</string>
```

---

## 5. Verification record

All results below come from actually running the project on 2026-11-29. Anything not listed was **not** tested.

| Check | Result |
|---|---|
| `npx tsc --noEmit` | ✅ no errors |
| `yarn lint` | ✅ clean |
| `yarn test` | ✅ 20 tests, 3 suites |
| Live DummyJSON smoke test (Node) | ✅ `login(emilys/emilyspass)` returns a token. ✅ `GET /products/1` returns *Essence Mascara Lash Princess*, $9.99. ✅ Bad password → `http 400`, unknown id → `http 404`, id `-1` → `validation` |
| `cd android && ./gradlew assembleDebug` | ✅ BUILD SUCCESSFUL |
| `yarn android` (emulator, API 36) | ✅ BUILD SUCCESSFUL, installed and launched; cold start loads the product |
| Android end-to-end, driven through the real UI with adb | ✅ product renders from the API · ✅ spinner while capturing · ✅ deny → permission message · ✅ deny twice → *Open Settings* prompt · ✅ cancel → no alert, no crash · ✅ capture → full-res JPEG (1440×1920) in `files/photos/`, displayed by `<Image>`, button becomes *Retake Photo* · ✅ camera app disabled → `E_NO_CAMERA_APP` message |
| iOS simulator build (`xcodebuild`, iPhone 18 Pro Max) | ✅ BUILD SUCCEEDED |
| `bundle exec pod install` + `yarn ios --simulator "iPhone 18 Pro Max"` | ✅ pods installed, "Successfully built the app", launched; cold start loads the product and shows *Capture Photo* |
| iOS **earlier build** (before the availability fix in prompt 7), Swift module called from the running JS runtime | ✅ `NativeCameraModule.capturePhoto` registered · ✅ `.denied` → `E_PERMISSION_BLOCKED` · ✅ `.notDetermined` → system prompt showing the `NSCameraUsageDescription` text · ✅ authorized → `UIImagePickerController` camera UI presented · ✅ second call → `E_IN_PROGRESS` |
| iOS simulator, driven by a throwaway XCUITest harness (real taps; not part of the project) | ✅ Before the fix, reproduced *"camera does not capture"*: camera UI opened, but the shutter (`PhotoCapture`) never produced a photo, because the simulator has no `AVCaptureDevice`. ✅ ✕ Cancel from the camera → promise settles, spinner stops, no alert, no crash. ✅ After the fix, on **iPhone 18 Pro Max and iPhone Duo**: *Camera unavailable* alert, camera not presented, button re-enabled, no spinner. |
| iOS **final build**, simulator hardware check | ✅ `capturePhoto` rejects with `E_NO_CAMERA_HARDWARE` (no `AVCaptureDevice`) → *Camera unavailable* alert, as in the row above. |
| iOS **final build**: permission prompt, permission denial (`E_PERMISSION_DENIED` / `E_PERMISSION_BLOCKED`), camera UI presentation, `E_IN_PROGRESS` | ⚠️ **Not verified on the final build.** The hardware check runs before the permission check, so these paths can't be reached on the simulators. The results above for these paths come from the earlier build. Needs a physical iPhone. |
| iOS shutter → saved file in `Documents/photos` → `<Image>` | ⚠️ **Not tested.** Impossible on the available simulators (no capture device). Needs a physical iPhone. No physical iPhone testing was done. |

**Audit re-run (2026-11-29, after the final review):** clean Android build (`./gradlew clean` + `yarn android`), APK inspected (module class, CAMERA permission, FileProvider and `<queries>` present), then the full Android camera flow was repeated through the UI. Permission was granted via the Settings app, not adb. Deny, deny twice (Open Settings), cancel (no file left), and capture (1440×1920 EXIF JPEG, rendered) all passed. On iOS the build as it was at that time (before the later availability fix) was re-checked: module registered, `.denied` → `E_PERMISSION_BLOCKED`, authorized → camera UI presented. These iOS results do **not** apply to the final build. On the simulators, the final build stops at the hardware check with `E_NO_CAMERA_HARDWARE`.

The `yarn android` / `yarn ios` rows were run **after** the final-review fixes and the dependency cleanup. The camera flows above were exercised before the final review. The final review (prompt 5) didn't change any native or camera code, only `apiClient.ts`, `package.json` and the tests. The later iOS simulator fix (prompt 7) **did** change the iOS native module (`NativeCameraModule.swift`). Only the iOS rows marked *final build* reflect the code after that fix.

---

## 6. Known limitations

* **Android process death while the camera is open.** If Android kills the app in the background, the pending JS promise is lost and the photo file may be left behind. Handling it means persisting the pending path and recovering it on relaunch, which is out of scope here.
* **"Permanently denied" on Android is a heuristic.** Android has no API for it. The module combines `shouldShowRequestPermissionRationale` with a "has asked before" flag in SharedPreferences, so clearing app data resets that flag.
* **Photos are never cleaned up.** Each capture or retake adds a file to app storage. A real app would delete replaced photos or keep a bounded cache.
* **iOS file URIs aren't stable across reinstalls.** The app container path changes, so persist relative file names, not absolute URIs. The app doesn't persist them today.
* **Legacy bridge modules, not Codegen TurboModules.** They work through the interop layer, but the JS spec (`NativeCameraModuleSpec`) is kept in sync with the native code by hand. Migrating to a Codegen spec would give compile-time checking.
* **`UIImagePickerController`** is the simplest system camera UI and meets the brief. A custom camera UI would need AVFoundation.
* **Login isn't wired into the UI.** `login()` is implemented, typed, unit-tested and verified against DummyJSON, and `getProductById` accepts a `token`. A login screen is a Task 1 feature and was deliberately left out.
* **Fixed product.** `ProductScreen` loads product `1` (configurable via the `productId` prop). There's no navigation or list.
* **Dev-only banners.** In debug builds, *Fast Refresh disconnected* or *Open debugger to view warnings* can appear after returning from the camera, because the app's Metro websocket drops while it's in the background. They don't appear in release builds.
* **Template leftovers left untouched:** an empty `NSLocationWhenInUseUsageDescription` in `Info.plist` (location isn't used), and a deprecation warning in the template's `MainActivity.kt`.

---

## 7. AI prompt log

The full AI prompt log is in **[`AI_PROMPT_LOG.md`](AI_PROMPT_LOG.md)**. It covers:

* the AI tool used (Claude Code, Claude Opus 5.5) and the seven prompts, paraphrased and listed in order with their outcomes;
* two genuine incorrect AI suggestions, how each was identified and how it was corrected:
  1. the API client's timeout and cancellation didn't cover reading the response body (fixed, with 3 regression tests in `__tests__/apiClient.test.ts`);
  2. the iOS module treated `isSourceTypeAvailable(.camera)` as enough, though the simulators expose no `AVCaptureDevice` (fixed with an `AVCaptureDevice.default(for: .video) != nil` check that rejects with `E_NO_CAMERA_HARDWARE`);
* smaller AI slips caught during development.
