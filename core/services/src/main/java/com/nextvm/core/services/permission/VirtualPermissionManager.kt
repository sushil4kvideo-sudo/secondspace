package com.nextvm.core.services.permission

import android.Manifest
import android.app.AppOpsManager
import android.content.Context
import android.content.pm.PackageManager
import com.nextvm.core.common.AndroidCompat
import com.nextvm.core.common.HostPermissionInspector
import com.nextvm.core.model.GuestPermissionRequest
import com.nextvm.core.model.GuestPermissionResult
import com.nextvm.core.model.PermissionSupportStatus
import com.nextvm.core.model.RealPermissionGrantState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import timber.log.Timber
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import javax.inject.Inject
import javax.inject.Singleton

/**
 * VirtualPermissionManager — Real Host Android Permission Bridge.
 *
 * SecondSpace NEVER fakes permission grants. Every runtime or special permission
 * check for a guest instance reflects:
 *   1. The real host OS grant status (checked via HostPermissionInspector)
 *   2. Any explicit per-instance denial/override configured by the user
 *   3. Honest UNSUPPORTED status for system/signature-only Android permissions
 *
 * Guest requests flow through:
 *   Guest App → enqueueGuestPermissionRequest → pendingRequest StateFlow
 *   → SecondSpace Rationale Dialog → REAL OS Dialog / Settings Screen
 *   → submitHostPermissionResult → Exact host grant/denial stored per instanceId
 *   → Guest Permission Callback
 */
@Singleton
class VirtualPermissionManager @Inject constructor() {

