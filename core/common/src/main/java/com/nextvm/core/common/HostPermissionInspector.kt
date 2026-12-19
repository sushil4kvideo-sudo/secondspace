package com.nextvm.core.common

import android.Manifest
import android.app.AlarmManager
import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Process
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.nextvm.core.model.PermissionBridgeEntry
import com.nextvm.core.model.PermissionSupportStatus
import com.nextvm.core.model.RealPermissionGrantState

/**
 * Inspects REAL Android host permission state with API-level awareness.
 *
 * SecondSpace never fakes permission grants. This utility is the single source
 * of truth for checking whether a requested guest permission is actually granted
 * on the physical host device, classifying how it must be requested, and building
 * the real OS Settings Intent for special permissions.
 */
object HostPermissionInspector {

    const val PERM_CAMERA = Manifest.permission.CAMERA
    const val PERM_RECORD_AUDIO = Manifest.permission.RECORD_AUDIO
    const val PERM_FINE_LOCATION = Manifest.permission.ACCESS_FINE_LOCATION
    const val PERM_COARSE_LOCATION = Manifest.permission.ACCESS_COARSE_LOCATION
    const val PERM_BACKGROUND_LOCATION = "android.permission.ACCESS_BACKGROUND_LOCATION"
    const val PERM_READ_CONTACTS = Manifest.permission.READ_CONTACTS
    const val PERM_WRITE_CONTACTS = Manifest.permission.WRITE_CONTACTS
    const val PERM_READ_CALENDAR = Manifest.permission.READ_CALENDAR
    const val PERM_WRITE_CALENDAR = Manifest.permission.WRITE_CALENDAR
    const val PERM_READ_PHONE_STATE = Manifest.permission.READ_PHONE_STATE
    const val PERM_POST_NOTIFICATIONS = "android.permission.POST_NOTIFICATIONS"
    const val PERM_READ_MEDIA_IMAGES = "android.permission.READ_MEDIA_IMAGES"
    const val PERM_READ_MEDIA_VIDEO = "android.permission.READ_MEDIA_VIDEO"
    const val PERM_READ_MEDIA_AUDIO = "android.permission.READ_MEDIA_AUDIO"
    const val PERM_READ_MEDIA_VISUAL_USER_SELECTED = "android.permission.READ_MEDIA_VISUAL_USER_SELECTED"
    const val PERM_READ_EXTERNAL_STORAGE = Manifest.permission.READ_EXTERNAL_STORAGE
    const val PERM_WRITE_EXTERNAL_STORAGE = Manifest.permission.WRITE_EXTERNAL_STORAGE
    const val PERM_BLUETOOTH_SCAN = "android.permission.BLUETOOTH_SCAN"
    const val PERM_BLUETOOTH_CONNECT = "android.permission.BLUETOOTH_CONNECT"
    const val PERM_BLUETOOTH_ADVERTISE = "android.permission.BLUETOOTH_ADVERTISE"
    const val PERM_NEARBY_WIFI_DEVICES = "android.permission.NEARBY_WIFI_DEVICES"
    const val PERM_BODY_SENSORS = Manifest.permission.BODY_SENSORS
    const val PERM_ACTIVITY_RECOGNITION = "android.permission.ACTIVITY_RECOGNITION"

    // Special settings permissions
    const val PERM_SYSTEM_ALERT_WINDOW = Manifest.permission.SYSTEM_ALERT_WINDOW
    const val PERM_MANAGE_EXTERNAL_STORAGE = "android.permission.MANAGE_EXTERNAL_STORAGE"
    const val PERM_WRITE_SETTINGS = Manifest.permission.WRITE_SETTINGS
    const val PERM_BIND_NOTIFICATION_LISTENER = "android.permission.BIND_NOTIFICATION_LISTENER_SERVICE"
    const val PERM_PACKAGE_USAGE_STATS = "android.permission.PACKAGE_USAGE_STATS"
    const val PERM_REQUEST_INSTALL_PACKAGES = "android.permission.REQUEST_INSTALL_PACKAGES"
    const val PERM_SCHEDULE_EXACT_ALARM = "android.permission.SCHEDULE_EXACT_ALARM"

