package com.nextvm.core.model

/**
 * Honest classification of how Android handles delegation of a permission
 * through the SecondSpace host application.
 */
enum class PermissionSupportStatus(val label: String) {
    RUNTIME_SUPPORTED("Runtime OS Dialog"),
    SPECIAL_SETTINGS("Android Settings Screen"),
    NORMAL_INSTALL_TIME("Normal / Install-Time"),
    NOT_APPLICABLE_API("Not Applicable on API"),
    UNSUPPORTED_SYSTEM_ONLY("Unsupported by Android")
}

/**
 * Real host-delegated permission state for a single permission.
 */
enum class RealPermissionGrantState(val label: String) {
    GRANTED("Granted"),
    PARTIALLY_GRANTED("Partial / Selected Access"),
    DENIED("Denied"),
    PERMANENTLY_DENIED("Denied (Don't Ask Again)"),
    NOT_REQUIRED_ON_API("Not Required on API"),
    UNSUPPORTED("Unsupported by OS")
}

/**
 * Summary item displayed in Permission Bridge UI and rationale popups.
 */
data class PermissionBridgeEntry(
    val permission: String,
    val displayName: String,
    val category: String,
    val description: String,
    val supportStatus: PermissionSupportStatus,
    val hostState: RealPermissionGrantState,
    val apiNote: String = ""
)

/**
 * Pending permission request raised by a guest app instance to be fulfilled
 * by the REAL host Android runtime permission dialog or Settings screen.
 */
data class GuestPermissionRequest(
    val requestId: String,
    val instanceId: String,
    val packageName: String,
    val appName: String,
    val permissions: List<String>,
    val rationale: String,
    val isSpecialPermission: Boolean = false,
    val specialSettingsAction: String? = null,
    val unsupportedPermissions: List<String> = emptyList(),
    val createdAtMillis: Long = System.currentTimeMillis()
)

/**
 * Outcome returned from the host Android OS back to the requesting guest instance.
 */
data class GuestPermissionResult(
    val requestId: String,
    val instanceId: String,
    val packageName: String,
    val results: Map<String, RealPermissionGrantState>,
    val permanentlyDeniedPermissions: Set<String> = emptySet(),
    val timestampMillis: Long = System.currentTimeMillis()
) {
    val allGranted: Boolean
        get() = results.isNotEmpty() && results.values.all {
            it == RealPermissionGrantState.GRANTED || it == RealPermissionGrantState.PARTIALLY_GRANTED
        }

    val anyGranted: Boolean
        get() = results.values.any {
            it == RealPermissionGrantState.GRANTED || it == RealPermissionGrantState.PARTIALLY_GRANTED
        }
}
