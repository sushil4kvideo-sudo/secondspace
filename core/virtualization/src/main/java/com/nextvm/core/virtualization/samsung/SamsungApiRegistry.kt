package com.nextvm.core.virtualization.samsung

import com.nextvm.core.model.CompatCheckItem
import com.nextvm.core.model.CompatStatus

/**
 * Registry of Samsung / One UI framework APIs probed by Samsung apps
 * (including Samsung Camera). Honestly classifies what can be satisfied
 * via legitimate app-level compatibility vs. proprietary firmware JARs.
 */
object SamsungApiRegistry {

    data class ApiEntry(
        val className: String,
        val component: String,
        val status: CompatStatus,
        val summary: String,
        val details: String
    )

    val KNOWN_APIS: List<ApiEntry> = listOf(
        ApiEntry(
            className = "com.samsung.android.feature.SemFloatingFeature",
            component = "Feature Flags",
            status = CompatStatus.PARTIAL,
            summary = "Backed by validated app-private floating_feature.xml",
            details = "Provides structured XML feature entries derived from the active virtual device profile. Proprietary firmware-signed flags cannot be executed without One UI."
        ),
        ApiEntry(
            className = "com.samsung.android.feature.SemCscFeature",
            component = "CSC / Region Config",
            status = CompatStatus.PARTIAL,
            summary = "Read-only profile metadata defaults",
            details = "Supplies neutral region/carrier config hints without modifying host SIM, MCC/MNC, or carrier firmware."
        ),
        ApiEntry(
            className = "android.os.SemSystemProperties",
            component = "System Properties",
            status = CompatStatus.PARTIAL,
            summary = "Scoped to controlled Build.* metadata",
            details = "Exposes non-sensitive model/release properties only. Never overrides serial, IMEI, bootloader, or verified boot state."
        ),
        ApiEntry(
            className = "com.samsung.android.camera.core2.CamCapability",
            component = "Samsung Camera Core2",
            status = CompatStatus.UNSUPPORTED,
            summary = "Requires proprietary Samsung Camera Core2 JAR & HAL",
            details = "Samsung Camera uses closed-source com.samsung.android.camera.* classes and vendor camera HAL extensions not present on non-Samsung devices (e.g. Motorola)."
        ),
        ApiEntry(
            className = "com.samsung.android.camera.sep.CameraService",
            component = "SEP Camera Service",
            status = CompatStatus.UNSUPPORTED,
            summary = "Requires One UI system service & SELinux policy",
            details = "Real hardware capture is bridged through standard Android Camera2 instead of proprietary SEP binder services."
        ),
        ApiEntry(
            className = "com.samsung.android.sep.oneui",
            component = "One UI Framework",
            status = CompatStatus.UNSUPPORTED,
            summary = "No One UI framework JAR on host ROM",
            details = "Samsung system framework classes (sem-*.jar / framework-sec.jar) are absent on AOSP/Motorola Android 16 ROMs and cannot be redistributed legally."
        ),
        ApiEntry(
            className = "android.hardware.camera2.CameraManager",
            component = "Standard Camera2 API",
            status = CompatStatus.PASS,
            summary = "Forwarded to real host Camera2 hardware",
            details = "Supports dynamic capability inspection, preview, capture, zoom, flash, autofocus, auto-exposure, and lifecycle cleanup on physical cameras."
        )
    )

    fun toCompatCheckItems(): List<CompatCheckItem> = KNOWN_APIS.mapIndexed { idx, entry ->
        CompatCheckItem(
            id = "samsung_api_$idx",
            category = "Samsung API Registry",
            title = "${entry.component} (${entry.className.substringAfterLast('.')})",
            status = entry.status,
            summary = entry.summary,
            details = "${entry.className}\n${entry.details}"
        )
    }

    fun isKnownSamsungClass(className: String): Boolean =
        className.startsWith("com.samsung.") ||
            className.startsWith("com.sec.") ||
            className.startsWith("android.os.Sem")
}
