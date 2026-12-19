package com.nextvm.core.virtualization.camera

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.ImageFormat
import android.graphics.Rect
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.view.Surface
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import timber.log.Timber
import java.io.File
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Lifecycle-safe Camera2 session manager handling real physical camera open/close,
 * preview surface attachment, photo capture, zoom, flash, AF/AE, and conflict recovery.
 */
@Singleton
class CameraSessionManager @Inject constructor() {

    companion object {
        private const val TAG = "CameraSessionMgr"
    }

    sealed interface SessionState {
        data object Idle : SessionState
        data class Opening(val cameraId: String) : SessionState
        data class Active(val cameraId: String, val zoomRatio: Float, val flashEnabled: Boolean) : SessionState
        data class Error(val message: String) : SessionState
    }

    private val _sessionState = MutableStateFlow<SessionState>(SessionState.Idle)
    val sessionState: StateFlow<SessionState> = _sessionState.asStateFlow()

    private val openCloseLock = Semaphore(1)

    @Volatile
    private var backgroundThread: HandlerThread? = null

    @Volatile
    private var backgroundHandler: Handler? = null

    @Volatile
    private var activeDevice: CameraDevice? = null

    @Volatile
    private var activeSession: CameraCaptureSession? = null

    @Volatile
    private var activeCameraId: String? = null

    @Volatile
    private var previewBuilder: CaptureRequest.Builder? = null

    @Volatile
    private var currentZoom: Float = 1.0f

    @Volatile
    private var flashEnabled: Boolean = false

    @Volatile
    private var imageReader: ImageReader? = null

    @Volatile
    private var sensorArraySize: Rect? = null

    @Volatile
    private var maxDigitalZoom: Float = 1.0f

    private fun startBackgroundThread() {
        if (backgroundThread != null) return
        backgroundThread = HandlerThread("SecondSpaceCamera2").also {
            it.start()
            backgroundHandler = Handler(it.looper)
        }
    }

    private fun stopBackgroundThread() {
        backgroundThread?.quitSafely()
        try {
            backgroundThread?.join(500)
        } catch (_: InterruptedException) {
        } finally {
            backgroundThread = null
            backgroundHandler = null
        }
    }

