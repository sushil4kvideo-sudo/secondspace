package com.nextvm.core.virtualization.camera

import android.Manifest
import android.content.Context
import com.nextvm.core.common.HostPermissionInspector
import com.nextvm.core.model.RealPermissionGrantState
import com.nextvm.core.services.permission.VirtualPermissionManager
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Forwards real host CAMERA and RECORD_AUDIO permission checks/requests
 * through the SecondSpace Permission Bridge. Never grants fake permissions.
 */
@Singleton
class CameraPermissionBridge @Inject constructor() {

    fun hasCameraPermission(context: Context): Boolean {
        return HostPermissionInspector.checkHostPermissionState(
            context,
            Manifest.permission.CAMERA
        ) == RealPermissionGrantState.GRANTED
    }

    fun hasAudioPermission(context: Context): Boolean {
        return HostPermissionInspector.checkHostPermissionState(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == RealPermissionGrantState.GRANTED
    }

    fun requestCameraAccess(
        permissionManager: VirtualPermissionManager,
        instanceId: String,
        packageName: String,
        appName: String,
        includeMicrophone: Boolean = false,
        onResult: (granted: Boolean) -> Unit
    ) {
        val perms = buildList {
            add(Manifest.permission.CAMERA)
            if (includeMicrophone) add(Manifest.permission.RECORD_AUDIO)
        }
        permissionManager.enqueueGuestPermissionRequest(
            instanceId = instanceId,
            packageName = packageName,
            appName = appName,
            permissions = perms,
            rationale = "Camera hardware bridge requires real Android OS camera permission before opening the physical lens.",
            onResult = { result ->
                val camState = result.results[Manifest.permission.CAMERA]
                onResult(camState == RealPermissionGrantState.GRANTED)
            }
        )
    }
}
