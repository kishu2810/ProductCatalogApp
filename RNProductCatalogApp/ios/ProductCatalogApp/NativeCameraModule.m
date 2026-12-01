#import <React/RCTBridgeModule.h>

// Exposes the Swift `NativeCameraModule` class (NativeCameraModule.swift) to React Native.
@interface RCT_EXTERN_MODULE(NativeCameraModule, NSObject)

RCT_EXTERN_METHOD(capturePhoto:(RCTPromiseResolveBlock)resolve
                  rejecter:(RCTPromiseRejectBlock)reject)

@end