    /**
     * Permissions that Android reserves for system/signature/privileged apps and
     * cannot be delegated through a non-root host launcher.
     */
    val UNSUPPORTED_SYSTEM_PERMISSIONS = setOf(
        "android.permission.READ_PRIVILEGED_PHONE_STATE",
        "android.permission.INSTALL_PACKAGES",
        "android.permission.DELETE_PACKAGES",
        "android.permission.WRITE_SECURE_SETTINGS",
        "android.permission.MODIFY_PHONE_STATE",
        "android.permission.READ_LOGS",
        "android.permission.DUMP",
        "android.permission.INTERACT_ACROSS_USERS",
        "android.permission.INTERACT_ACROSS_USERS_FULL",
        "android.permission.MANAGE_USERS",
        "android.permission.REAL_GET_TASKS",
        "android.permission.SYSTEM_CAMERA",
        "android.permission.CAPTURE_AUDIO_OUTPUT",
        "android.permission.BROADCAST_SMS",
        "android.permission.MASTER_CLEAR",
        "android.permission.REBOOT",
        "android.permission.SHUTDOWN",
        "android.permission.INJECT_EVENTS",
        "android.permission.DEVICE_POWER",
        "android.permission.BIND_DEVICE_ADMIN",
        "android.permission.MANAGE_DEVICE_ADMINS",
        "android.permission.QUERY_ALL_PACKAGES_PRIVILEGED"
    )

    val SPECIAL_SETTINGS_PERMISSIONS = setOf(
        PERM_SYSTEM_ALERT_WINDOW,
        PERM_MANAGE_EXTERNAL_STORAGE,
        PERM_WRITE_SETTINGS,
        PERM_BIND_NOTIFICATION_LISTENER,
        PERM_PACKAGE_USAGE_STATS,
        PERM_REQUEST_INSTALL_PACKAGES,
        PERM_SCHEDULE_EXACT_ALARM
    )

    val INSTALL_TIME_NORMAL_PERMISSIONS = setOf(
        Manifest.permission.INTERNET,
        Manifest.permission.ACCESS_NETWORK_STATE,
        Manifest.permission.ACCESS_WIFI_STATE,
        Manifest.permission.CHANGE_NETWORK_STATE,
        Manifest.permission.CHANGE_WIFI_STATE,
        Manifest.permission.WAKE_LOCK,
        Manifest.permission.RECEIVE_BOOT_COMPLETED,
        Manifest.permission.VIBRATE,
        Manifest.permission.SET_ALARM,
        Manifest.permission.FOREGROUND_SERVICE,
        "android.permission.FOREGROUND_SERVICE_SPECIAL_USE",
        "android.permission.FOREGROUND_SERVICE_DATA_SYNC",
        "android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK"
    )

    val RUNTIME_PERMISSIONS = setOf(
        PERM_CAMERA,
        PERM_RECORD_AUDIO,
        PERM_FINE_LOCATION,
        PERM_COARSE_LOCATION,
        PERM_BACKGROUND_LOCATION,
        PERM_READ_CONTACTS,
        PERM_WRITE_CONTACTS,
        Manifest.permission.GET_ACCOUNTS,
        PERM_READ_CALENDAR,
        PERM_WRITE_CALENDAR,
        PERM_READ_PHONE_STATE,
        Manifest.permission.CALL_PHONE,
        "android.permission.READ_PHONE_NUMBERS",
        PERM_POST_NOTIFICATIONS,
        PERM_READ_MEDIA_IMAGES,
        PERM_READ_MEDIA_VIDEO,
        PERM_READ_MEDIA_AUDIO,
        PERM_READ_MEDIA_VISUAL_USER_SELECTED,
        PERM_READ_EXTERNAL_STORAGE,
        PERM_WRITE_EXTERNAL_STORAGE,
        PERM_BLUETOOTH_SCAN,
        PERM_BLUETOOTH_CONNECT,
        PERM_BLUETOOTH_ADVERTISE,
        PERM_NEARBY_WIFI_DEVICES,
        PERM_BODY_SENSORS,
        PERM_ACTIVITY_RECOGNITION
    )

