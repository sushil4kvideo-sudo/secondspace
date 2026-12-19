package com.nextvm.core.virtualization.camera

import android.content.Context
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.MediaRecorder
import android.os.Build
import com.nextvm.core.model.CameraModeCompat
import com.nextvm.core.model.CompatStatus
import com.nextvm.core.model.HostCameraSnapshot
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Dynamically inspects REAL physical host cameras via Android Camera2 and maps
 * actual capabilities honestly against Samsung Camera modes.
 */
@Singleton
class CameraCapabilityMapper @Inject constructor() {

    companion object {
        private const val TAG = "CameraCapMapper"
    }

    fun inspectHostCameras(context: Context): List<HostCameraSnapshot> {
        val manager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
            ?: return emptyList()

        return try {
            manager.cameraIdList.mapNotNull { id ->
                try {
                    val chars = manager.getCameraCharacteristics(id)
                    buildSnapshot(id, chars)
                } catch (e: Exception) {
                    Timber.tag(TAG).w("Unable to inspect camera $id: ${e.message}")
                    null
                }
            }
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Failed to query CameraManager.cameraIdList")
            emptyList()
        }
    }

    private fun buildSnapshot(cameraId: String, chars: CameraCharacteristics): HostCameraSnapshot {
        val facing = when (chars.get(CameraCharacteristics.LENS_FACING)) {
            CameraCharacteristics.LENS_FACING_FRONT -> "Front"
            CameraCharacteristics.LENS_FACING_BACK -> "Rear"
            CameraCharacteristics.LENS_FACING_EXTERNAL -> "External"
            else -> "Unknown"
        }

        val hwLevel = when (chars.get(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL)) {
            CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_3 -> "LEVEL_3"
            CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_FULL -> "FULL"
            CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LIMITED -> "LIMITED"
            CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LEGACY -> "LEGACY"
            CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_EXTERNAL -> "EXTERNAL"
            else -> "UNKNOWN"
        }

        val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        val afModes = chars.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES) ?: IntArray(0)
        val aeModes = chars.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_MODES) ?: IntArray(0)
        val supportsAf = afModes.any { it != CameraCharacteristics.CONTROL_AF_MODE_OFF }
        val supportsAe = aeModes.any { it != CameraCharacteristics.CONTROL_AE_MODE_OFF }

        val maxZoom = chars.get(CameraCharacteristics.SCALER_AVAILABLE_MAX_DIGITAL_ZOOM) ?: 1.0f
        val supportsZoom = maxZoom > 1.05f

        val oisModes = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION) ?: IntArray(0)
        val eisModes = chars.get(CameraCharacteristics.CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES) ?: IntArray(0)
        val supportsOis = oisModes.any { it == CameraCharacteristics.LENS_OPTICAL_STABILIZATION_MODE_ON }
        val supportsEis = eisModes.any { it == CameraCharacteristics.CONTROL_VIDEO_STABILIZATION_MODE_ON }

        val caps = chars.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES) ?: IntArray(0)
        val supportsRaw = caps.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW)
        val supportsManualSensor = caps.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR)

        val map = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
        val photoSizes = map?.getOutputSizes(ImageFormat.JPEG)?.toList().orEmpty()
        val videoSizes = map?.getOutputSizes(MediaRecorder::class.java)?.toList().orEmpty()
        val maxPhoto = photoSizes.maxByOrNull { it.width.toLong() * it.height.toLong() }
            ?.let { "${it.width}×${it.height}" } ?: "N/A"
        val maxVideo = videoSizes.maxByOrNull { it.width.toLong() * it.height.toLong() }
            ?.let { "${it.width}×${it.height}" } ?: "N/A"

        val fpsRanges = chars.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)
            ?.map { "${it.lower}–${it.upper} fps" }
            ?.distinct()
            .orEmpty()

        val physicalIds = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            chars.physicalCameraIds.toList()
        } else {
            emptyList()
        }

        return HostCameraSnapshot(
            cameraId = cameraId,
            lensFacing = facing,
            hardwareLevel = hwLevel,
            hasFlash = hasFlash,
            supportsAutofocus = supportsAf,
            supportsAutoExposure = supportsAe,
            supportsZoom = supportsZoom,
            maxDigitalZoom = maxZoom,
            supportsOis = supportsOis,
            supportsEis = supportsEis,
            supportsRaw = supportsRaw,
            supportsManualSensor = supportsManualSensor,
            supportedPhotoSizesCount = photoSizes.size,
            maxPhotoSize = maxPhoto,
            supportedVideoSizesCount = videoSizes.size,
            maxVideoSize = maxVideo,
            supportedFpsRanges = fpsRanges,
            physicalCameraIds = physicalIds
        )
    }

    /**
     * Maps Samsung Camera modes honestly using real host Camera2 snapshots.
     */
    fun mapSamsungCameraModes(cameras: List<HostCameraSnapshot>): List<CameraModeCompat> {
        val hasAny = cameras.isNotEmpty()
        val hasRear = cameras.any { it.lensFacing == "Rear" }
        val hasFront = cameras.any { it.lensFacing == "Front" }
        val anyFlash = cameras.any { it.hasFlash }
        val anyAf = cameras.any { it.supportsAutofocus }
        val anyAe = cameras.any { it.supportsAutoExposure }
        val anyZoom = cameras.any { it.supportsZoom }
        val anyRaw = cameras.any { it.supportsRaw }
        val anyManual = cameras.any { it.supportsManualSensor }

        return listOf(
            CameraModeCompat(
                modeName = "Photo Capture (Camera2 JPEG)",
                status = if (hasAny) CompatStatus.PASS else CompatStatus.UNSUPPORTED,
                reason = if (hasAny) "Real host JPEG stream available on ${cameras.size} camera(s)." else "No Camera2 device reported by host."
            ),
            CameraModeCompat(
                modeName = "Video Recording (MediaRecorder)",
                status = if (hasAny && cameras.any { it.supportedVideoSizesCount > 0 }) CompatStatus.PASS else CompatStatus.UNSUPPORTED,
                reason = if (hasAny) "Standard Camera2 video output sizes detected." else "No video stream sizes available."
            ),
            CameraModeCompat(
                modeName = "Front / Rear Switching",
                status = if (hasFront && hasRear) CompatStatus.PASS else if (hasAny) CompatStatus.PARTIAL else CompatStatus.UNSUPPORTED,
                reason = if (hasFront && hasRear) "Both front and rear physical cameras present." else "Only one lens facing detected on host."
            ),
            CameraModeCompat(
                modeName = "Autofocus & Auto Exposure",
                status = if (anyAf && anyAe) CompatStatus.PASS else if (anyAf || anyAe) CompatStatus.PARTIAL else CompatStatus.UNSUPPORTED,
                reason = if (anyAf && anyAe) "AF and AE control modes supported by host Camera2." else "Limited AF/AE support reported by host."
            ),
            CameraModeCompat(
                modeName = "Zoom & Flash",
                status = if (anyZoom && anyFlash) CompatStatus.PASS else if (anyZoom || anyFlash) CompatStatus.PARTIAL else CompatStatus.UNSUPPORTED,
                reason = "Digital zoom=${anyZoom}, Flash unit=${anyFlash}."
            ),
            CameraModeCompat(
                modeName = "Pro Mode (Manual ISO / Shutter / RAW)",
                status = if (anyManual && anyRaw) CompatStatus.PARTIAL else CompatStatus.UNSUPPORTED,
                reason = if (anyManual && anyRaw) {
                    "Host supports MANUAL_SENSOR + RAW via Camera2; Samsung UI/processing pipeline is unavailable."
                } else {
                    "Host camera lacks full Camera2 MANUAL_SENSOR/RAW support or requires Samsung HAL."
                },
                requiresProprietarySamsungAlgo = true
            ),
            CameraModeCompat(
                modeName = "Samsung HDR / Night Mode / Portrait Bokeh",
                status = CompatStatus.UNSUPPORTED,
                reason = "Requires proprietary Samsung multi-frame ISP/NPU libraries and One UI Camera HAL (not present on Motorola/AOSP).",
                requiresProprietarySamsungAlgo = true
            ),
            CameraModeCompat(
                modeName = "Expert RAW / Single Take / Director's View",
                status = CompatStatus.UNSUPPORTED,
                reason = "Closed-source Samsung firmware features requiring One UI Core2 JARs and vendor camera extensions.",
                requiresProprietarySamsungAlgo = true
            )
        )
    }
}
