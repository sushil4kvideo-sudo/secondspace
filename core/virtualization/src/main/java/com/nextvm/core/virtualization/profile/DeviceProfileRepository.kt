package com.nextvm.core.virtualization.profile

import android.content.Context
import android.os.Build
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.reflect.TypeToken
import com.nextvm.core.model.DeviceProfile
import com.nextvm.core.model.DeviceProfileCatalog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import timber.log.Timber
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Persists custom virtual device profiles and the user's default profile selection.
 */
@Singleton
class DeviceProfileRepository @Inject constructor() {

    companion object {
        private const val TAG = "DeviceProfileRepo"
        private const val PREFS_NAME = "nextvm_device_profiles"
        private const val KEY_DEFAULT_PROFILE_ID = "default_profile_id"
        const val HOST_ORIGINAL_ID = "host_original"
    }

    private val gson: Gson = GsonBuilder().setPrettyPrinting().create()

    private val _customProfiles = MutableStateFlow<List<DeviceProfile>>(emptyList())
    val customProfiles: StateFlow<List<DeviceProfile>> = _customProfiles.asStateFlow()

    private val _defaultProfileId = MutableStateFlow(HOST_ORIGINAL_ID)
    val defaultProfileId: StateFlow<String> = _defaultProfileId.asStateFlow()

    @Volatile
    private var storageFile: File? = null

    @Volatile
    private var appContext: Context? = null

    fun initialize(context: Context) {
        val ctx = context.applicationContext
        appContext = ctx
        val dir = File(ctx.filesDir, "virtual/profiles").apply { mkdirs() }
        storageFile = File(dir, "custom_profiles.json")
        val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        _defaultProfileId.value = prefs.getString(KEY_DEFAULT_PROFILE_ID, HOST_ORIGINAL_ID) ?: HOST_ORIGINAL_ID
        loadFromDisk()
    }

    fun getHostOriginalProfile(): DeviceProfile {
        val metrics = appContext?.resources?.displayMetrics
        return DeviceProfile(
            id = HOST_ORIGINAL_ID,
            name = "Host Original (${Build.MODEL})",
            manufacturer = Build.MANUFACTURER ?: "Android",
            brand = Build.BRAND ?: "Android",
            model = Build.MODEL ?: "Device",
            device = Build.DEVICE ?: "generic",
            product = Build.PRODUCT ?: "generic",
            board = Build.BOARD ?: "generic",
            hardware = Build.HARDWARE ?: "generic",
            buildId = Build.ID ?: "UNKNOWN",
            fingerprint = Build.FINGERPRINT ?: "unknown",
            androidVersion = Build.VERSION.RELEASE ?: "14",
            sdkInt = Build.VERSION.SDK_INT,
            securityPatch = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) Build.VERSION.SECURITY_PATCH else "",
            resolutionPx = "${metrics?.widthPixels ?: 1080} × ${metrics?.heightPixels ?: 2400}",
            densityDpi = metrics?.densityDpi ?: 420,
            socName = Build.HARDWARE ?: "Host SoC",
            category = "Host",
            verifiedSource = "Actual physical device values",
            isCustom = false
        )
    }

    fun getAllProfiles(): List<DeviceProfile> {
        return listOf(getHostOriginalProfile()) + _customProfiles.value + DeviceProfileCatalog.VERIFIED_PRESETS
    }

    fun findProfileById(id: String?): DeviceProfile? {
        if (id.isNullOrBlank() || id == HOST_ORIGINAL_ID) return getHostOriginalProfile()
        return _customProfiles.value.firstOrNull { it.id == id }
            ?: DeviceProfileCatalog.VERIFIED_PRESETS.firstOrNull { it.id == id }
    }

    fun getDefaultProfile(): DeviceProfile {
        return findProfileById(_defaultProfileId.value) ?: getHostOriginalProfile()
    }

    fun setDefaultProfileId(profileId: String) {
        _defaultProfileId.value = profileId
        appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            ?.edit()
            ?.putString(KEY_DEFAULT_PROFILE_ID, profileId)
            ?.apply()
    }

    fun saveCustomProfile(profile: DeviceProfile): DeviceProfile {
        val clean = profile.copy(
            id = profile.id.ifBlank { "custom_${UUID.randomUUID().toString().take(8)}" },
            isCustom = true,
            verifiedSource = profile.verifiedSource.ifBlank { "User custom profile" }
        )
        val current = _customProfiles.value.toMutableList()
        val idx = current.indexOfFirst { it.id == clean.id }
        if (idx >= 0) current[idx] = clean else current.add(0, clean)
        _customProfiles.value = current
        persistToDisk()
        return clean
    }

    fun duplicateProfile(source: DeviceProfile): DeviceProfile {
        val copy = source.copy(
            id = "custom_${UUID.randomUUID().toString().take(8)}",
            name = "${source.name} (Copy)",
            isCustom = true,
            verifiedSource = "Duplicated from ${source.name}"
        )
        return saveCustomProfile(copy)
    }

    fun deleteCustomProfile(id: String) {
        _customProfiles.value = _customProfiles.value.filterNot { it.id == id }
        if (_defaultProfileId.value == id) {
            setDefaultProfileId(HOST_ORIGINAL_ID)
        }
        persistToDisk()
    }

    fun exportProfileJson(profile: DeviceProfile): String = gson.toJson(profile)

    /**
     * Parses and validates a single profile JSON string, returning Result.
     */
    fun importProfileJson(json: String): Result<DeviceProfile> {
        return runCatching {
            val parsed = gson.fromJson(json, DeviceProfile::class.java)
                ?: error("JSON did not contain a valid DeviceProfile")
            require(parsed.name.isNotBlank()) { "Profile 'name' is required" }
            require(parsed.manufacturer.isNotBlank()) { "Profile 'manufacturer' is required" }
            require(parsed.model.isNotBlank()) { "Profile 'model' is required" }
            require(parsed.sdkInt in 21..40) { "Profile 'sdkInt' must be between 21 and 40" }
            saveCustomProfile(
                parsed.copy(
                    id = "custom_${UUID.randomUUID().toString().take(8)}",
                    isCustom = true,
                    verifiedSource = "Imported JSON"
                )
            )
        }
    }

    fun resetToHostOriginal() {
        setDefaultProfileId(HOST_ORIGINAL_ID)
    }

    private fun loadFromDisk() {
        val file = storageFile ?: return
        if (!file.exists()) return
        try {
            val type = object : TypeToken<List<DeviceProfile>>() {}.type
            val list: List<DeviceProfile> = gson.fromJson(file.readText(), type) ?: emptyList()
            _customProfiles.value = list
        } catch (e: Exception) {
            Timber.tag(TAG).w("Failed to load custom profiles: ${e.message}")
        }
    }

    private fun persistToDisk() {
        val file = storageFile ?: return
        try {
            file.writeText(gson.toJson(_customProfiles.value))
        } catch (e: Exception) {
            Timber.tag(TAG).w("Failed to persist custom profiles: ${e.message}")
        }
    }
}