    companion object {
        private const val TAG = "VPermissionMgr"

        const val APP_OP_ALLOWED = 0
        const val APP_OP_IGNORED = 1
        const val APP_OP_ERRORED = 2
        const val APP_OP_DEFAULT = 3

        val INSTALL_PERMISSIONS = HostPermissionInspector.INSTALL_TIME_NORMAL_PERMISSIONS
        val DANGEROUS_PERMISSIONS = HostPermissionInspector.RUNTIME_PERMISSIONS
        val SPECIAL_PERMISSIONS = HostPermissionInspector.SPECIAL_SETTINGS_PERMISSIONS

        val PERMISSION_GROUPS = mapOf(
            Manifest.permission.CAMERA to "android.permission-group.CAMERA",
            Manifest.permission.ACCESS_FINE_LOCATION to "android.permission-group.LOCATION",
            Manifest.permission.ACCESS_COARSE_LOCATION to "android.permission-group.LOCATION",
            "android.permission.ACCESS_BACKGROUND_LOCATION" to "android.permission-group.LOCATION",
            Manifest.permission.READ_CONTACTS to "android.permission-group.CONTACTS",
            Manifest.permission.WRITE_CONTACTS to "android.permission-group.CONTACTS",
            Manifest.permission.GET_ACCOUNTS to "android.permission-group.CONTACTS",
            Manifest.permission.READ_PHONE_STATE to "android.permission-group.PHONE",
            Manifest.permission.CALL_PHONE to "android.permission-group.PHONE",
            "android.permission.READ_PHONE_NUMBERS" to "android.permission-group.PHONE",
            Manifest.permission.READ_CALENDAR to "android.permission-group.CALENDAR",
            Manifest.permission.WRITE_CALENDAR to "android.permission-group.CALENDAR",
            Manifest.permission.READ_EXTERNAL_STORAGE to "android.permission-group.STORAGE",
            Manifest.permission.WRITE_EXTERNAL_STORAGE to "android.permission-group.STORAGE",
            "android.permission.READ_MEDIA_IMAGES" to "android.permission-group.READ_MEDIA_VISUAL",
            "android.permission.READ_MEDIA_VIDEO" to "android.permission-group.READ_MEDIA_VISUAL",
            "android.permission.READ_MEDIA_AUDIO" to "android.permission-group.READ_MEDIA_AURAL",
            "android.permission.READ_MEDIA_VISUAL_USER_SELECTED" to "android.permission-group.READ_MEDIA_VISUAL",
            Manifest.permission.RECORD_AUDIO to "android.permission-group.MICROPHONE",
            Manifest.permission.BODY_SENSORS to "android.permission-group.SENSORS",
            "android.permission.POST_NOTIFICATIONS" to "android.permission-group.NOTIFICATIONS",
            "android.permission.BLUETOOTH_SCAN" to "android.permission-group.NEARBY_DEVICES",
            "android.permission.BLUETOOTH_ADVERTISE" to "android.permission-group.NEARBY_DEVICES",
            "android.permission.BLUETOOTH_CONNECT" to "android.permission-group.NEARBY_DEVICES",
            "android.permission.NEARBY_WIFI_DEVICES" to "android.permission-group.NEARBY_DEVICES"
        )

        /** Maps common AppOpsManager integer op codes to their Android permission. */
        private fun permissionForAppOp(op: Int): String? = when (op) {
            AppOpsManager.OP_CAMERA -> Manifest.permission.CAMERA
            AppOpsManager.OP_RECORD_AUDIO -> Manifest.permission.RECORD_AUDIO
            AppOpsManager.OP_FINE_LOCATION -> Manifest.permission.ACCESS_FINE_LOCATION
            AppOpsManager.OP_COARSE_LOCATION -> Manifest.permission.ACCESS_COARSE_LOCATION
            AppOpsManager.OP_READ_CONTACTS -> Manifest.permission.READ_CONTACTS
            AppOpsManager.OP_WRITE_CONTACTS -> Manifest.permission.WRITE_CONTACTS
            AppOpsManager.OP_READ_CALENDAR -> Manifest.permission.READ_CALENDAR
            AppOpsManager.OP_WRITE_CALENDAR -> Manifest.permission.WRITE_CALENDAR
            AppOpsManager.OP_SYSTEM_ALERT_WINDOW -> Manifest.permission.SYSTEM_ALERT_WINDOW
            AppOpsManager.OP_WRITE_SETTINGS -> Manifest.permission.WRITE_SETTINGS
            AppOpsManager.OP_GET_USAGE_STATS -> HostPermissionInspector.PERM_PACKAGE_USAGE_STATS
            92 -> HostPermissionInspector.PERM_MANAGE_EXTERNAL_STORAGE // OP_MANAGE_EXTERNAL_STORAGE
            66 -> HostPermissionInspector.PERM_REQUEST_INSTALL_PACKAGES // OP_REQUEST_INSTALL_PACKAGES
            107 -> HostPermissionInspector.PERM_SCHEDULE_EXACT_ALARM // OP_SCHEDULE_EXACT_ALARM
            else -> null
        }

        private object AppOpsManager {
            const val OP_COARSE_LOCATION = 0
            const val OP_FINE_LOCATION = 1
            const val OP_READ_CONTACTS = 4
            const val OP_WRITE_CONTACTS = 5
            const val OP_READ_CALENDAR = 8
            const val OP_WRITE_CALENDAR = 9
            const val OP_WRITE_SETTINGS = 23
            const val OP_SYSTEM_ALERT_WINDOW = 24
            const val OP_CAMERA = 26
            const val OP_RECORD_AUDIO = 27
            const val OP_GET_USAGE_STATS = 43
        }
    }

    /**
     * Per-instance isolated permission state.
     */
    data class PermissionState(
        val instanceId: String,
        val packageName: String,
        val requestedPermissions: Set<String> = emptySet(),
        val realStates: ConcurrentHashMap<String, RealPermissionGrantState> = ConcurrentHashMap(),
        val permanentlyDenied: MutableSet<String> = ConcurrentHashMap.newKeySet(),
        val appOps: ConcurrentHashMap<Int, Int> = ConcurrentHashMap(),
        val overrides: ConcurrentHashMap<String, Boolean> = ConcurrentHashMap()
    )

    // Primary isolation map: instanceId -> PermissionState
    private val statesByInstance = ConcurrentHashMap<String, PermissionState>()

    // Convenience reverse index: packageName -> most recent instanceId
    private val defaultInstanceForPackage = ConcurrentHashMap<String, String>()

    // Queue for concurrent guest permission requests
    private val requestQueue = ConcurrentLinkedQueue<GuestPermissionRequest>()
    private val pendingCallbacks = ConcurrentHashMap<String, (GuestPermissionResult) -> Unit>()

    private val _pendingRequest = MutableStateFlow<GuestPermissionRequest?>(null)
    val pendingRequest: StateFlow<GuestPermissionRequest?> = _pendingRequest.asStateFlow()

    private val _lastResult = MutableStateFlow<GuestPermissionResult?>(null)
    val lastResult: StateFlow<GuestPermissionResult?> = _lastResult.asStateFlow()