    /**
     * Pure classification logic (safe for JVM unit tests without Android Context).
     */
    fun classify(permission: String, sdkInt: Int = Build.VERSION.SDK_INT): PermissionSupportStatus {
        return when {
            permission in UNSUPPORTED_SYSTEM_PERMISSIONS ->
                PermissionSupportStatus.UNSUPPORTED_SYSTEM_ONLY
            permission in SPECIAL_SETTINGS_PERMISSIONS ->
                PermissionSupportStatus.SPECIAL_SETTINGS
            permission in INSTALL_TIME_NORMAL_PERMISSIONS ->
                PermissionSupportStatus.NORMAL_INSTALL_TIME
            permission == PERM_POST_NOTIFICATIONS && sdkInt < Build.VERSION_CODES.TIRAMISU ->
                PermissionSupportStatus.NORMAL_INSTALL_TIME
            permission == PERM_READ_MEDIA_VISUAL_USER_SELECTED && sdkInt < Build.VERSION_CODES.UPSIDE_DOWN_CAKE ->
                PermissionSupportStatus.NOT_APPLICABLE_API
            (permission == PERM_READ_MEDIA_IMAGES ||
                permission == PERM_READ_MEDIA_VIDEO ||
                permission == PERM_READ_MEDIA_AUDIO) && sdkInt < Build.VERSION_CODES.TIRAMISU ->
                PermissionSupportStatus.NOT_APPLICABLE_API
            (permission == PERM_READ_EXTERNAL_STORAGE ||
                permission == PERM_WRITE_EXTERNAL_STORAGE) && sdkInt >= Build.VERSION_CODES.TIRAMISU ->
                PermissionSupportStatus.NOT_APPLICABLE_API
            (permission == PERM_BLUETOOTH_SCAN ||
                permission == PERM_BLUETOOTH_CONNECT ||
                permission == PERM_BLUETOOTH_ADVERTISE) && sdkInt < Build.VERSION_CODES.S ->
                PermissionSupportStatus.NORMAL_INSTALL_TIME
            permission == PERM_NEARBY_WIFI_DEVICES && sdkInt < Build.VERSION_CODES.TIRAMISU ->
                PermissionSupportStatus.NOT_APPLICABLE_API
            permission == PERM_BACKGROUND_LOCATION && sdkInt < Build.VERSION_CODES.Q ->
                PermissionSupportStatus.NOT_APPLICABLE_API
            permission == PERM_ACTIVITY_RECOGNITION && sdkInt < Build.VERSION_CODES.Q ->
                PermissionSupportStatus.NOT_APPLICABLE_API
            permission in RUNTIME_PERMISSIONS ->
                PermissionSupportStatus.RUNTIME_SUPPORTED
            else ->
                PermissionSupportStatus.UNSUPPORTED_SYSTEM_ONLY
        }
    }

    /**
     * Checks the REAL host grant state for any Android permission.
     */
    fun checkHostPermissionState(context: Context, permission: String): RealPermissionGrantState {
        val status = classify(permission)
        return when (status) {
            PermissionSupportStatus.UNSUPPORTED_SYSTEM_ONLY ->
                RealPermissionGrantState.UNSUPPORTED
            PermissionSupportStatus.NOT_APPLICABLE_API ->
                RealPermissionGrantState.NOT_REQUIRED_ON_API
            PermissionSupportStatus.NORMAL_INSTALL_TIME ->
                if (ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED) {
                    RealPermissionGrantState.GRANTED
                } else {
                    RealPermissionGrantState.DENIED
                }
            PermissionSupportStatus.SPECIAL_SETTINGS ->
                if (isSpecialPermissionGranted(context, permission)) {
                    RealPermissionGrantState.GRANTED
                } else {
                    RealPermissionGrantState.DENIED
                }
            PermissionSupportStatus.RUNTIME_SUPPORTED ->
                checkRuntimePermissionWithPartialSupport(context, permission)
        }
    }

    private fun checkRuntimePermissionWithPartialSupport(
        context: Context,
        permission: String
    ): RealPermissionGrantState {
        val directGranted = ContextCompat.checkSelfPermission(
            context, permission
        ) == PackageManager.PERMISSION_GRANTED

        if (directGranted) {
            return if (permission == PERM_POST_NOTIFICATIONS &&
                !NotificationManagerCompat.from(context).areNotificationsEnabled()
            ) {
                RealPermissionGrantState.DENIED
            } else {
                RealPermissionGrantState.GRANTED
            }
        }

        // Android 14+ (API 34) selected-photo partial access
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
            (permission == PERM_READ_MEDIA_IMAGES || permission == PERM_READ_MEDIA_VIDEO)
        ) {
            val selectedGranted = ContextCompat.checkSelfPermission(
                context, PERM_READ_MEDIA_VISUAL_USER_SELECTED
            ) == PackageManager.PERMISSION_GRANTED
            if (selectedGranted) {
                return RealPermissionGrantState.PARTIALLY_GRANTED
            }
        }

