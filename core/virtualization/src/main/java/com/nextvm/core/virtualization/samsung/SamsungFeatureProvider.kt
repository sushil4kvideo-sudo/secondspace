package com.nextvm.core.virtualization.samsung

import android.content.Context
import android.util.Xml
import com.nextvm.core.model.CompatCheckItem
import com.nextvm.core.model.CompatStatus
import com.nextvm.core.model.DeviceProfile
import org.xmlpull.v1.XmlPullParser
import timber.log.Timber
import java.io.File
import java.io.StringReader
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Provides a validated app-private `floating_feature.xml` derived from the active
 * virtual DeviceProfile, resolving the root cause of `"Feature file is not valid"`
 * errors when Samsung apps inspect floating features.
 */
@Singleton
class SamsungFeatureProvider @Inject constructor() {

    companion object {
        private const val TAG = "SamsungFeatureProvider"
        private const val FILE_NAME = "floating_feature.xml"
    }

    @Volatile
    private var featureFile: File? = null

    @Volatile
    private var activeFeatures: Map<String, String> = emptyMap()

    @Volatile
    private var lastValidationError: String? = null

    @Volatile
    private var isValidXml: Boolean = false

    fun initialize(context: Context, profile: DeviceProfile): File? {
        val dir = File(context.applicationContext.filesDir, "virtual/samsung").apply { mkdirs() }
        val target = File(dir, FILE_NAME)
        featureFile = target
        return writeFeaturesForProfile(profile, target)
    }

    fun updateProfile(profile: DeviceProfile): File? {
        val target = featureFile ?: return null
        return writeFeaturesForProfile(profile, target)
    }

    private fun writeFeaturesForProfile(profile: DeviceProfile, target: File): File? {
        val merged = linkedMapOf<String, String>().apply {
            put("SEC_FLOATING_FEATURE_FRAMEWORK_CONFIG_DEVICE_BRAND", profile.brand)
            put("SEC_FLOATING_FEATURE_FRAMEWORK_CONFIG_DEVICE_MODEL", profile.model)
            put("SEC_FLOATING_FEATURE_FRAMEWORK_CONFIG_ANDROID_VERSION", profile.androidVersion)
            put("SEC_FLOATING_FEATURE_FRAMEWORK_SUPPORT_ONEUI", if (profile.brand.equals("samsung", true)) "7.0" else "NONE")
            put("SEC_FLOATING_FEATURE_LCD_CONFIG_DENSITY", profile.densityDpi.toString())
            putAll(profile.featureDeclarations)
        }

        val xml = buildFloatingFeatureXml(merged)
        val validation = validateXml(xml)
        return if (validation == null) {
            try {
                target.writeText(xml)
                activeFeatures = merged
                isValidXml = true
                lastValidationError = null
                Timber.tag(TAG).i("Wrote validated floating_feature.xml (${merged.size} entries) for ${profile.name}")
                target
            } catch (e: Exception) {
                isValidXml = false
                lastValidationError = "Failed to write floating_feature.xml: ${e.message}"
                Timber.tag(TAG).e(e, lastValidationError)
                null
            }
        } else {
            isValidXml = false
            lastValidationError = validation
            Timber.tag(TAG).e("Generated floating_feature.xml failed validation: $validation")
            null
        }
    }

    fun getString(key: String, default: String = ""): String = activeFeatures[key] ?: default

    fun getBoolean(key: String, default: Boolean = false): Boolean {
        val value = activeFeatures[key] ?: return default
        return value.equals("TRUE", ignoreCase = true) || value == "1"
    }

    fun getInt(key: String, default: Int = 0): Int = activeFeatures[key]?.toIntOrNull() ?: default

    fun getAllFeatures(): Map<String, String> = activeFeatures.toMap()

    fun getFeatureFilePath(): String? = featureFile?.takeIf { it.exists() }?.absolutePath

    fun isFeatureFileValid(): Boolean = isValidXml && (featureFile?.exists() == true)

    fun toCompatCheckItem(): CompatCheckItem {
        val exists = featureFile?.exists() == true
        return when {
            isValidXml && exists -> CompatCheckItem(
                id = "samsung_floating_feature",
                category = "Samsung Framework",
                title = "Floating Feature XML",
                status = CompatStatus.PASS,
                summary = "Valid app-private XML (${activeFeatures.size} entries)",
                details = "Path: ${featureFile?.absolutePath}\nFixes 'Feature file is not valid' for compatibility probes. Does not alter /system/etc/floating_feature.xml on host."
            )
            else -> CompatCheckItem(
                id = "samsung_floating_feature",
                category = "Samsung Framework",
                title = "Floating Feature XML",
                status = CompatStatus.UNSUPPORTED,
                summary = "Validation failed",
                details = lastValidationError ?: "floating_feature.xml has not been generated yet.",
                remediation = "Re-initialize the Samsung Galaxy S25 Ultra profile in Device Profiles."
            )
        }
    }

    private fun buildFloatingFeatureXml(entries: Map<String, String>): String {
        return buildString {
            appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
            appendLine("<SecFloatingFeatureSet>")
            for ((rawKey, rawValue) in entries) {
                val safeTag = rawKey.replace(Regex("[^A-Za-z0-9_.-]"), "_")
                val safeVal = escapeXml(rawValue)
                appendLine("    <$safeTag>$safeVal</$safeTag>")
            }
            appendLine("</SecFloatingFeatureSet>")
        }
    }

    private fun validateXml(xml: String): String? {
        return try {
            val parser = Xml.newPullParser()
            parser.setInput(StringReader(xml))
            var event = parser.eventType
            var rootFound = false
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG && parser.name == "SecFloatingFeatureSet") {
                    rootFound = true
                }
                event = parser.next()
            }
            if (!rootFound) "Missing <SecFloatingFeatureSet> root element" else null
        } catch (e: Exception) {
            "XML parse error: ${e.message}"
        }
    }

    private fun escapeXml(value: String): String =
        value.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")
}