    private val _permissionVersion = MutableStateFlow(0L)
    val permissionVersion: StateFlow<Long> = _permissionVersion.asStateFlow()

    @Volatile
    private var appContext: Context? = null

    fun initialize(context: Context) {
        appContext = context.applicationContext
        syncAllWithHost(context.applicationContext)
        Timber.tag(TAG).i("VirtualPermissionManager initialized in REAL host-bridge mode")
    }

    /**
     * Initialize isolated permission state for a virtual instance.
     * NEVER auto-grants dangerous or special permissions — queries the real host OS.
     */
    fun initializePermissions(
        packageName: String,
        requestedPermissions: List<String>,
        overrides: Map<String, Boolean> = emptyMap(),
        instanceId: String = packageName
    ) {
        val state = PermissionState(
            instanceId = instanceId,
            packageName = packageName,
            requestedPermissions = requestedPermissions.toSet()
        )
        state.overrides.putAll(overrides)

        val ctx = appContext
        for (perm in requestedPermissions) {
            val hostState = if (ctx != null) {
                HostPermissionInspector.checkHostPermissionState(ctx, perm)
            } else {
                when (HostPermissionInspector.classify(perm)) {
                    PermissionSupportStatus.UNSUPPORTED_SYSTEM_ONLY -> RealPermissionGrantState.UNSUPPORTED
                    PermissionSupportStatus.NOT_APPLICABLE_API -> RealPermissionGrantState.NOT_REQUIRED_ON_API
                    else -> RealPermissionGrantState.DENIED
                }
            }
            state.realStates[perm] = hostState
        }

        statesByInstance[instanceId] = state
        defaultInstanceForPackage[packageName] = instanceId
        _permissionVersion.value++

        val granted = state.realStates.values.count { it == RealPermissionGrantState.GRANTED }
        Timber.tag(TAG).i(
            "Initialized REAL permissions for $packageName ($instanceId): " +
                "$granted/${requestedPermissions.size} granted on host"
        )
    }

    /**
     * Check permission strictly against the REAL host OS and per-instance deny override.
     * An override can DENY a host-granted permission for an instance, but can NEVER fake-grant
     * a permission that the physical host Android device has NOT granted.
     */
    fun checkPermission(
        packageName: String,
        permission: String,
        instanceId: String? = null
    ): Int {
        // Unsupported system/signature permissions are NEVER granted
        val classification = HostPermissionInspector.classify(permission)
        if (classification == PermissionSupportStatus.UNSUPPORTED_SYSTEM_ONLY) {
            return PackageManager.PERMISSION_DENIED
        }

        val state = resolveState(packageName, instanceId)

        // Explicit per-instance DENY override takes priority (isolation)
        if (state != null && state.overrides[permission] == false) {
            return PackageManager.PERMISSION_DENIED
        }

        val ctx = appContext
        if (ctx != null) {
            val realState = HostPermissionInspector.checkHostPermissionState(ctx, permission)
            if (state != null) {
                state.realStates[permission] = if (realState == RealPermissionGrantState.DENIED &&
                    permission in state.permanentlyDenied
                ) {
                    RealPermissionGrantState.PERMANENTLY_DENIED
                } else {
                    realState
                }
            }
            return when (realState) {
                RealPermissionGrantState.GRANTED,
                RealPermissionGrantState.NOT_REQUIRED_ON_API -> PackageManager.PERMISSION_GRANTED
                // Partial access is valid for selected media / coarse location queries;
                // exact fine location / full media permission still returns DENIED.
                RealPermissionGrantState.PARTIALLY_GRANTED -> {
                    if (permission == HostPermissionInspector.PERM_READ_MEDIA_VISUAL_USER_SELECTED) {
                        PackageManager.PERMISSION_GRANTED
                    } else {
                        PackageManager.PERMISSION_DENIED
                    }
                }
                RealPermissionGrantState.DENIED,
                RealPermissionGrantState.PERMANENTLY_DENIED,
                RealPermissionGrantState.UNSUPPORTED -> PackageManager.PERMISSION_DENIED
            }
        }

        // Fallback when Context not initialized (e.g. unit tests)
        val cached = state?.realStates?.get(permission)
        return if (cached == RealPermissionGrantState.GRANTED ||
            cached == RealPermissionGrantState.NOT_REQUIRED_ON_API
        ) {
            PackageManager.PERMISSION_GRANTED
        } else {
            PackageManager.PERMISSION_DENIED
        }
    }

