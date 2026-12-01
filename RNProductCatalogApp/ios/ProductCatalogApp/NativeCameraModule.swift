import AVFoundation
import Foundation
import React
import UIKit

/// iOS counterpart of `NativeCameraModule.kt`.
///
/// JS: `NativeModules.NativeCameraModule.capturePhoto(): Promise<string>`
/// Presents the system camera (`UIImagePickerController`, source `.camera`), saves the photo
/// as a JPEG in `Documents/photos/`, and resolves with its local `file://` URI.
///
/// Registered with React Native by the Objective-C extern bridge in `NativeCameraModule.m`.
/// Error codes must stay in sync with `src/native/NativeCamera.ts`.
@objc(NativeCameraModule)
final class NativeCameraModule: NSObject {
  private enum ErrorCode {
    static let noPresenter = "E_ACTIVITY_UNAVAILABLE"
    static let noCamera = "E_NO_CAMERA_HARDWARE"
    static let permissionDenied = "E_PERMISSION_DENIED"
    static let permissionBlocked = "E_PERMISSION_BLOCKED"
    static let cancelled = "E_CANCELLED"
    static let fileCreationFailed = "E_FILE_CREATION_FAILED"
    static let inProgress = "E_IN_PROGRESS"
    static let captureFailed = "E_CAPTURE_FAILED"
  }

  private static let jpegQuality: CGFloat = 0.9
  private static let photoDirectory = "photos"

  /// Pending promise. Only read/written on the main queue.
  private var resolve: RCTPromiseResolveBlock?
  private var reject: RCTPromiseRejectBlock?

  /// Serial queue for JPEG encoding + disk I/O so full-resolution photos don't block the UI.
  private let ioQueue = DispatchQueue(label: "com.productcatalogapp.nativecamera.io", qos: .userInitiated)

  /// The module does not touch UIKit during init, so it can be created off the main thread.
  @objc static func requiresMainQueueSetup() -> Bool { false }

  // MARK: - JS API

  @objc(capturePhoto:rejecter:)
  func capturePhoto(
    _ resolve: @escaping RCTPromiseResolveBlock,
    rejecter reject: @escaping RCTPromiseRejectBlock
  ) {
    // React Native calls this on the module's method queue; UIKit work must be on main.
    DispatchQueue.main.async { [weak self] in
      guard let self else { return }

      guard self.resolve == nil else {
        reject(ErrorCode.inProgress, "A photo capture is already in progress.", nil)
        return
      }
      guard Self.isCameraCaptureAvailable() else {
        reject(ErrorCode.noCamera, Self.cameraUnavailableMessage, nil)
        return
      }

      self.resolve = resolve
      self.reject = reject
      self.ensureCameraPermission { [weak self] in self?.presentPicker() }
    }
  }

  // MARK: - Availability

  /// Runtime check that a photo can really be captured.
  ///
  /// `isSourceTypeAvailable(.camera)` alone is not enough: some iOS Simulator versions report
  /// `true` and present the camera UI while exposing no capture device, so the shutter can
  /// never produce a photo and the delegate is never called. Requiring an actual
  /// `AVCaptureDevice` (no permission needed to query) rules that out. On a real iPhone both
  /// checks pass.
  private static func isCameraCaptureAvailable() -> Bool {
    UIImagePickerController.isSourceTypeAvailable(.camera)
      && AVCaptureDevice.default(for: .video) != nil
  }

  /// Wording only — the availability decision above is made at runtime on every platform.
  private static var cameraUnavailableMessage: String {
    #if targetEnvironment(simulator)
      return "Camera hardware is not available in this iOS Simulator. Test photo capture on a physical iPhone."
    #else
      return "This device does not have a camera."
    #endif
  }

  // MARK: - Permission

