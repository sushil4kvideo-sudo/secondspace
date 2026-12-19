package com.nextvm.core.virtualization.samsung

import com.nextvm.core.model.CompatCheckItem
import com.nextvm.core.model.CompatStatus
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Tracks Samsung-specific system service compatibility honestly.
 * Never fabricates fake binder stubs claiming proprietary One UI services are present.
 */
@Singleton
class SamsungServiceManager @Inject constructor() {

    data class ServiceCompatStatus(
        val serviceName: String,
        val status: CompatStatus,
        val description: String
    )

    private val trackedServices = listOf(
        ServiceCompatStatus(
            serviceName = "camera (standard Camera2)",
            status = CompatStatus.PASS,
            description = "Bridged to real physical Android Camera2 hardware on the host device."
        ),
        ServiceCompatStatus(
            serviceName = "sec_floating_feature",
            status = CompatStatus.PARTIAL,
            description = "Backed by validated app-private floating_feature.xml generated from the active profile."
        ),
        ServiceCompatStatus(
            serviceName = "media.camera.samsung / SEP Camera",
            status = CompatStatus.UNSUPPORTED,
            description = "Proprietary Samsung Camera HAL & system binder service not present on non-Samsung host firmware."
        ),
        ServiceCompatStatus(
            serviceName = "sem_perf / DVFS / mDNIe",
            status = CompatStatus.UNSUPPORTED,
            description = "Hardware-tied Samsung display/performance firmware services cannot be virtualized."
        ),
        ServiceCompatStatus(
            serviceName = "Samsung Account / Knox / Attestation",
            status = CompatStatus.UNSUPPORTED,
            description = "Requires hardware-backed Knox TEE / signed One UI system apps; never bypassed or spoofed."
        )
    )

    fun isHostSamsungFrameworkPresent(): Boolean {
        return try {
            Class.forName("com.samsung.android.feature.SemFloatingFeature")
            true
        } catch (_: ClassNotFoundException) {
            false
        }
    }

    fun getTrackedServices(): List<ServiceCompatStatus> = trackedServices

    fun toCompatCheckItems(): List<CompatCheckItem> {
        val hostHasSem = isHostSamsungFrameworkPresent()
        val items = mutableListOf(
            CompatCheckItem(
                id = "samsung_host_framework",
                category = "Samsung Services",
                title = "Host One UI / SEM Framework",
                status = if (hostHasSem) CompatStatus.PASS else CompatStatus.UNSUPPORTED,
                summary = if (hostHasSem) "Native Samsung framework classes detected" else "Absent on host ROM (expected on Motorola/AOSP)",
                details = if (hostHasSem) {
                    "com.samsung.android.feature.SemFloatingFeature is present on the host bootclasspath."
                } else {
                    "SecondSpace cannot fabricate proprietary One UI framework JARs; standard apps work normally and Camera2 uses real host cameras."
                }
            )
        )
        trackedServices.forEachIndexed { idx, svc ->
            items.add(
                CompatCheckItem(
                    id = "samsung_svc_$idx",
                    category = "Samsung Services",
                    title = svc.serviceName,
                    status = svc.status,
                    summary = svc.status.label,
                    details = svc.description
                )
            )
        }
        return items
    }
}