    /**
     * Pure/direct state update used by unit tests and real host callback submission.
     */
    fun recordHostPermissionState(
        instanceId: String,
        permission: String,
        realState: RealPermissionGrantState
    ) {
        val state = statesByInstance[instanceId] ?: return
        state.realStates[permission] = realState
        if (realState == RealPermissionGrantState.PERMANENTLY_DENIED) {
            state.permanentlyDenied.add(permission)
        } else if (realState == RealPermissionGrantState.GRANTED ||
            realState == RealPermissionGrantState.PARTIALLY_GRANTED
        ) {
            state.permanentlyDenied.remove(permission)
        }
        _permissionVersion.value++
    }

    /**
     * Enqueue a guest permission request to show the SecondSpace rationale popup
     * followed by the REAL Android OS permission dialog or Settings screen.
     */
    fun enqueueGuestPermissionRequest(
        instanceId: String,
        packageName: String,
        appName: String,
        permissions: List<String>,
        rationale: String = "",
        onResult: ((GuestPermissionResult) -> Unit)? = null
    ): GuestPermissionRequest {
        val cleanPerms = permissions.distinct().filter { it.isNotBlank() }
        val request = GuestPermissionRequest(
            requestId = UUID.randomUUID().toString(),
            instanceId = instanceId,
            packageName = packageName,
            appName = appName,
            permissions = cleanPerms,
            rationale = rationale
        )

        if (onResult != null) {
            pendingCallbacks[request.requestId] = onResult
        }

        synchronized(this) {
            if (_pendingRequest.value == null) {
                _pendingRequest.value = request
            } else {
                requestQueue.add(request)
            }
        }
        Timber.tag(TAG).i(
            "Enqueued REAL permission request ${request.requestId} for $packageName ($instanceId): $cleanPerms"
        )
        return request
    }

    /**
     * Submit the exact REAL Android host decision back to the requesting guest instance.
     */
    fun submitHostPermissionResult(
        requestId: String,
        results: Map<String, RealPermissionGrantState>,
        permanentlyDeniedPermissions: Set<String> = emptySet()
    ) {
        val active = _pendingRequest.value
        val instanceId = if (active?.requestId == requestId) active.instanceId else ""
        val packageName = if (active?.requestId == requestId) active.packageName else ""

        if (instanceId.isNotEmpty()) {
            val state = statesByInstance[instanceId]
            if (state != null) {
                for ((perm, grantState) in results) {
                    val effectiveState = if (perm in permanentlyDeniedPermissions &&
                        grantState == RealPermissionGrantState.DENIED
                    ) {
                        RealPermissionGrantState.PERMANENTLY_DENIED
                    } else {
                        grantState
                    }
                    state.realStates[perm] = effectiveState
                    if (effectiveState == RealPermissionGrantState.PERMANENTLY_DENIED) {
                        state.permanentlyDenied.add(perm)
                    } else if (effectiveState == RealPermissionGrantState.GRANTED ||
                        effectiveState == RealPermissionGrantState.PARTIALLY_GRANTED
                    ) {
                        state.permanentlyDenied.remove(perm)
                        // Clear explicit deny override ONLY when the user explicitly authorizes it here
                        if (state.overrides[perm] == false) {
                            state.overrides.remove(perm)
                        }
                    }
                }
            }
        }

        val result = GuestPermissionResult(
            requestId = requestId,
            instanceId = instanceId,
            packageName = packageName,
            results = results,
            permanentlyDeniedPermissions = permanentlyDeniedPermissions
        )
        _lastResult.value = result
        _permissionVersion.value++

        pendingCallbacks.remove(requestId)?.invoke(result)

        synchronized(this) {
            if (_pendingRequest.value?.requestId == requestId) {
                _pendingRequest.value = requestQueue.poll()
            }
        }
        Timber.tag(TAG).i("Submitted host permission result for $packageName ($instanceId): $results")
    }

    /**
     * Dismiss the active rationale dialog as user-denied without launching OS dialog.
     */
    fun denyActiveRequest(requestId: String) {
        val active = _pendingRequest.value ?: return
        if (active.requestId != requestId) return
        val deniedMap = active.permissions.associateWith { perm ->
            if (HostPermissionInspector.classify(perm) == PermissionSupportStatus.UNSUPPORTED_SYSTEM_ONLY) {
                RealPermissionGrantState.UNSUPPORTED
            } else {
                RealPermissionGrantState.DENIED
            }
        }
        submitHostPermissionResult(requestId, deniedMap)
    }