  private func ensureCameraPermission(onGranted: @escaping () -> Void) {
    switch AVCaptureDevice.authorizationStatus(for: .video) {
    case .authorized:
      onGranted()

    case .notDetermined:
      // Shows the system prompt using NSCameraUsageDescription from Info.plist.
      AVCaptureDevice.requestAccess(for: .video) { [weak self] granted in
        DispatchQueue.main.async {
          if granted {
            onGranted()
          } else {
            self?.finish(rejectWith: ErrorCode.permissionDenied, "Camera permission was denied.")
          }
        }
      }

    case .denied:
      // iOS never shows the prompt again after a denial; only Settings can change it.
      finish(
        rejectWith: ErrorCode.permissionBlocked,
        "Camera access is turned off. Enable it in Settings > ProductCatalogApp > Camera.")

    case .restricted:
      finish(
        rejectWith: ErrorCode.permissionBlocked,
        "Camera access is restricted on this device (Screen Time or device management).")

    @unknown default:
      finish(rejectWith: ErrorCode.permissionDenied, "Camera permission is unavailable.")
    }
  }

  // MARK: - Presentation

  private func presentPicker() {
    guard let presenter = RCTPresentedViewController() else {
      finish(rejectWith: ErrorCode.noPresenter, "No view controller is available to present the camera.")
      return
    }
    let picker = UIImagePickerController()
    picker.sourceType = .camera
    picker.mediaTypes = ["public.image"]
    picker.cameraCaptureMode = .photo
    picker.allowsEditing = false
    picker.delegate = self
    presenter.present(picker, animated: true)
  }

  // MARK: - Saving

  /// Encodes and writes the photo to `Documents/photos/` and returns its file URL.
  /// `jpegData` keeps the original pixel size and records orientation in EXIF.
  private static func save(_ image: UIImage) throws -> URL {
    guard let data = image.jpegData(compressionQuality: jpegQuality) else {
      throw NSError(
        domain: "NativeCameraModule", code: 1,
        userInfo: [NSLocalizedDescriptionKey: "Unable to encode the photo as JPEG."])
    }
    let documents = try FileManager.default.url(
      for: .documentDirectory, in: .userDomainMask, appropriateFor: nil, create: true)
    let directory = documents.appendingPathComponent(photoDirectory, isDirectory: true)
    try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)

    let formatter = DateFormatter()
    formatter.locale = Locale(identifier: "en_US_POSIX")
    formatter.dateFormat = "yyyyMMdd_HHmmss"
    let name = "IMG_\(formatter.string(from: Date()))_\(UUID().uuidString.prefix(8)).jpg"

    let url = directory.appendingPathComponent(name)
    try data.write(to: url, options: [.atomic, .completeFileProtectionUntilFirstUserAuthentication])
    return url
  }

  // MARK: - Promise settlement (main queue only)

  private func finish(resolveWith value: Any) {
    let resolve = self.resolve
    clearPending()
    resolve?(value)
  }

  private func finish(rejectWith code: String, _ message: String, _ error: Error? = nil) {
    let reject = self.reject
    clearPending()
    reject?(code, message, error)
  }

  private func clearPending() {
    resolve = nil
    reject = nil
  }
}

// MARK: - UIImagePickerControllerDelegate

extension NativeCameraModule: UIImagePickerControllerDelegate, UINavigationControllerDelegate {
  func imagePickerController(
    _ picker: UIImagePickerController,
    didFinishPickingMediaWithInfo info: [UIImagePickerController.InfoKey: Any]
  ) {
    picker.dismiss(animated: true)

    guard let image = info[.originalImage] as? UIImage else {
      finish(rejectWith: ErrorCode.captureFailed, "The camera did not return a photo.")
      return
    }

    ioQueue.async { [weak self] in
      let result = Result { try NativeCameraModule.save(image) }
      DispatchQueue.main.async {
        guard let self else { return }
        switch result {
        case .success(let url):
          self.finish(resolveWith: url.absoluteString) // file:///…/Documents/photos/IMG_….jpg
        case .failure(let error):
          self.finish(
            rejectWith: ErrorCode.fileCreationFailed, "Unable to save the captured photo.", error)
        }
      }
    }
  }

  func imagePickerControllerDidCancel(_ picker: UIImagePickerController) {
    picker.dismiss(animated: true)
    finish(rejectWith: ErrorCode.cancelled, "Photo capture was cancelled.")
  }
}
