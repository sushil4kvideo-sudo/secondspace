package com.nextvm.core.model

/**
 * Honest three-state compatibility verdict used across Samsung compatibility,
 * Camera2 bridge, hardware mapping, permissions, and security disclosures.
 */
enum class CompatStatus(val label: String) {
    PASS("PASS"),
    PARTIAL("PARTIAL"),
    UNSUPPORTED("UNSUPPORTED")
}

/**
 * A single auditable compatibility check entry.
 */
data class CompatCheckItem(
    val id: String,
    val category: String,
    val title: String,
    val status: CompatStatus,
    val summary: String,
    val details: String = "",
    val remediation: String = ""
)

/**
 * Honest compatibility result for a Samsung Camera mode or capability.
 */
data class CameraModeCompat(
    val modeName: String,
    val status: CompatStatus,
    val reason: String,
    val requiresProprietarySamsungAlgo: Boolean = false
)

/**
 * Dynamic metadata snapshot for a real physical host camera exposed by Camera2.
 */
data class HostCameraSnapshot(
    val cameraId: String,
    val lensFacing: String,
    val hardwareLevel: String,
    val hasFlash: Boolean,
    val supportsAutofocus: Boolean,
    val supportsAutoExposure: Boolean,
    val supportsZoom: Boolean,
    val maxDigitalZoom: Float,
    val supportsOis: Boolean,
    val supportsEis: Boolean,
    val supportsRaw: Boolean,
    val supportsManualSensor: Boolean,
    val supportedPhotoSizesCount: Int,
    val maxPhotoSize: String,
    val supportedVideoSizesCount: Int,
    val maxVideoSize: String,
    val supportedFpsRanges: List<String>,
    val physicalCameraIds: List<String> = emptyList()
)

/**
 * Tracks the real initialization outcome of guest ContentProviders so the runtime
 * never claims `providersRegistered = true` when initialization actually failed.
 */
data class ProviderInitReport(
    val instanceId: String,
    val packageName: String,
    val attemptedCount: Int,
    val succeededProviders: List<String> = emptyList(),
    val skippedProviders: Map<String, String> = emptyMap(),
    val failedProviders: Map<String, String> = emptyMap()
) {
    val allSucceeded: Boolean
        get() = attemptedCount > 0 && failedProviders.isEmpty() && succeededProviders.isNotEmpty()

    val anySucceeded: Boolean
        get() = succeededProviders.isNotEmpty()
}

/**
 * Complete compatibility dashboard snapshot separating physical host hardware,
 * virtual device profile, Samsung framework checks, Camera2 hardware bridge,
 * native libraries, permissions, security limits, and crash diagnostics.
 */
data class CompatibilityReport(
    val generatedAtMillis: Long = System.currentTimeMillis(),
    val physicalHostSummary: List<CompatCheckItem> = emptyList(),
    val virtualProfileSummary: List<CompatCheckItem> = emptyList(),
    val samsungFrameworkChecks: List<CompatCheckItem> = emptyList(),
    val cameraBridgeChecks: List<CompatCheckItem> = emptyList(),
    val cameraModes: List<CameraModeCompat> = emptyList(),
    val hostCameras: List<HostCameraSnapshot> = emptyList(),
    val nativeLibraryChecks: List<CompatCheckItem> = emptyList(),
    val permissionChecks: List<CompatCheckItem> = emptyList(),
    val securityLimitations: List<CompatCheckItem> = emptyList(),
    val lastCrashSummary: String = "No crashes recorded.",
    val lastProviderInitSummary: String = "No guest app initialized in this session.",
    val overallSamsungCameraVerdict: CompatStatus = CompatStatus.PARTIAL
) {
    val passCount: Int
        get() = allChecks.count { it.status == CompatStatus.PASS }
    val partialCount: Int
        get() = allChecks.count { it.status == CompatStatus.PARTIAL }
    val unsupportedCount: Int
        get() = allChecks.count { it.status == CompatStatus.UNSUPPORTED }

    private val allChecks: List<CompatCheckItem>
        get() = physicalHostSummary + virtualProfileSummary + samsungFrameworkChecks +
            cameraBridgeChecks + nativeLibraryChecks + permissionChecks + securityLimitations
}
