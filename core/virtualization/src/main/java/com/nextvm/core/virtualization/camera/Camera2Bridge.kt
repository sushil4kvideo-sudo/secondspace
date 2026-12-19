package com.nextvm.core.virtualization.camera

import android.content.Context
import com.nextvm.core.model.CameraModeCompat
import com.nextvm.core.model.CompatCheckItem
import com.nextvm.core.model.CompatStatus
import com.nextvm.core.model.HostCameraSnapshot
import com.nextvm.core.services.permission.VirtualPermissionManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Coordinates the real host Camera2 hardware bridge inside SecondSpace.
 */
@Singleton
class Camera2Bridge @Inject constructor(
    val capabilityMapper: CameraCapabilityMapper,
    val permissionBridge: CameraPermissionBridge,
    val sessionManager: CameraSessionManager
) {
    companion object {
        private const val TAG = "Camera2Bridge"
    }

    private val _hostCameras = MutableStateFlow<List<HostCameraSnapshot>>(emptyList())
    val hostCameras: StateFlow<List<HostCameraSnapshot>> = _hostCameras.asStateFlow()

    private val _modeCompatibility = MutableStateFlow<List<CameraModeCompat>>(emptyList())
    val modeCompatibility: StateFlow<List<CameraModeCompat>> = _modeCompatibility.asStateFlow()

    @Volatile
    private var appContext: Context? = null

    fun initialize(context: Context) {
        appContext = context.applicationContext
        refreshCapabilities(context.applicationContext)
    }

    fun refreshCapabilities(context: Context? = appContext): List<HostCameraSnapshot> {
        val ctx = context ?: return _hostCameras.value
        val snapshots = capabilityMapper.inspectHostCameras(ctx)
        _hostCameras.value = snapshots
        _modeCompatibility.value = capabilityMapper.mapSamsungCameraModes(snapshots)
        Timber.tag(TAG).i("Camera2Bridge detected ${snapshots.size} physical/logical camera(s)")
        return snapshots
    }

    fun switchLens(
        context: Context,
        permissionManager: VirtualPermissionManager,
        instanceId: String = "host_probe",
        packageName: String = context.packageName,
        appName: String = "SecondSpace Camera2 Bridge",
        onError: (String) -> Unit = {},
        onOpened: (String) -> Unit = {}
    ) {
        val cameras = refreshCapabilities(context)
        if (cameras.isEmpty()) {
            onError("No physical cameras exposed by host Camera2")
            return
        }
        val currentId = sessionManager.getActiveCameraId()
        val next = if (currentId == null) {
            cameras.firstOrNull { it.lensFacing == "Rear" } ?: cameras.first()
        } else {
            val idx = cameras.indexOfFirst { it.cameraId == currentId }
            cameras[(idx + 1) % cameras.size]
        }

        if (!permissionBridge.hasCameraPermission(context)) {
            permissionBridge.requestCameraAccess(
                permissionManager = permissionManager,
                instanceId = instanceId,
                packageName = packageName,
                appName = appName
            ) { granted ->
                if (granted) {
                    sessionManager.openCamera(context, next.cameraId, onError, onOpened)
                } else {
                    onError("Camera permission denied on host Android OS")
                }
            }
            return
        }

        sessionManager.openCamera(context, next.cameraId, onError, onOpened)
    }

    fun probeDefaultCamera(
        context: Context,
        permissionManager: VirtualPermissionManager,
        onResult: (Result<String>) -> Unit
    ) {
        val cameras = refreshCapabilities(context)
        val target = cameras.firstOrNull { it.lensFacing == "Rear" } ?: cameras.firstOrNull()
        if (target == null) {
            onResult(Result.failure(IllegalStateException("No physical Camera2 lens found on host")))
            return
        }
        if (!permissionBridge.hasCameraPermission(context)) {
            permissionBridge.requestCameraAccess(
                permissionManager = permissionManager,
                instanceId = "camera2_probe",
                packageName = context.packageName,
                appName = "Camera2 Hardware Bridge"
            ) { granted ->
                if (!granted) {
                    onResult(Result.failure(SecurityException("Camera permission not granted by user")))
                } else {
                    sessionManager.openCamera(
                        context = context,
                        cameraId = target.cameraId,
                        onError = { msg -> onResult(Result.failure(RuntimeException(msg))) },
                        onOpened = { id ->
                            sessionManager.closeCamera()
                            onResult(Result.success("Opened & cleanly closed camera $id (${target.lensFacing}, ${target.hardwareLevel})"))
                        }
                    )
                }
            }
            return
        }
        sessionManager.openCamera(
            context = context,
            cameraId = target.cameraId,
            onError = { msg -> onResult(Result.failure(RuntimeException(msg))) },
            onOpened = { id ->
                sessionManager.closeCamera()
                onResult(Result.success("Opened & cleanly closed camera $id (${target.lensFacing}, ${target.hardwareLevel})"))
            }
        )
    }

    fun releaseAll() {
        sessionManager.closeCamera()
    }

    fun buildCompatCheckItems(context: Context? = appContext): List<CompatCheckItem> {
        val cameras = if (context != null && _hostCameras.value.isEmpty()) {
            refreshCapabilities(context)
        } else {
            _hostCameras.value
        }
        val camPermGranted = context?.let { permissionBridge.hasCameraPermission(it) } == true
        val micPermGranted = context?.let { permissionBridge.hasAudioPermission(it) } == true
        return listOf(
            CompatCheckItem(
                id = "camera2_hardware_present",
                category = "Camera2 Bridge",
                title = "Physical Camera2 Enumeration",
                status = if (cameras.isNotEmpty()) CompatStatus.PASS else CompatStatus.UNSUPPORTED,
                summary = if (cameras.isNotEmpty()) "${cameras.size} camera(s) detected" else "No cameras reported",
                details = cameras.joinToString("\n") {
                    "ID ${it.cameraId}: ${it.lensFacing} • ${it.hardwareLevel} • Max photo ${it.maxPhotoSize} • Max video ${it.maxVideoSize} • Zoom ${String.format("%.1f", it.maxDigitalZoom)}×"
                }
            ),
            CompatCheckItem(
                id = "camera2_permission_state",
                category = "Camera2 Bridge",
                title = "Host Camera & Audio Permissions",
                status = when {
                    camPermGranted && micPermGranted -> CompatStatus.PASS
                    camPermGranted -> CompatStatus.PARTIAL
                    else -> CompatStatus.UNSUPPORTED
                },
                summary = "Camera=${if (camPermGranted) "Granted" else "Denied"}, Mic=${if (micPermGranted) "Granted" else "Denied"}",
                details = "All camera sessions strictly require real host Android OS permission approval."
            )
        )
    }
}
