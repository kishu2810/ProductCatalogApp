package com.productcatalogapp.camera

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.facebook.react.bridge.ActivityEventListener
import com.facebook.react.bridge.Promise
import com.facebook.react.bridge.ReactApplicationContext
import com.facebook.react.bridge.ReactContextBaseJavaModule
import com.facebook.react.bridge.ReactMethod
import com.facebook.react.bridge.UiThreadUtil
import com.facebook.react.modules.core.PermissionAwareActivity
import com.facebook.react.modules.core.PermissionListener
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Captures a full-resolution photo with the device's system camera app.
 *
 * JS: `NativeModules.NativeCameraModule.capturePhoto(): Promise<string>`
 * resolves with the absolute path of a JPEG in the app's private storage.
 *
 * Flow (all state is touched on the UI thread only):
 *  1. Validate activity / camera hardware / no capture in progress.
 *  2. Ensure the CAMERA runtime permission (required because the manifest declares it).
 *  3. Create the output file and hand the camera app a FileProvider content:// URI via
 *     EXTRA_OUTPUT, so it writes the full-resolution image (not the small "data" thumbnail).
 *  4. In onActivityResult, verify the file was written and resolve with its absolute path.
 */
class NativeCameraModule(private val reactContext: ReactApplicationContext) :
    ReactContextBaseJavaModule(reactContext), ActivityEventListener {

  private var pendingPromise: Promise? = null
  private var pendingFile: File? = null

  init {
    reactContext.addActivityEventListener(this)
  }

  override fun getName(): String = NAME

  @ReactMethod
  fun capturePhoto(promise: Promise) {
    UiThreadUtil.runOnUiThread { startCapture(promise) }
  }

  // ---------------------------------------------------------------------------------------------
  // Capture flow
  // ---------------------------------------------------------------------------------------------

  private fun startCapture(promise: Promise) {
    val activity = reactContext.currentActivity
    if (activity == null) {
      promise.reject(E_ACTIVITY_UNAVAILABLE, "No foreground activity is available to open the camera.")
      return
    }
    if (pendingPromise != null) {
      promise.reject(E_IN_PROGRESS, "A photo capture is already in progress.")
      return
    }
    if (!activity.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)) {
      promise.reject(E_NO_CAMERA_HARDWARE, "This device does not have a camera.")
      return
    }

    pendingPromise = promise
    ensureCameraPermission(activity) { launchCamera(activity) }
  }

  private fun ensureCameraPermission(activity: Activity, onGranted: () -> Unit) {
    if (hasCameraPermission()) {
      onGranted()
      return
    }
    val permissionActivity = activity as? PermissionAwareActivity
    if (permissionActivity == null) {
      rejectPending(E_ACTIVITY_UNAVAILABLE, "The current activity cannot request permissions.")
      return
    }

    val prefs = reactContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val requestedBefore = prefs.getBoolean(PREF_CAMERA_REQUESTED, false)
    val rationaleBefore = permissionActivity.shouldShowRequestPermissionRationale(CAMERA)
    prefs.edit().putBoolean(PREF_CAMERA_REQUESTED, true).apply()

    val listener = PermissionListener { requestCode, _, grantResults ->
      if (requestCode != PERMISSION_REQUEST_CODE) return@PermissionListener false

      if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
        onGranted()
      } else {
        // Android gives no direct "permanently denied" flag. After a denial, if the system
        // will no longer show a rationale AND we have asked before (or a rationale was
        // showable before this request), the user chose "Don't allow" permanently or the
        // OS auto-blocked further prompts. A first-ever dismissal is reported as a plain denial.
        val rationaleAfter = permissionActivity.shouldShowRequestPermissionRationale(CAMERA)
        val blocked = !rationaleAfter && (rationaleBefore || requestedBefore)
        if (blocked) {
          rejectPending(
              E_PERMISSION_BLOCKED,
              "Camera permission is permanently denied. Enable it in Settings > Apps > Permissions.")
        } else {
          rejectPending(E_PERMISSION_DENIED, "Camera permission was denied.")
        }
      }
      true
    }

    permissionActivity.requestPermissions(arrayOf(CAMERA), PERMISSION_REQUEST_CODE, listener)
  }

  private fun launchCamera(activity: Activity) {
    val file: File
    val outputUri: Uri
    try {
      file = createOutputFile()
      outputUri =
          FileProvider.getUriForFile(activity, "${activity.packageName}$AUTHORITY_SUFFIX", file)
    } catch (e: Exception) {
      rejectPending(E_FILE_CREATION_FAILED, "Unable to create a file for the photo.", e)
      return
    }

    val intent =
        Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
          putExtra(MediaStore.EXTRA_OUTPUT, outputUri) // full-resolution output
          addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

    if (intent.resolveActivity(activity.packageManager) == null) {
      file.delete()
      rejectPending(E_NO_CAMERA_APP, "No camera app is available on this device.")
      return
    }

    pendingFile = file
    try {
      activity.startActivityForResult(intent, CAPTURE_REQUEST_CODE)
    } catch (e: ActivityNotFoundException) {
      file.delete()
      rejectPending(E_NO_CAMERA_APP, "No camera app is available on this device.", e)
    } catch (e: SecurityException) {
      file.delete()
      rejectPending(E_PERMISSION_DENIED, "Camera permission was denied.", e)
    }
  }

  override fun onActivityResult(activity: Activity, requestCode: Int, resultCode: Int, data: Intent?) {
    if (requestCode != CAPTURE_REQUEST_CODE) return
    val file = pendingFile

    when {
      resultCode == Activity.RESULT_CANCELED -> {
        file?.delete()
        rejectPending(E_CANCELLED, "Photo capture was cancelled.")
      }
      resultCode != Activity.RESULT_OK -> {
        file?.delete()
        rejectPending(E_CAPTURE_FAILED, "The camera returned an unexpected result ($resultCode).")
      }
      file == null || !file.exists() || file.length() == 0L -> {
        file?.delete()
        rejectPending(E_CAPTURE_FAILED, "The camera app did not save a photo.")
      }
      else -> resolvePending(file.absolutePath)
    }
  }

  override fun onNewIntent(intent: Intent) = Unit

  override fun invalidate() {
    reactContext.removeActivityEventListener(this)
    UiThreadUtil.runOnUiThread {
      pendingFile?.delete()
      rejectPending(E_CAPTURE_FAILED, "The camera module was shut down before capture finished.")
    }
    super.invalidate()
  }

  // ---------------------------------------------------------------------------------------------
  // Helpers
  // ---------------------------------------------------------------------------------------------

  private fun hasCameraPermission(): Boolean =
      ContextCompat.checkSelfPermission(reactContext, CAMERA) == PackageManager.PERMISSION_GRANTED

  /** App-private, persistent storage (not cleared like cacheDir); no storage permission needed. */
  @Throws(IOException::class)
  private fun createOutputFile(): File {
    val dir = File(reactContext.filesDir, PHOTO_DIR)
    if (!dir.exists() && !dir.mkdirs()) throw IOException("Cannot create ${dir.absolutePath}")
    val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
    return File.createTempFile("IMG_${stamp}_", ".jpg", dir)
  }

  private fun resolvePending(value: String) {
    val promise = pendingPromise
    pendingPromise = null
    pendingFile = null
    promise?.resolve(value)
  }

  private fun rejectPending(code: String, message: String, error: Throwable? = null) {
    val promise = pendingPromise
    pendingPromise = null
    pendingFile = null
    promise?.reject(code, message, error)
  }

  companion object {
    const val NAME = "NativeCameraModule"

    private const val CAMERA = Manifest.permission.CAMERA
    private const val CAPTURE_REQUEST_CODE = 4711
    private const val PERMISSION_REQUEST_CODE = 4712
    private const val AUTHORITY_SUFFIX = ".camera.fileprovider" // matches AndroidManifest.xml
    private const val PHOTO_DIR = "photos" // matches res/xml/camera_file_paths.xml
    private const val PREFS_NAME = "native_camera_module"
    private const val PREF_CAMERA_REQUESTED = "camera_permission_requested"

    // Error codes — keep in sync with src/native/NativeCamera.ts
    const val E_ACTIVITY_UNAVAILABLE = "E_ACTIVITY_UNAVAILABLE"
    const val E_IN_PROGRESS = "E_IN_PROGRESS"
    const val E_NO_CAMERA_HARDWARE = "E_NO_CAMERA_HARDWARE"
    const val E_NO_CAMERA_APP = "E_NO_CAMERA_APP"
    const val E_PERMISSION_DENIED = "E_PERMISSION_DENIED"
    const val E_PERMISSION_BLOCKED = "E_PERMISSION_BLOCKED"
    const val E_CANCELLED = "E_CANCELLED"
    const val E_FILE_CREATION_FAILED = "E_FILE_CREATION_FAILED"
    const val E_CAPTURE_FAILED = "E_CAPTURE_FAILED"
  }
}