    @SuppressLint("MissingPermission")
    fun openCamera(
        context: Context,
        cameraId: String,
        onError: (String) -> Unit = {},
        onOpened: (String) -> Unit = {}
    ) {
        startBackgroundThread()
        val manager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: run {
            val msg = "CameraManager unavailable on host device"
            _sessionState.value = SessionState.Error(msg)
            onError(msg)
            return
        }

        try {
            if (!openCloseLock.tryAcquire(2000, TimeUnit.MILLISECONDS)) {
                val msg = "Camera device busy (timeout acquiring lock)"
                _sessionState.value = SessionState.Error(msg)
                onError(msg)
                return
            }

            closeInternal()
            val chars = manager.getCameraCharacteristics(cameraId)
            sensorArraySize = chars.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE)
            maxDigitalZoom = chars.get(CameraCharacteristics.SCALER_AVAILABLE_MAX_DIGITAL_ZOOM) ?: 1.0f
            currentZoom = 1.0f
            _sessionState.value = SessionState.Opening(cameraId)

            manager.openCamera(
                cameraId,
                object : CameraDevice.StateCallback() {
                    override fun onOpened(camera: CameraDevice) {
                        activeDevice = camera
                        activeCameraId = cameraId
                        openCloseLock.release()
                        _sessionState.value = SessionState.Active(cameraId, currentZoom, flashEnabled)
                        Timber.tag(TAG).i("Camera2 opened real hardware lens id=$cameraId")
                        onOpened(cameraId)
                    }

                    override fun onDisconnected(camera: CameraDevice) {
                        openCloseLock.release()
                        camera.close()
                        activeDevice = null
                        activeCameraId = null
                        _sessionState.value = SessionState.Idle
                        Timber.tag(TAG).w("Camera2 disconnected id=$cameraId")
                    }

                    override fun onError(camera: CameraDevice, error: Int) {
                        openCloseLock.release()
                        camera.close()
                        activeDevice = null
                        activeCameraId = null
                        val msg = "Camera2 hardware error code=$error on camera $cameraId"
                        _sessionState.value = SessionState.Error(msg)
                        Timber.tag(TAG).e(msg)
                        onError(msg)
                    }
                },
                backgroundHandler
            )
        } catch (e: SecurityException) {
            openCloseLock.release()
            val msg = "Camera permission denied by Android OS: ${e.message}"
            _sessionState.value = SessionState.Error(msg)
            onError(msg)
        } catch (e: Exception) {
            openCloseLock.release()
            val msg = "Failed to open Camera2 id=$cameraId: ${e.message}"
            _sessionState.value = SessionState.Error(msg)
            onError(msg)
        }
    }

    @Suppress("DEPRECATION")
    fun startPreview(previewSurface: Surface, onError: (String) -> Unit = {}) {
        val device = activeDevice ?: run {
            onError("No active Camera2 device")
            return
        }
        val handler = backgroundHandler ?: return

        try {
            imageReader?.close()
            imageReader = ImageReader.newInstance(1280, 720, ImageFormat.JPEG, 2)
            val targets = listOfNotNull(previewSurface, imageReader?.surface)

            val builder = device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                addTarget(previewSurface)
                set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
                set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
                applyZoomAndFlash(this)
            }
            previewBuilder = builder

            device.createCaptureSession(
                targets,
                object : CameraCaptureSession.StateCallback() {
                    override fun onConfigured(session: CameraCaptureSession) {
                        activeSession = session
                        try {
                            session.setRepeatingRequest(builder.build(), null, handler)
                            activeCameraId?.let {
                                _sessionState.value = SessionState.Active(it, currentZoom, flashEnabled)
                            }
                        } catch (e: Exception) {
                            onError("Preview request failed: ${e.message}")
                        }
                    }

                    override fun onConfigureFailed(session: CameraCaptureSession) {
                        onError("Camera2 preview session configuration failed")
                    }
                },
                handler
            )
        } catch (e: Exception) {
            onError("startPreview failed: ${e.message}")
        }
    }

    fun capturePhoto(outputFile: File, onResult: (Result<File>) -> Unit) {
        val device = activeDevice ?: return onResult(Result.failure(IllegalStateException("Camera not open")))
        val session = activeSession ?: return onResult(Result.failure(IllegalStateException("Preview session inactive")))
        val reader = imageReader ?: return onResult(Result.failure(IllegalStateException("ImageReader unavailable")))
        val handler = backgroundHandler ?: return onResult(Result.failure(IllegalStateException("Camera thread stopped")))

        try {
            reader.setOnImageAvailableListener({ ir ->
                val image = ir.acquireLatestImage() ?: return@setOnImageAvailableListener
                try {
                    val buffer = image.planes[0].buffer
                    val bytes = ByteArray(buffer.remaining())
                    buffer.get(bytes)
                    outputFile.parentFile?.mkdirs()
                    outputFile.writeBytes(bytes)
                    onResult(Result.success(outputFile))
                } catch (e: Exception) {
                    onResult(Result.failure(e))
                } finally {
                    image.close()
                }
            }, handler)

            val captureBuilder = device.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE).apply {
                addTarget(reader.surface)
                set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
                set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
                applyZoomAndFlash(this)
            }
            session.capture(captureBuilder.build(), null, handler)
        } catch (e: Exception) {
            onResult(Result.failure(e))
        }
    }

    fun setZoomRatio(zoom: Float) {
        currentZoom = zoom.coerceIn(1.0f, maxDigitalZoom.coerceAtLeast(1.0f))
        val builder = previewBuilder ?: return
        val session = activeSession ?: return
        applyZoomAndFlash(builder)
        try {
            session.setRepeatingRequest(builder.build(), null, backgroundHandler)
            activeCameraId?.let {
                _sessionState.value = SessionState.Active(it, currentZoom, flashEnabled)
            }
        } catch (e: Exception) {
            Timber.tag(TAG).w("Zoom update failed: ${e.message}")
        }
    }

    fun setFlashEnabled(enabled: Boolean) {
        flashEnabled = enabled
        val builder = previewBuilder ?: return
        val session = activeSession ?: return
        applyZoomAndFlash(builder)
        try {
            session.setRepeatingRequest(builder.build(), null, backgroundHandler)
            activeCameraId?.let {
                _sessionState.value = SessionState.Active(it, currentZoom, flashEnabled)
            }
        } catch (e: Exception) {
            Timber.tag(TAG).w("Flash update failed: ${e.message}")
        }
    }

    private fun applyZoomAndFlash(builder: CaptureRequest.Builder) {
        builder.set(
            CaptureRequest.FLASH_MODE,
            if (flashEnabled) CaptureRequest.FLASH_MODE_TORCH else CaptureRequest.FLASH_MODE_OFF
        )
        val rect = sensorArraySize ?: return
        if (currentZoom <= 1.01f) {
            builder.set(CaptureRequest.SCALER_CROP_REGION, rect)
            return
        }
        val cropW = (rect.width() / currentZoom).toInt().coerceAtLeast(1)
        val cropH = (rect.height() / currentZoom).toInt().coerceAtLeast(1)
        val left = (rect.width() - cropW) / 2
        val top = (rect.height() - cropH) / 2
        builder.set(CaptureRequest.SCALER_CROP_REGION, Rect(left, top, left + cropW, top + cropH))
    }

    fun closeCamera() {
        try {
            openCloseLock.acquire()
            closeInternal()
            _sessionState.value = SessionState.Idle
        } catch (_: InterruptedException) {
        } finally {
            openCloseLock.release()
            stopBackgroundThread()
        }
    }

    private fun closeInternal() {
        try {
            activeSession?.close()
        } catch (_: Exception) {
        } finally {
            activeSession = null
        }
        try {
            activeDevice?.close()
        } catch (_: Exception) {
        } finally {
            activeDevice = null
            activeCameraId = null
        }
        try {
            imageReader?.close()
        } catch (_: Exception) {
        } finally {
            imageReader = null
        }
        previewBuilder = null
    }

    fun getActiveCameraId(): String? = activeCameraId
}
