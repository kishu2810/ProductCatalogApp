import { NativeModules, Platform } from 'react-native';

/**
 * Reusable, platform-agnostic wrapper around the custom `NativeCameraModule`:
 *  - Android: android/app/src/main/java/com/productcatalogapp/camera/NativeCameraModule.kt
 *  - iOS:     ios/ProductCatalogApp/NativeCameraModule.swift (+ NativeCameraModule.m bridge)
 *
 * Both open the system camera UI and save a JPEG in app-private storage.
 * The native layers differ slightly (Android resolves an absolute path, iOS a file:// URI);
 * this wrapper hides that so JS sees one identical API on both platforms:
 *
 *   const photoUri = await NativeCamera.capturePhoto();
 *   <Image source={{ uri: photoUri }} />
 */

/** Error codes rejected by the native side. Keep in sync with Kotlin/Swift. */
export type NativeCameraErrorCode =
  | 'E_ACTIVITY_UNAVAILABLE'
  | 'E_IN_PROGRESS'
  | 'E_NO_CAMERA_HARDWARE'
  | 'E_NO_CAMERA_APP'
  | 'E_PERMISSION_DENIED'
  | 'E_PERMISSION_BLOCKED'
  | 'E_CANCELLED'
  | 'E_FILE_CREATION_FAILED'
  | 'E_CAPTURE_FAILED'
  | 'E_MODULE_UNAVAILABLE';

const NATIVE_ERROR_CODES: ReadonlySet<string> = new Set<NativeCameraErrorCode>([
  'E_ACTIVITY_UNAVAILABLE',
  'E_IN_PROGRESS',
  'E_NO_CAMERA_HARDWARE',
  'E_NO_CAMERA_APP',
  'E_PERMISSION_DENIED',
  'E_PERMISSION_BLOCKED',
  'E_CANCELLED',
  'E_FILE_CREATION_FAILED',
  'E_CAPTURE_FAILED',
]);

export class NativeCameraError extends Error {
  readonly code: NativeCameraErrorCode;

  constructor(code: NativeCameraErrorCode, message: string) {
    super(message);
    this.name = 'NativeCameraError';
    this.code = code;
  }
}

/** Shape of the raw native module as exposed through NativeModules. */
interface NativeCameraModuleSpec {
  /** Android: absolute file path. iOS: file:// URI. */
  capturePhoto(): Promise<string>;
}

/** Public JS API — identical on Android and iOS. */
export interface NativeCameraApi {
  /**
   * Opens the system camera and resolves with the local `file://` URI of the saved photo,
   * usable directly as an `<Image>` source.
   * Rejects with a {@link NativeCameraError}; `code === 'E_CANCELLED'` when the user backs out.
   */
  capturePhoto(): Promise<string>;
  /** True when the native module is linked into the current binary. */
  isAvailable(): boolean;
}

const getNativeModule = (): NativeCameraModuleSpec | undefined =>
  NativeModules.NativeCameraModule;

/** Converts an absolute file path into a file:// URI; URIs pass through unchanged. */
export const toFileUri = (pathOrUri: string): string =>
  pathOrUri.startsWith('file://') ? pathOrUri : `file://${pathOrUri}`;

function toNativeCameraError(error: unknown): NativeCameraError {
  const { code, message } = (error ?? {}) as {
    code?: unknown;
    message?: unknown;
  };
  return new NativeCameraError(
    typeof code === 'string' && NATIVE_ERROR_CODES.has(code)
      ? (code as NativeCameraErrorCode)
      : 'E_CAPTURE_FAILED',
    typeof message === 'string' && message
      ? message
      : 'Unable to capture a photo.',
  );
}

async function capturePhoto(): Promise<string> {
  const nativeModule = getNativeModule();
  if (!nativeModule) {
    throw new NativeCameraError(
      'E_MODULE_UNAVAILABLE',
      `NativeCameraModule is not linked on ${Platform.OS}. Rebuild the native app.`,
    );
  }

  let result: unknown;
  try {
    result = await nativeModule.capturePhoto();
  } catch (error) {
    throw toNativeCameraError(error);
  }

  if (typeof result !== 'string' || result.length === 0) {
    throw new NativeCameraError(
      'E_CAPTURE_FAILED',
      'The camera returned an invalid file location.',
    );
  }
  return toFileUri(result);
}

export const NativeCamera: NativeCameraApi = {
  capturePhoto,
  isAvailable: () => getNativeModule() != null,
};

export default NativeCamera;
