package com.nextvm.core.virtualization.compat

import android.app.ActivityManager
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorManager
import android.os.Build
import com.nextvm.core.common.HostPermissionInspector
import com.nextvm.core.model.CompatCheckItem
import com.nextvm.core.model.CompatStatus
import com.nextvm.core.model.CompatibilityReport
import com.nextvm.core.model.DeviceProfile
import com.nextvm.core.model.RealPermissionGrantState
import com.nextvm.core.virtualization.camera.Camera2Bridge
import com.nextvm.core.virtualization.diagnostics.CrashDiagnosticsManager
import com.nextvm.core.virtualization.samsung.SamsungFrameworkCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Generates an honest, comprehensive [CompatibilityReport] separating:
 * - Physical Host Hardware (read-only reality)
 * - Virtual Device Profile (e.g., Samsung Galaxy S25 Ultra metadata)
 * - Samsung Framework & ContentProvider Init Accuracy
 * - Camera2 Hardware Bridge & Mode Matrix
 * - Native Library / ABI / Sensor Mapping
 * - Real Host Permissions
 * - Security & Platform Limitations (never bypassed)
 * - Last Crash Diagnostics
 */
@Singleton
class CompatibilityReportGenerator @Inject constructor() {

    fun generate(
        context: Context,
        activeProfile: DeviceProfile,
        samsungCompat: SamsungFrameworkCompat,
        camera2Bridge: Camera2Bridge,
        crashDiagnostics: CrashDiagnosticsManager,
        installedNativeAbis: List<String> = emptyList()
    ): CompatibilityReport {
        val cameras = camera2Bridge.refreshCapabilities(context)
        val modes = camera2Bridge.modeCompatibility.value
        val hostChecks = buildPhysicalHostChecks(context)
        val profileChecks = buildVirtualProfileChecks(activeProfile)
        val samsungChecks = samsungCompat.buildCompatCheckItems()
        val cameraChecks = camera2Bridge.buildCompatCheckItems(context)
        val nativeChecks = buildNativeAndSensorChecks(context, activeProfile, installedNativeAbis)
        val permChecks = buildPermissionChecks(context)
        val securityLimits = buildSecurityLimitations()

        val lastCrash = crashDiagnostics.crashReports.value.firstOrNull()
        val lastCrashSummary = if (lastCrash == null) {
            "No crashes recorded."
        } else {
            val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
            val traceNote = if (lastCrash.stackTrace.isBlank()) "NATIVE TRACE NOT PROVIDED BY ANDROID" else "Trace captured"
            "${lastCrash.appName} (${lastCrash.stage.label}) at ${fmt.format(Date(lastCrash.timestamp))}\n" +
                "${lastCrash.exceptionClass}: ${lastCrash.message}\n$traceNote"
        }

        val overallCameraVerdict = when {
            cameras.isEmpty() -> CompatStatus.UNSUPPORTED
            samsungCompat.serviceManager.isHostSamsungFrameworkPresent() -> CompatStatus.PASS
            else -> CompatStatus.PARTIAL
        }

        return CompatibilityReport(
            generatedAtMillis = System.currentTimeMillis(),
            physicalHostSummary = hostChecks,
            virtualProfileSummary = profileChecks,
            samsungFrameworkChecks = samsungChecks,
            cameraBridgeChecks = cameraChecks,
            cameraModes = modes,
            hostCameras = cameras,
            nativeLibraryChecks = nativeChecks,
            permissionChecks = permChecks,
            securityLimitations = securityLimits,
            lastCrashSummary = lastCrashSummary,
            lastProviderInitSummary = samsungCompat.getLastProviderSummary(),
            overallSamsungCameraVerdict = overallCameraVerdict
        )
    }

    private fun buildPhysicalHostChecks(context: Context): List<CompatCheckItem> {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)
        val totalRamGb = if (memInfo.totalMem > 0) String.format(Locale.US, "%.1f GB", memInfo.totalMem / 1_073_741_824.0) else "Unknown"
        val abis = Build.SUPPORTED_ABIS?.joinToString() ?: "Unknown"
        val isAndroid16OrNewer = Build.VERSION.SDK_INT >= 36