    /**
     * Re-sync a specific instance against real host OS permission state (e.g. onResume).
     */
    fun syncWithHostPermissions(context: Context, instanceId: String) {
        appContext = context.applicationContext
        val state = statesByInstance[instanceId] ?: return
        for (perm in state.requestedPermissions) {
            val hostState = HostPermissionInspector.checkHostPermissionState(context, perm)
            state.realStates[perm] = if (hostState == RealPermissionGrantState.DENIED &&
                perm in state.permanentlyDenied
            ) {
                RealPermissionGrantState.PERMANENTLY_DENIED
            } else {
                hostState
            }
            if (hostState == RealPermissionGrantState.GRANTED ||
                hostState == RealPermissionGrantState.PARTIALLY_GRANTED
            ) {
                state.permanentlyDenied.remove(perm)
            }
        }
        _permissionVersion.value++
    }

    fun syncAllWithHost(context: Context) {
        appContext = context.applicationContext
        for (instanceId in statesByInstance.keys) {
            syncWithHostPermissions(context, instanceId)
        }
    }

    /**
     * Explicitly deny (isolate) a permission for a single guest instance.
     * Note: setting `granted = true` only clears an instance deny block — it NEVER
     * fakes a host OS grant.
     */
    fun setInstanceOverride(instanceId: String, permission: String, allowIfHostGranted: Boolean) {
        val state = statesByInstance[instanceId] ?: return
        if (allowIfHostGranted) {
            state.overrides.remove(permission)
        } else {
            state.overrides[permission] = false
        }
        _permissionVersion.value++
    }

    fun applyOverrides(packageName: String, overrides: Map<String, Boolean>, instanceId: String? = null) {
        val state = resolveState(packageName, instanceId) ?: return
        for ((perm, allowed) in overrides) {
            if (!allowed) {
                state.overrides[perm] = false
            } else {
                state.overrides.remove(perm)
            }
        }
        _permissionVersion.value++
    }

    fun revokePermission(packageName: String, permission: String, instanceId: String? = null): Boolean {
        val state = resolveState(packageName, instanceId) ?: return false
        state.overrides[permission] = false
        _permissionVersion.value++
        return true
    }

    fun isPermanentlyDenied(packageName: String, permission: String, instanceId: String? = null): Boolean {
        val state = resolveState(packageName, instanceId) ?: return false
        return permission in state.permanentlyDenied
    }

    fun getPermissionSnapshot(instanceId: String): Map<String, RealPermissionGrantState> {
        val state = statesByInstance[instanceId] ?: return emptyMap()
        return state.realStates.toMap()
    }

    fun getGrantedPermissions(packageName: String, instanceId: String? = null): Set<String> {
        val state = resolveState(packageName, instanceId) ?: return emptySet()
        return state.requestedPermissions.filter {
            checkPermission(packageName, it, state.instanceId) == PackageManager.PERMISSION_GRANTED
        }.toSet()
    }

    fun getDeniedPermissions(packageName: String, instanceId: String? = null): Set<String> {
        val state = resolveState(packageName, instanceId) ?: return emptySet()
        return state.requestedPermissions - getGrantedPermissions(packageName, state.instanceId)
    }

    fun getRequestedPermissions(packageName: String, instanceId: String? = null): Set<String> {
        return resolveState(packageName, instanceId)?.requestedPermissions ?: emptySet()
    }

    fun getUngrantedDangerousPermissions(packageName: String, instanceId: String? = null): List<String> {
        val state = resolveState(packageName, instanceId) ?: return emptyList()
        return state.requestedPermissions
            .filter { HostPermissionInspector.classify(it) == PermissionSupportStatus.RUNTIME_SUPPORTED }
            .filter { checkPermission(packageName, it, state.instanceId) != PackageManager.PERMISSION_GRANTED }
            .filter { it !in state.permanentlyDenied }
    }

    fun getPermissionGroup(permission: String): String? = PERMISSION_GROUPS[permission]
    fun isPermissionDangerous(permission: String): Boolean = permission in DANGEROUS_PERMISSIONS
    fun isPermissionSpecial(permission: String): Boolean = permission in SPECIAL_PERMISSIONS

