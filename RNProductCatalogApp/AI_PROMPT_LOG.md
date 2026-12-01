# AI Prompt Log — ProductCatalogApp (React Native, Task 3)

## AI tools used

- **Claude Code** (Anthropic CLI agent, model Claude Opus 5.5): used throughout for code generation, review, documentation and driving the verification runs.

Verification tooling the AI drove (not AI tools themselves): `adb` against the Android emulator (real UI taps), Metro's debugger protocol (calling the native module from the live JS runtime), and a throwaway XCUITest harness on the iOS Simulator (not part of the project).

## Important prompts

The prompts below are listed in order. They are **paraphrased summaries**, not verbatim text.

| # | Prompt (summary) | Outcome |
|---|---|---|
| 1 | *Build Task 3:* RN CLI + TypeScript project with `src/api`, `components`, `screens`, `native`, `types`; centralized fetch client with the DummyJSON base URL; `POST /auth/login` and `GET /products/{id}` with typed request/response; error, loading and invalid-response handling; a simple `ProductScreen`. No third-party camera libraries and no fake camera code. Inspect the environment first and explain the architecture. | Inspected the toolchain (Node 25, JDK 17, Xcode, CocoaPods, Android SDK); the folder was empty, so initialized RN 0.88.1. Built the API layer, types, `ProductScreen`, `ProductCard` and a first camera module; smoke-tested the API against live DummyJSON. |
| 2 | *Android Kotlin module:* `NativeCameraModule.capturePhoto(): Promise<string>` using `ACTION_IMAGE_CAPTURE`, runtime permission with denied and permanently denied errors, full resolution, saved locally, absolute path returned, cancellation, missing-camera-app and failure handling, correct registration. | Rewrote the Kotlin module (permission flow, FileProvider, `filesDir/photos`), added the `CAMERA` permission. Verified on an emulator through the UI (deny, block, settings, cancel, capture, no camera app). |
| 3 | *iOS Swift module:* same JS API, `UIImagePickerController(.camera)`, permission request and denial, cancellation, save to Documents, return a file URI, meaningful rejections, ObjC extern bridge, `NSCameraUsageDescription`. | Finished the Swift module (file URI, `.restricted` handling, JPEG encoding off the main thread), `.m` bridge, plist key. Built for the simulator and called the module from the live JS runtime over Metro's debugger protocol. |
| 4 | *UI integration:* reusable `NativeCamera.ts`, typed `capturePhoto()`, a Capture Photo button with a loading indicator, display via `<Image>`, clear permission messages, cancellation without crashing, identical API on both platforms; verify the full JS-to-native flow. | Added the typed `NativeCamera` API and URI normalization, one set of JS error messages for both platforms, a double-tap guard and an image error fallback; added 9 wrapper unit tests. Verified the full flow on the Android emulator through real taps. |
| 5 | *Final technical review* against the 10 requirements, fix what can be reproduced, write the README and this log, and don't claim builds that weren't run. | Found and fixed the API-client body-handling bug below (3 regression tests), removed 3 unused dependencies, re-ran the documented build commands and wrote the README. |
| 6 | *Audit* all 12 requirements as PASS / FAIL / NOT TESTED against real code and runs. | Clean Android rebuild + full UI flow re-run, APK inspected, iOS re-checked on the build as it was then (before prompt 7); README corrected (Xcode version claim). |
| 7 | *Fix the iOS camera in the Simulator* ("Take Photo doesn't capture"): check availability at runtime, reject with a clear message, never leave the spinner running; test in the Simulator. | Reproduced with an XCUITest harness, found the missing capture device, added the `AVCaptureDevice` runtime check and a simulator-aware message. On the final build the simulators (iPhone 18 Pro Max, iPhone Duo) now reject with `E_NO_CAMERA_HARDWARE` and show *Camera unavailable*. |

## Incorrect AI suggestions that were caught and corrected

### 1. API client: timeout and cancellation stopped before the body was read (prompt 1, found in prompt 5)

**What the AI wrote:** the first `apiClient.ts` cleared the request timeout and detached the caller's `AbortSignal` in the `finally` right after `fetch()` resolved, which happens as soon as the **response headers** arrive. It then read and `JSON.parse`d the body **before** checking `response.ok`.

The snippet below is **reconstructed** from the review notes to show the shape of the original code. The project has no Git history, so it can't be checked against the exact original source.

```ts
try { response = await fetch(url, { signal }); }
catch { /* map to ApiError */ }
finally { clearTimeout(timeoutId); signal?.removeEventListener('abort', onAbort); }

const data = await parseJson(response);     // body read outside the try, with no timeout
if (!response.ok) throw new ApiError('http', ...);
```

It looked correct and passed the original unit tests and the live API smoke test. But it had three defects:

1. **A stalled body hung forever.** Once headers arrived, the 15 s timeout no longer applied, so a slow or stalled body would leave the screen loading indefinitely.
2. **Body-read failures escaped untyped.** A connection drop mid-body threw a raw `TypeError` instead of an `ApiError`, so the UI showed "Something went wrong." instead of the network message.
3. **HTTP errors were misreported.** A non-JSON error body (for example a proxy's HTML `502 Bad Gateway`) became *"response could not be read"* (`invalid_response`) instead of `http 502`, because the JSON parse failed before the status was checked.

**How it was caught:** during the final review, by reading the client line by line and asking "which failures can still happen after `fetch` resolves?", then writing three failing tests that reproduced each defect (`__tests__/apiClient.test.ts`).

**Fix:** the body read now happens inside the same `try`/`finally` as `fetch`, so the timeout and abort signal cover the whole exchange and all transport failures go through one mapping. Parsing is lenient (`NOT_JSON` sentinel), and `response.ok` is checked before deciding whether malformed JSON is an error. All three tests now pass alongside the original suite.

### 2. iOS: `isSourceTypeAvailable(.camera)` treated as proof a photo could be captured (prompt 3, found in prompt 7)

**What the AI assumed:** the Swift module treated `UIImagePickerController.isSourceTypeAvailable(.camera)` as proof that a photo could be captured. On the Xcode 27.2 simulators it returns `true` while no `AVCaptureDevice` exists, so the app opened a camera whose shutter did nothing.

**Why it wasn't caught earlier:** earlier checks had only confirmed that the camera UI *appeared*, which looked like success.

**How it was caught:** by driving the real shutter with an XCUITest harness and probing AVFoundation.

**Fix:** the module now also requires `AVCaptureDevice.default(for: .video) != nil` and otherwise rejects with `E_NO_CAMERA_HARDWARE`. This check runs before the permission check, so on the simulators the permission flow and camera UI are no longer reached. Actual photo capture on iOS has **not** been tested; it needs a physical iPhone.

### Smaller AI slips caught along the way

- `react-native init --directory .` failed on the existing empty folder; the project was generated elsewhere and copied in.
- New Xcode file references were first added with a path relative to the wrong folder; caught by checking every reference resolves on disk before building.
- A unit test used Node's `global` (not declared in RN's TS config), which broke `tsc`; changed to `globalThis`.