        // Coarse granted when fine requested => partial location
        if (permission == PERM_FINE_LOCATION) {
            val coarseGranted = ContextCompat.checkSelfPermission(
                context, PERM_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
            if (coarseGranted) {
                return RealPermissionGrantState.PARTIALLY_GRANTED
            }
        }

        return RealPermissionGrantState.DENIED
    }

    fun isHostPermissionEffectivelyGranted(context: Context, permission: String): Boolean {
        return when (checkHostPermissionState(context, permission)) {
            RealPermissionGrantState.GRANTED,
            RealPermissionGrantState.PARTIALLY_GRANTED,
            RealPermissionGrantState.NOT_REQUIRED_ON_API -> true
            RealPermissionGrantState.DENIED,
            RealPermissionGrantState.PERMANENTLY_DENIED,
            RealPermissionGrantState.UNSUPPORTED -> false
        }
    }

    fun isSpecialPermissionGranted(context: Context, permission: String): Boolean {
        return try {
            when (permission) {
                PERM_SYSTEM_ALERT_WINDOW ->
                    Settings.canDrawOverlays(context)
                PERM_WRITE_SETTINGS ->
                    Settings.System.canWrite(context)
                PERM_MANAGE_EXTERNAL_STORAGE ->
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        Environment.isExternalStorageManager()
                    } else {
                        ContextCompat.checkSelfPermission(
                            context, PERM_WRITE_EXTERNAL_STORAGE
                        ) == PackageManager.PERMISSION_GRANTED
                    }
                PERM_REQUEST_INSTALL_PACKAGES ->
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        context.packageManager.canRequestPackageInstalls()
                    } else true
                PERM_SCHEDULE_EXACT_ALARM ->
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
                        am?.canScheduleExactAlarms() == true
                    } else true
                PERM_PACKAGE_USAGE_STATS -> {
                    val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager
                        ?: return false
                    val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        appOps.unsafeCheckOpNoThrow(
                            AppOpsManager.OPSTR_GET_USAGE_STATS,
                            Process.myUid(),
                            context.packageName
                        )
                    } else {
                        @Suppress("DEPRECATION")
                        appOps.checkOpNoThrow(
                            AppOpsManager.OPSTR_GET_USAGE_STATS,
                            Process.myUid(),
                            context.packageName
                        )
                    }
                    mode == AppOpsManager.MODE_ALLOWED
                }
                PERM_BIND_NOTIFICATION_LISTENER -> {
                    val enabled = Settings.Secure.getString(
                        context.contentResolver,
                        "enabled_notification_listeners"
                    ) ?: return false
                    enabled.contains(context.packageName)
                }
                else -> false
            }
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Build the real physical Android Settings Intent for a special permission.
     */
    fun buildSpecialSettingsIntent(context: Context, permission: String): Intent? {
        val pkgUri = Uri.parse("package:${context.packageName}")
        return when (permission) {
            PERM_SYSTEM_ALERT_WINDOW ->
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, pkgUri)
            PERM_WRITE_SETTINGS ->
                Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, pkgUri)
            PERM_MANAGE_EXTERNAL_STORAGE ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, pkgUri)
                } else {
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkgUri)
                }
            PERM_REQUEST_INSTALL_PACKAGES ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, pkgUri)
                } else null
            PERM_SCHEDULE_EXACT_ALARM ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, pkgUri)
                } else null
            PERM_PACKAGE_USAGE_STATS ->
                Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
            PERM_BIND_NOTIFICATION_LISTENER ->
                Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            PERM_BACKGROUND_LOCATION ->
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkgUri)
            else ->
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkgUri)
        }?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun getDisplayName(permission: String): String = when (permission) {
        PERM_CAMERA -> "Camera"
        PERM_RECORD_AUDIO -> "Microphone"
        PERM_FINE_LOCATION -> "Precise Location"
        PERM_COARSE_LOCATION -> "Approximate Location"
        PERM_BACKGROUND_LOCATION -> "Background Location"
        PERM_READ_CONTACTS -> "Read Contacts"
        PERM_WRITE_CONTACTS -> "Modify Contacts"
        PERM_READ_CALENDAR -> "Read Calendar"
        PERM_WRITE_CALENDAR -> "Modify Calendar"
        PERM_READ_PHONE_STATE -> "Phone State"
        PERM_POST_NOTIFICATIONS -> "Notifications"
        PERM_READ_MEDIA_IMAGES -> "Photos"
        PERM_READ_MEDIA_VIDEO -> "Videos"
        PERM_READ_MEDIA_AUDIO -> "Audio & Music"
        PERM_READ_MEDIA_VISUAL_USER_SELECTED -> "Selected Photos & Videos"
        PERM_READ_EXTERNAL_STORAGE -> "Legacy Storage (Read)"
        PERM_WRITE_EXTERNAL_STORAGE -> "Legacy Storage (Write)"
        PERM_BLUETOOTH_SCAN -> "Bluetooth Scan"
        PERM_BLUETOOTH_CONNECT -> "Bluetooth Connect"
        PERM_BLUETOOTH_ADVERTISE -> "Bluetooth Advertise"
        PERM_NEARBY_WIFI_DEVICES -> "Nearby Wi-Fi Devices"
        PERM_BODY_SENSORS -> "Body Sensors"
        PERM_ACTIVITY_RECOGNITION -> "Physical Activity"
        PERM_SYSTEM_ALERT_WINDOW -> "Display Over Other Apps"
        PERM_MANAGE_EXTERNAL_STORAGE -> "Manage All Files"
        PERM_WRITE_SETTINGS -> "Modify System Settings"
        PERM_BIND_NOTIFICATION_LISTENER -> "Notification Access"
        PERM_PACKAGE_USAGE_STATS -> "Usage Access"
        PERM_REQUEST_INSTALL_PACKAGES -> "Install Unknown Apps"
        PERM_SCHEDULE_EXACT_ALARM -> "Exact Alarms"
        else -> permission.substringAfterLast('.').replace('_', ' ')
            .lowercase().replaceFirstChar { it.uppercase() }
    }

    fun getCategory(permission: String): String = when (permission) {
        PERM_CAMERA -> "Camera"
        PERM_RECORD_AUDIO -> "Microphone"
        PERM_FINE_LOCATION, PERM_COARSE_LOCATION, PERM_BACKGROUND_LOCATION -> "Location"
        PERM_READ_CONTACTS, PERM_WRITE_CONTACTS, Manifest.permission.GET_ACCOUNTS -> "Contacts"
        PERM_READ_CALENDAR, PERM_WRITE_CALENDAR -> "Calendar"
        PERM_READ_PHONE_STATE, Manifest.permission.CALL_PHONE, "android.permission.READ_PHONE_NUMBERS" -> "Phone"
        PERM_POST_NOTIFICATIONS -> "Notifications"
        PERM_READ_MEDIA_IMAGES, PERM_READ_MEDIA_VIDEO, PERM_READ_MEDIA_AUDIO,
        PERM_READ_MEDIA_VISUAL_USER_SELECTED -> "Media & Photos"
        PERM_READ_EXTERNAL_STORAGE, PERM_WRITE_EXTERNAL_STORAGE, PERM_MANAGE_EXTERNAL_STORAGE -> "Storage"
        PERM_BLUETOOTH_SCAN, PERM_BLUETOOTH_CONNECT, PERM_BLUETOOTH_ADVERTISE,
        PERM_NEARBY_WIFI_DEVICES -> "Nearby Devices"
        PERM_BODY_SENSORS, PERM_ACTIVITY_RECOGNITION -> "Sensors"
        PERM_SYSTEM_ALERT_WINDOW, PERM_WRITE_SETTINGS, PERM_BIND_NOTIFICATION_LISTENER,
        PERM_PACKAGE_USAGE_STATS, PERM_REQUEST_INSTALL_PACKAGES, PERM_SCHEDULE_EXACT_ALARM -> "Special Access"
        else -> "System"
    }

    fun getDescription(permission: String): String = when (permission) {
        PERM_CAMERA -> "Take photos and record video through the physical camera."
        PERM_RECORD_AUDIO -> "Capture audio using the device microphone."
        PERM_FINE_LOCATION -> "Access precise GPS location on the host device."
        PERM_COARSE_LOCATION -> "Access approximate network-based location."
        PERM_BACKGROUND_LOCATION -> "Allow location access while apps run in the background (configured in Android Settings)."
        PERM_READ_CONTACTS -> "Read contacts stored on the physical device."
        PERM_WRITE_CONTACTS -> "Create or modify contacts on the physical device."
        PERM_READ_CALENDAR -> "Read calendar events."
        PERM_WRITE_CALENDAR -> "Add or edit calendar events."
        PERM_READ_PHONE_STATE -> "Read basic cellular/call state information (IMEI/serial stay restricted by Android)."
        PERM_POST_NOTIFICATIONS -> "Post real notifications from virtual apps (Android 13+)."
        PERM_READ_MEDIA_IMAGES -> "Access photos on device storage (Android 13+)."
        PERM_READ_MEDIA_VIDEO -> "Access videos on device storage (Android 13+)."
        PERM_READ_MEDIA_AUDIO -> "Access audio and music files (Android 13+)."
        PERM_READ_MEDIA_VISUAL_USER_SELECTED -> "Partial access to user-selected photos and videos (Android 14+)."
        PERM_READ_EXTERNAL_STORAGE, PERM_WRITE_EXTERNAL_STORAGE -> "Legacy shared storage access (Android 12 and below)."
        PERM_BLUETOOTH_SCAN, PERM_BLUETOOTH_CONNECT, PERM_BLUETOOTH_ADVERTISE -> "Discover and connect to nearby Bluetooth devices (Android 12+)."
        PERM_NEARBY_WIFI_DEVICES -> "Connect to nearby Wi-Fi devices without location (Android 13+)."
        PERM_SYSTEM_ALERT_WINDOW -> "Allow floating launcher bubble or guest overlay windows."
        PERM_MANAGE_EXTERNAL_STORAGE -> "Allow broad file management across shared storage."
        PERM_WRITE_SETTINGS -> "Modify system settings such as brightness or ringtone."
        PERM_BIND_NOTIFICATION_LISTENER -> "Read and mirror notifications (Android Settings toggle)."
        PERM_PACKAGE_USAGE_STATS -> "Inspect app usage statistics (Android Settings toggle)."
        PERM_REQUEST_INSTALL_PACKAGES -> "Allow installing APK packages inside SecondSpace."
        PERM_SCHEDULE_EXACT_ALARM -> "Schedule exact-time alarms and reminders."
        else -> if (permission in UNSUPPORTED_SYSTEM_PERMISSIONS) {
            "Protected Android system/signature permission. Non-root virtual spaces cannot grant or delegate this."
        } else {
            "Android permission requested by a virtual app."
        }
    }

    /**
     * Catalog of all delegatable + informative special/restricted permissions
     * shown in the Real Permission Bridge Settings screen.
     */
    fun buildBridgeEntries(context: Context): List<PermissionBridgeEntry> {
        val tracked = buildList {
            add(PERM_CAMERA)
            add(PERM_RECORD_AUDIO)
            add(PERM_FINE_LOCATION)
            add(PERM_COARSE_LOCATION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) add(PERM_BACKGROUND_LOCATION)
            add(PERM_READ_CONTACTS)
            add(PERM_READ_CALENDAR)
            add(PERM_READ_PHONE_STATE)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(PERM_POST_NOTIFICATIONS)
                add(PERM_READ_MEDIA_IMAGES)
                add(PERM_READ_MEDIA_VIDEO)
                add(PERM_READ_MEDIA_AUDIO)
                add(PERM_NEARBY_WIFI_DEVICES)
            } else {
                add(PERM_READ_EXTERNAL_STORAGE)
                add(PERM_WRITE_EXTERNAL_STORAGE)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                add(PERM_READ_MEDIA_VISUAL_USER_SELECTED)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(PERM_BLUETOOTH_SCAN)
                add(PERM_BLUETOOTH_CONNECT)
            }
            // Special Settings permissions
            add(PERM_SYSTEM_ALERT_WINDOW)
            add(PERM_MANAGE_EXTERNAL_STORAGE)
            add(PERM_WRITE_SETTINGS)
            add(PERM_REQUEST_INSTALL_PACKAGES)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(PERM_SCHEDULE_EXACT_ALARM)
            }
            add(PERM_PACKAGE_USAGE_STATS)
            add(PERM_BIND_NOTIFICATION_LISTENER)
            // Honest disclosure of non-delegatable system permissions
            add("android.permission.READ_PRIVILEGED_PHONE_STATE")
            add("android.permission.WRITE_SECURE_SETTINGS")
            add("android.permission.INSTALL_PACKAGES")
        }

        return tracked.map { perm ->
            PermissionBridgeEntry(
                permission = perm,
                displayName = getDisplayName(perm),
                category = getCategory(perm),
                description = getDescription(perm),
                supportStatus = classify(perm),
                hostState = checkHostPermissionState(context, perm)
            )
        }
    }
}
