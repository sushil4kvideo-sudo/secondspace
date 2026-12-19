package com.nextvm.core.virtualization.samsung

import com.nextvm.core.model.CompatCheckItem
import com.nextvm.core.model.CompatStatus
import java.io.File
import java.util.zip.ZipFile
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Inspects guest APKs for Samsung-specific resource tables, assets, missing
 * split APKs, and obfuscated class dependencies (e.g., `U1.g` NoClassDefFoundError)
 * without fabricating missing proprietary Samsung resources.
 */
@Singleton
class SamsungResourceProvider @Inject constructor() {

    data class ApkSamsungAudit(
        val packageName: String,
        val isSamsungPackage: Boolean,
        val hasBaseResources: Boolean,
        val dexCount: Int,
        val detectedSplitHints: List<String>,
        val missingSharedLibraries: List<String>,
        val notes: List<String>
    )

    private val samsungSharedLibraries = listOf(
        "com.samsung.android.framework",
        "com.samsung.android.camera",
        "com.samsung.android.sep",
        "libsem_camera",
        "libsecimaging",
        "libDualCamBokeh"
    )

    fun auditApk(packageName: String, apkPaths: List<String>): ApkSamsungAudit {
        val isSamsungPkg = packageName.startsWith("com.sec.android.") ||
            packageName.startsWith("com.samsung.")

        var hasArsc = false
        var totalDex = 0
        val splitHints = mutableListOf<String>()
        val foundLibs = mutableSetOf<String>()
        val notes = mutableListOf<String>()

        for (path in apkPaths) {
            val file = File(path)
            if (!file.exists()) {
                notes.add("Missing APK file on disk: ${file.name}")
                continue
            }
            try {
                ZipFile(file).use { zip ->
                    val entries = zip.entries()
                    while (entries.hasMoreElements()) {
                        val name = entries.nextElement().name
                        when {
                            name == "resources.arsc" -> hasArsc = true
                            name.endsWith(".dex") && !name.contains("/") -> totalDex++
                            name.contains("samsung", ignoreCase = true) && name.endsWith(".so") -> {
                                foundLibs.add(name.substringAfterLast("/"))
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                notes.add("Failed to inspect ${file.name}: ${e.message}")
            }
        }

        if (isSamsungPkg && apkPaths.size == 1) {
            splitHints.add("Single APK supplied — Samsung apps often require config/feature split APKs (missing splits can cause NoClassDefFoundError such as U1.g).")
        }
        if (isSamsungPkg && totalDex <= 1) {
            notes.add("Only $totalDex dex file detected; verify no companion feature module splits were omitted.")
        }

        val missingShared = if (isSamsungPkg) {
            samsungSharedLibraries.filter { lib ->
                foundLibs.none { it.contains(lib.substringAfterLast('.'), ignoreCase = true) }
            }
        } else emptyList()

        return ApkSamsungAudit(
            packageName = packageName,
            isSamsungPackage = isSamsungPkg,
            hasBaseResources = hasArsc,
            dexCount = totalDex,
            detectedSplitHints = splitHints,
            missingSharedLibraries = missingShared,
            notes = notes
        )
    }

    fun toCompatCheckItem(audit: ApkSamsungAudit?): CompatCheckItem {
        if (audit == null) {
            return CompatCheckItem(
                id = "samsung_resources",
                category = "Samsung Resources",
                title = "Samsung Resource & Split Audit",
                status = CompatStatus.PARTIAL,
                summary = "No Samsung APK installed yet",
                details = "Install a Samsung APK (e.g. Samsung Camera) inside SecondSpace to inspect its dex count, resources.arsc, split APKs, and vendor library dependencies."
            )
        }
        val status = when {
            !audit.hasBaseResources -> CompatStatus.UNSUPPORTED
            audit.missingSharedLibraries.isNotEmpty() || audit.detectedSplitHints.isNotEmpty() -> CompatStatus.PARTIAL
            else -> CompatStatus.PASS
        }
        val summary = if (audit.isSamsungPackage) {
            "Dex: ${audit.dexCount} • ARSC: ${audit.hasBaseResources} • Missing vendor libs: ${audit.missingSharedLibraries.size}"
        } else {
            "Standard Android APK (dex=${audit.dexCount}, resources=${audit.hasBaseResources})"
        }
        val detailLines = buildList {
            add("Package: ${audit.packageName}")
            if (audit.detectedSplitHints.isNotEmpty()) addAll(audit.detectedSplitHints)
            if (audit.missingSharedLibraries.isNotEmpty()) {
                add("Host/APK missing Samsung vendor deps: ${audit.missingSharedLibraries.joinToString()}")
            }
            addAll(audit.notes)
        }.joinToString("\n")
        return CompatCheckItem(
            id = "samsung_resources",
            category = "Samsung Resources",
            title = "Samsung Resource & Split Audit",
            status = status,
            summary = summary,
            details = detailLines
        )
    }
}
