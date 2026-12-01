import { NativeModules } from 'react-native';
import NativeCamera, { NativeCameraError } from '../src/native/NativeCamera';

const setNativeModule = (capturePhoto?: jest.Mock) => {
  NativeModules.NativeCameraModule = capturePhoto
    ? { capturePhoto }
    : undefined;
};

afterEach(() => setNativeModule(undefined));

describe('NativeCamera.capturePhoto', () => {
  it('normalizes the Android absolute path to a file:// URI', async () => {
    setNativeModule(
      jest.fn().mockResolvedValue('/data/user/0/app/files/photos/IMG_1.jpg'),
    );
    await expect(NativeCamera.capturePhoto()).resolves.toBe(
      'file:///data/user/0/app/files/photos/IMG_1.jpg',
    );
  });

  it('passes the iOS file:// URI through unchanged', async () => {
    const uri = 'file:///var/mobile/Containers/Data/Documents/photos/IMG_1.jpg';
    setNativeModule(jest.fn().mockResolvedValue(uri));
    await expect(NativeCamera.capturePhoto()).resolves.toBe(uri);
  });

  it.each([
    'E_CANCELLED',
    'E_PERMISSION_DENIED',
    'E_PERMISSION_BLOCKED',
    'E_NO_CAMERA_APP',
  ])('maps native rejection %s to a typed NativeCameraError', async code => {
    setNativeModule(
      jest
        .fn()
        .mockRejectedValue(Object.assign(new Error('native msg'), { code })),
    );
    const error = await NativeCamera.capturePhoto().catch(e => e);
    expect(error).toBeInstanceOf(NativeCameraError);
    expect(error).toMatchObject({ code, message: 'native msg' });
  });

  it('maps unknown native error codes to E_CAPTURE_FAILED', async () => {
    setNativeModule(
      jest.fn().mockRejectedValue({ code: 'SOMETHING_ELSE', message: '' }),
    );
    await expect(NativeCamera.capturePhoto()).rejects.toMatchObject({
      code: 'E_CAPTURE_FAILED',
      message: 'Unable to capture a photo.',
    });
  });

  it('rejects an empty or non-string native result', async () => {
    setNativeModule(jest.fn().mockResolvedValue(null));
    await expect(NativeCamera.capturePhoto()).rejects.toMatchObject({
      code: 'E_CAPTURE_FAILED',
    });
  });

  it('reports a missing native module instead of crashing', async () => {
    expect(NativeCamera.isAvailable()).toBe(false);
    await expect(NativeCamera.capturePhoto()).rejects.toMatchObject({
      code: 'E_MODULE_UNAVAILABLE',
    });
  });
});