        return listOf(
            CompatCheckItem(
                id = "host_identity",
                category = "Physical Host",
                title = "Host Device",
                status = CompatStatus.PASS,
                summary = "${Build.MANUFACTURER} ${Build.MODEL}",
                details = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})${if (isAndroid16OrNewer) " • 16KB page-size enforcement may apply" else ""}\nFingerprint: ${Build.FINGERPRINT}"
            ),
            CompatCheckItem(
                id = "host_hardware",
                category = "Physical Host",
                title = "Physical CPU / RAM / ABIs",
                status = CompatStatus.PASS,
                summary = "${Runtime.getRuntime().availableProcessors()} cores • $totalRamGb RAM",
                details = "Hardware: ${Build.HARDWARE} • Board: ${Build.BOARD}\nSupported ABIs: $abis\nPhysical host CPU, GPU, kernel, and ABIs cannot be changed by a virtual profile."
            )
        )
    }

    private fun buildVirtualProfileChecks(profile: DeviceProfile): List<CompatCheckItem> {
        val isS25Ultra = profile.id == "samsung_s25_ultra" || profile.model == "SM-S938B"
        return listOf(
            CompatCheckItem(
                id = "virtual_profile_active",
                category = "Virtual Profile",
                title = "Active Profile: ${profile.name}",
                status = CompatStatus.PASS,
                summary = "${profile.manufacturer} ${profile.model} (${profile.device})",
                details = buildString {
                    appendLine("Product: ${profile.product} • Board: ${profile.board} • Hardware: ${profile.hardware}")
                    appendLine("Android ${profile.androidVersion} (API ${profile.sdkInt}) • Build: ${profile.buildId}")
                    appendLine("Display hint: ${profile.resolutionPx} @ ${profile.densityDpi}dpi")
                    appendLine("Declared SoC/GPU metadata (simulated reference only): ${profile.socName} / ${profile.gpuRenderer}")
                    appendLine("Feature flags: ${profile.featureDeclarations.size}")
                    if (isS25Ultra) {
                        append("Galaxy S25 Ultra profile active (application-visible Build.* metadata only).")
                    }
                }.trim()
            )
        )
    }

    private fun buildNativeAndSensorChecks(
        context: Context,
        profile: DeviceProfile,
        installedNativeAbis: List<String>
    ): List<CompatCheckItem> {
        val hostAbis = Build.SUPPORTED_ABIS?.toList().orEmpty()
        val abiMatch = installedNativeAbis.isEmpty() || installedNativeAbis.any { it in hostAbis }
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensors = sm?.getSensorList(Sensor.TYPE_ALL).orEmpty()
        val hasAccel = sensors.any { it.type == Sensor.TYPE_ACCELEROMETER }
        val hasGyro = sensors.any { it.type == Sensor.TYPE_GYROSCOPE }

        return listOf(
            CompatCheckItem(
                id = "native_abi_compat",
                category = "Native Libraries",
                title = "ABI Compatibility",
                status = if (abiMatch) CompatStatus.PASS else CompatStatus.UNSUPPORTED,
                summary = if (installedNativeAbis.isEmpty()) "Host ABIs: ${hostAbis.joinToString()}" else "APK ABIs: ${installedNativeAbis.joinToString()}",
                details = "Physical host ABIs: ${hostAbis.joinToString()}.\nProfile declares: ${profile.supportedAbis.joinToString()}.\nNo ARM translation layer exists for incompatible ABIs."
            ),
            CompatCheckItem(
                id = "host_sensors",
                category = "Hardware Capabilities",
                title = "Physical Sensor Availability",
                status = if (hasAccel && hasGyro) CompatStatus.PASS else if (hasAccel) CompatStatus.PARTIAL else CompatStatus.UNSUPPORTED,
                summary = "${sensors.size} sensor(s) (Accel=$hasAccel, Gyro=$hasGyro)",
                details = "SecondSpace exposes genuine host sensors and never reports absent hardware sensors as physically present."
            )
        )
    }

    private fun buildPermissionChecks(context: Context): List<CompatCheckItem> {
        val keyPerms = listOf(
            HostPermissionInspector.PERM_CAMERA,
            HostPermissionInspector.PERM_RECORD_AUDIO,
            HostPermissionInspector.PERM_FINE_LOCATION,
            HostPermissionInspector.PERM_POST_NOTIFICATIONS,
            HostPermissionInspector.PERM_READ_MEDIA_IMAGES
        )
        return keyPerms.map { perm ->
            val state = HostPermissionInspector.checkHostPermissionState(context, perm)
            val status = when (state) {
                RealPermissionGrantState.GRANTED,
                RealPermissionGrantState.NOT_REQUIRED_ON_API -> CompatStatus.PASS
                RealPermissionGrantState.PARTIALLY_GRANTED -> CompatStatus.PARTIAL
                else -> CompatStatus.UNSUPPORTED
            }
            CompatCheckItem(
                id = "perm_${perm.substringAfterLast('.')}",
                category = "Permissions",
                title = HostPermissionInspector.getDisplayName(perm),
                status = status,
                summary = state.label,
                details = "Permission: $perm (real host Android OS state; never auto-granted)."
            )
        }
    }

    private fun buildSecurityLimitations(): List<CompatCheckItem> = listOf(
        CompatCheckItem(
            id = "sec_ids",
            category = "Security Limitations",
            title = "IMEI / IMSI / SIM / Phone Number / MAC",
            status = CompatStatus.UNSUPPORTED,
            summary = "Intentionally not spoofed or bypassed",
            details = "Respects Android security restrictions and privacy protections."
        ),
        CompatCheckItem(
            id = "sec_attestation",
            category = "Security Limitations",
            title = "Hardware Attestation / Play Integrity / Knox",
            status = CompatStatus.UNSUPPORTED,
            summary = "Protected by TEE / hardware keys",
            details = "Cannot be bypassed by user-space virtualization."
        ),
        CompatCheckItem(
            id = "sec_kernel_hw",
            category = "Security Limitations",
            title = "Physical CPU, GPU, Kernel & Native ABI",
            status = CompatStatus.UNSUPPORTED,
            summary = "Bound to physical host device",
            details = "Virtual profiles expose application-visible metadata only; they do not modify host silicon or firmware."
        )
    )

    fun exportAsText(report: CompatibilityReport): String = buildString {
        appendLine("=== SecondSpace Compatibility Report ===")
        appendLine("Generated: ${Date(report.generatedAtMillis)}")
        appendLine("Verdict — Samsung Camera: ${report.overallSamsungCameraVerdict.label}")
        appendLine("Totals: PASS=${report.passCount}, PARTIAL=${report.partialCount}, UNSUPPORTED=${report.unsupportedCount}")
        appendLine()
        fun section(title: String, items: List<CompatCheckItem>) {
            appendLine("--- $title ---")
            items.forEach {
                appendLine("[${it.status.label}] ${it.title}: ${it.summary}")
                if (it.details.isNotBlank()) appendLine("  ${it.details.replace("\n", "\n  ")}")
            }
            appendLine()
        }
        section("Physical Host", report.physicalHostSummary)
        section("Virtual Profile", report.virtualProfileSummary)
        section("Samsung Framework", report.samsungFrameworkChecks)
        section("Camera2 Bridge", report.cameraBridgeChecks)
        appendLine("--- Samsung Camera Modes ---")
        report.cameraModes.forEach {
            appendLine("[${it.status.label}] ${it.modeName}: ${it.reason}")
        }
        appendLine()
        section("Native & Sensors", report.nativeLibraryChecks)
        section("Permissions", report.permissionChecks)
        section("Security Limitations", report.securityLimitations)
        appendLine("--- Provider Init ---")
        appendLine(report.lastProviderInitSummary)
        appendLine()
        appendLine("--- Last Crash ---")
        appendLine(report.lastCrashSummary)
    }
}
