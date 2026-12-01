import React, { useCallback, useRef, useState } from 'react';
import {
  ActivityIndicator,
  Alert,
  Linking,
  Pressable,
  StyleSheet,
  Text,
} from 'react-native';
import NativeCamera, {
  NativeCameraError,
  NativeCameraErrorCode,
} from '../native/NativeCamera';

interface Props {
  /** Called with the local file:// URI of the captured photo. */
  onPhotoCaptured: (photoUri: string) => void;
  label?: string;
}

/**
 * User-facing copy lives in JS so both platforms show identical wording.
 * Codes not listed fall back to the native message. E_NO_CAMERA_HARDWARE deliberately
 * uses the native message: only native code knows whether it runs on a simulator.
 */
const USER_MESSAGES: Partial<Record<NativeCameraErrorCode, string>> = {
  E_PERMISSION_DENIED:
    'Camera permission is needed to capture a photo. Please allow access and try again.',
  E_PERMISSION_BLOCKED:
    'Camera access is turned off for this app. You can enable it in Settings.',
  E_NO_CAMERA_APP: 'No camera app is available on this device.',
  E_IN_PROGRESS: 'The camera is already open.',
  E_MODULE_UNAVAILABLE:
    'The camera feature is not available in this build of the app.',
};

function showCaptureError(error: unknown) {
  if (!(error instanceof NativeCameraError)) {
    Alert.alert('Camera', 'Something went wrong while capturing the photo.');
    return;
  }
  if (error.code === 'E_CANCELLED') {
    return; // The user backed out on purpose — nothing to report.
  }
  const message = USER_MESSAGES[error.code] ?? error.message;

  if (error.code === 'E_PERMISSION_BLOCKED') {
    Alert.alert('Camera access needed', message, [
      { text: 'Not now', style: 'cancel' },
      { text: 'Open Settings', onPress: () => Linking.openSettings() },
    ]);
    return;
  }
  Alert.alert(
    error.code === 'E_NO_CAMERA_HARDWARE' ? 'Camera unavailable' : 'Camera',
    message,
  );
}

export function CameraButton({
  onPhotoCaptured,
  label = 'Capture Photo',
}: Props) {
  const [loading, setLoading] = useState(false);
  // Synchronous guard against double taps before the re-render disables the button.
  const inFlight = useRef(false);

  const handlePress = useCallback(async () => {
    if (inFlight.current) {
      return;
    }
    inFlight.current = true;
    setLoading(true);
    try {
      const photoUri = await NativeCamera.capturePhoto();
      onPhotoCaptured(photoUri);
    } catch (error) {
      showCaptureError(error);
    } finally {
      inFlight.current = false;
      setLoading(false);
    }
  }, [onPhotoCaptured]);

  return (
    <Pressable
      testID="capture-photo-button"
      accessibilityRole="button"
      accessibilityLabel={label}
      accessibilityState={{ disabled: loading, busy: loading }}
      disabled={loading}
      onPress={handlePress}
      style={({ pressed }) => [
        styles.button,
        (pressed || loading) && styles.buttonDimmed,
      ]}
    >
      {loading ? (
        <ActivityIndicator color="#fff" accessibilityLabel="Opening camera" />
      ) : (
        <Text style={styles.label}>{label}</Text>
      )}
    </Pressable>
  );
}

const styles = StyleSheet.create({
  button: {
    backgroundColor: '#1f6feb',
    paddingVertical: 14,
    borderRadius: 10,
    alignItems: 'center',
    justifyContent: 'center',
    minHeight: 48,
  },
  buttonDimmed: { opacity: 0.7 },
  label: { color: '#fff', fontSize: 16, fontWeight: '600' },
});

export default CameraButton;
