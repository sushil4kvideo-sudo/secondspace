package com.nextvm.core.hook

import android.os.Build
import com.nextvm.core.common.removeFinalModifier
import com.nextvm.core.model.DeviceProfile
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * IdentitySpoofingEngine — Controlled virtual device compatibility profiles.
 *
 * Strictly scoped to legitimate guest-visible compatibility fields:
 *   - Build.BRAND, MANUFACTURER, MODEL, DEVICE, PRODUCT, BOARD, HARDWARE, FINGERPRINT, DISPLAY, ID
 *   - Build.VERSION.RELEASE, INCREMENTAL, CODENAME, BASE_OS, SECURITY_PATCH
 *   - Display / locale / timezone metadata carried on the active profile
 *
 * Explicitly DOES NOT spoof restricted or sensitive hardware/security identifiers:
 *   - NO IMEI, IMSI, phone number, SIM serial (ICCID)
 *   - NO Wi-Fi / Bluetooth MAC address
 *   - NO Build.SERIAL
 *   - NO hardware attestation, keystore, Widevine DRM, or Play Integrity claims
 */
@Singleton
class IdentitySpoofingEngine @Inject constructor(
    private val hookEngine: HookEngine
) {
    companion object {
        private const val TAG = "IdentitySpoof"

        private val BUILD_FIELDS = listOf(
            "BRAND", "MANUFACTURER", "MODEL", "DEVICE", "PRODUCT",
            "BOARD", "HARDWARE", "FINGERPRINT", "DISPLAY", "ID",
            "TAGS", "TYPE"
        )

        private val VERSION_FIELDS = listOf(
            "RELEASE", "INCREMENTAL", "CODENAME", "BASE_OS", "SECURITY_PATCH"
        )

        val IMMUTABLE_HOST_LIMITATIONS = listOf(
            "Physical CPU architecture, core count, and clock speeds",
            "Physical GPU hardware, Vulkan/OpenGL ES driver, and shaders",
            "Linux kernel version, SELinux policy, and device drivers",
            "Supported native ABIs (e.g. arm64-v8a / armeabi-v7a)",
            "Physical sensors (camera optics, gyroscope, barometer, NFC, biometrics)",
            "IMEI, IMSI, phone number, SIM ICCID, MAC address, and Build.SERIAL",
            "Hardware-backed attestation, Play Integrity, SafetyNet, and DRM level"
        )
    }

    private var initialized = false

    fun initialize() {
        if (initialized) return
        initialized = true
        Timber.tag(TAG).i("IdentitySpoofingEngine initialized (controlled Build compatibility mode)")
    }

    private val appliedInstances = mutableMapOf<String, SpoofState>()
    private var originalBuildValues: Map<String, Any?> = emptyMap()
    private var originalVersionValues: Map<String, Any?> = emptyMap()
    private var isProfileApplied = false

    /**
     * Apply legitimate Build.* compatibility fields for a guest instance BEFORE Application.onCreate().
     */
    fun applyDeviceProfile(profile: DeviceProfile, instanceId: String) {
        Timber.tag(TAG).i("Applying controlled profile '${profile.name}' for instance: $instanceId")

        if (!isProfileApplied) {
            backupOriginalValues()
        }

        val modifiedFields = mutableListOf<String>()
        modifiedFields.addAll(applyBuildFields(profile))
        modifiedFields.addAll(applyBuildVersionFields(profile))

        appliedInstances[instanceId] = SpoofState(
            profile = profile,
            appliedAt = System.currentTimeMillis(),
            appliedFields = modifiedFields
        )
        isProfileApplied = true
        Timber.tag(TAG).i("Applied ${modifiedFields.size} guest-visible Build fields for $instanceId")
    }

    fun applyBuildFields(profile: DeviceProfile): List<String> {
        val buildClass = Build::class.java
        val fieldMap = linkedMapOf(
            "BRAND" to profile.brand,
            "MANUFACTURER" to profile.manufacturer,
            "MODEL" to profile.model,
            "DEVICE" to profile.device,
            "PRODUCT" to profile.product,
            "BOARD" to profile.board,
            "HARDWARE" to profile.hardware,
            "FINGERPRINT" to profile.fingerprint,
            "DISPLAY" to profile.buildId,
            "ID" to profile.buildId,
            "TAGS" to "release-keys",
            "TYPE" to "user"
        )

        val applied = mutableListOf<String>()
        for ((fieldName, value) in fieldMap) {
            if (value.isNotBlank() && setStaticStringField(buildClass, fieldName, value)) {
                applied.add("Build.$fieldName")
            }
        }
        return applied
    }

    fun applyBuildVersionFields(profile: DeviceProfile): List<String> {
        val versionClass = Build.VERSION::class.java
        val securityPatch = profile.securityPatch.ifBlank { extractSecurityPatch(profile.buildId) }
        val stringFields = linkedMapOf(
            "RELEASE" to profile.androidVersion,
            "INCREMENTAL" to extractIncremental(profile.buildId),
            "CODENAME" to "REL",
            "BASE_OS" to "",
            "SECURITY_PATCH" to securityPatch
        )

        val applied = mutableListOf<String>()
        for ((fieldName, value) in stringFields) {
            if (value.isNotEmpty() && setStaticStringField(versionClass, fieldName, value)) {
                applied.add("Build.VERSION.$fieldName")
            }
        }
        return applied
    }

    /**
     * Returns an honest capability report showing what this profile adjusts vs. what stays host-real.
     */
    fun getHonestCapabilityReport(profile: DeviceProfile): DeviceProfileCapabilityReport {
        val applied = listOf(
            "Build.MANUFACTURER → ${profile.manufacturer}",
            "Build.BRAND → ${profile.brand}",
            "Build.MODEL → ${profile.model}",
            "Build.DEVICE / PRODUCT → ${profile.device} / ${profile.product}",
            "Build.BOARD / HARDWARE → ${profile.board} / ${profile.hardware}",
            "Build.FINGERPRINT → ${profile.fingerprint}",
            "Build.VERSION.RELEASE → ${profile.androidVersion}",
            "Build.VERSION.SECURITY_PATCH → ${profile.securityPatch.ifBlank { extractSecurityPatch(profile.buildId) }}",
            "Display / locale metadata hint → ${profile.resolutionPx} @ ${profile.densityDpi}dpi, ${profile.locale}"
        )
        return DeviceProfileCapabilityReport(
            profileName = profile.name,
            appliedGuestVisibleFields = applied,
            immutableHostProperties = IMMUTABLE_HOST_LIMITATIONS
        )
    }

    fun resetAllSpoofing() {
        if (!isProfileApplied) return

        val buildClass = Build::class.java
        for ((fieldName, value) in originalBuildValues) {
            try {
                val field = buildClass.getDeclaredField(fieldName)
                field.isAccessible = true
                removeFinalModifier(field)
                field.set(null, value)
            } catch (e: Exception) {
                Timber.tag(TAG).w("Failed to restore Build.$fieldName: ${e.message}")
            }
        }

        val versionClass = Build.VERSION::class.java
        for ((fieldName, value) in originalVersionValues) {
            try {
                val field = versionClass.getDeclaredField(fieldName)
                field.isAccessible = true
                removeFinalModifier(field)
                field.set(null, value)
            } catch (e: Exception) {
                Timber.tag(TAG).w("Failed to restore Build.VERSION.$fieldName: ${e.message}")
            }
        }

        hookEngine.unhookAll()
        appliedInstances.clear()
        isProfileApplied = false
        Timber.tag(TAG).i("Restored original host Build values")
    }

    fun resetSpoofingForInstance(instanceId: String) {
        appliedInstances.remove(instanceId)
        if (appliedInstances.isEmpty()) {
            resetAllSpoofing()
        }
    }

    fun getSpoofState(instanceId: String): SpoofState? = appliedInstances[instanceId]
    fun countSpoofedFields(): Int = appliedInstances.values.sumOf { it.appliedFields.size }
    fun isAnySpoofingActive(): Boolean = isProfileApplied

    private fun backupOriginalValues() {
        val buildClass = Build::class.java
        val buildBackup = mutableMapOf<String, Any?>()
        for (fieldName in BUILD_FIELDS) {
            try {
                val field = buildClass.getDeclaredField(fieldName)
                field.isAccessible = true
                buildBackup[fieldName] = field.get(null)
            } catch (_: Exception) {
            }
        }
        originalBuildValues = buildBackup

        val versionClass = Build.VERSION::class.java
        val versionBackup = mutableMapOf<String, Any?>()
        for (fieldName in VERSION_FIELDS) {
            try {
                val field = versionClass.getDeclaredField(fieldName)
                field.isAccessible = true
                versionBackup[fieldName] = field.get(null)
            } catch (_: Exception) {
            }
        }
        originalVersionValues = versionBackup
    }

    private fun setStaticStringField(clazz: Class<*>, fieldName: String, value: String): Boolean {
        return try {
            val field = clazz.getDeclaredField(fieldName)
            field.isAccessible = true
            removeFinalModifier(field)
            field.set(null, value)
            true
        } catch (e: Exception) {
            Timber.tag(TAG).w("Failed to set $fieldName: ${e.message}")
            false
        }
    }

    private fun extractIncremental(buildId: String): String {
        return buildId.replace(".", "").takeLast(8)
    }

    private fun extractSecurityPatch(buildId: String): String {
        val match = Regex("(\\d{6})").find(buildId)
        if (match != null) {
            val d = match.value
            return "20${d.take(2)}-${d.substring(2, 4)}-${d.substring(4, 6)}"
        }
        return "2025-03-01"
    }
}

data class SpoofState(
    val profile: DeviceProfile,
    val appliedAt: Long,
    val appliedFields: List<String> = emptyList()
)

data class DeviceProfileCapabilityReport(
    val profileName: String,
    val appliedGuestVisibleFields: List<String>,
    val immutableHostProperties: List<String>
)