    // ---------- AppOps (Real Host-Backed) ----------

    fun checkAppOp(packageName: String, op: Int, instanceId: String? = null): Int {
        val state = resolveState(packageName, instanceId)
        val explicit = state?.appOps?.get(op)
        if (explicit != null) return explicit

        val perm = permissionForAppOp(op) ?: return APP_OP_DEFAULT
        return if (checkPermission(packageName, perm, state?.instanceId) == PackageManager.PERMISSION_GRANTED) {
            APP_OP_ALLOWED
        } else {
            APP_OP_IGNORED
        }
    }

    fun setAppOp(packageName: String, op: Int, mode: Int, instanceId: String? = null) {
        resolveState(packageName, instanceId)?.appOps?.set(op, mode)
    }

    fun noteOp(packageName: String, op: Int, instanceId: String? = null): Int {
        return checkAppOp(packageName, op, instanceId)
    }

    // ---------- Version-Specific Checks ----------

    fun hasBackgroundLocationPermission(packageName: String, instanceId: String? = null): Boolean {
        if (!AndroidCompat.isAtLeastQ) return true
        return checkPermission(packageName, "android.permission.ACCESS_BACKGROUND_LOCATION", instanceId) ==
            PackageManager.PERMISSION_GRANTED
    }

    fun hasNotificationPermission(packageName: String, instanceId: String? = null): Boolean {
        if (!AndroidCompat.isAtLeastT) return true
        return checkPermission(packageName, "android.permission.POST_NOTIFICATIONS", instanceId) ==
            PackageManager.PERMISSION_GRANTED
    }

    fun hasBluetoothPermission(packageName: String, instanceId: String? = null): Boolean {
        if (!AndroidCompat.isAtLeastS) return true
        return checkPermission(packageName, "android.permission.BLUETOOTH_SCAN", instanceId) ==
            PackageManager.PERMISSION_GRANTED ||
            checkPermission(packageName, "android.permission.BLUETOOTH_CONNECT", instanceId) ==
            PackageManager.PERMISSION_GRANTED
    }

    // ---------- Cleanup ----------

    fun removeInstance(instanceId: String) {
        val removed = statesByInstance.remove(instanceId)
        if (removed != null && defaultInstanceForPackage[removed.packageName] == instanceId) {
            val next = statesByInstance.values.firstOrNull { it.packageName == removed.packageName }
            if (next != null) {
                defaultInstanceForPackage[removed.packageName] = next.instanceId
            } else {
                defaultInstanceForPackage.remove(removed.packageName)
            }
        }
        _permissionVersion.value++
    }

    fun removePackage(packageName: String) {
        val matching = statesByInstance.values.filter { it.packageName == packageName }.map { it.instanceId }
        matching.forEach { statesByInstance.remove(it) }
        defaultInstanceForPackage.remove(packageName)
        _permissionVersion.value++
    }

    fun clearAll() {
        statesByInstance.clear()
        defaultInstanceForPackage.clear()
        requestQueue.clear()
        pendingCallbacks.clear()
        _pendingRequest.value = null
        _permissionVersion.value++
    }

    fun getPermissionSummary(packageName: String, instanceId: String? = null): String {
        val state = resolveState(packageName, instanceId)
            ?: return "No permission state for $packageName"
        val granted = getGrantedPermissions(packageName, state.instanceId).size
        val unsupported = state.requestedPermissions.count {
            HostPermissionInspector.classify(it) == PermissionSupportStatus.UNSUPPORTED_SYSTEM_ONLY
        }
        return buildString {
            appendLine("Permission bridge state for $packageName (${state.instanceId}):")
            appendLine("  Requested: ${state.requestedPermissions.size}")
            appendLine("  Host-granted: $granted")
            appendLine("  Denied/pending: ${state.requestedPermissions.size - granted - unsupported}")
            appendLine("  Permanently denied: ${state.permanentlyDenied.size}")
            appendLine("  Unsupported system-only: $unsupported")
        }
    }

    private fun resolveState(packageName: String, instanceId: String?): PermissionState? {
        if (!instanceId.isNullOrBlank()) {
            statesByInstance[instanceId]?.let { return it }
        }
        val indexedId = defaultInstanceForPackage[packageName]
        if (indexedId != null) {
            statesByInstance[indexedId]?.let { return it }
        }
        return statesByInstance[packageName]
    }
}
