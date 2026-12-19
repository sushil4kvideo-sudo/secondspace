package com.nextvm.core.model

/**
 * Lifecycle stage where a guest app failure or crash occurred.
 */
enum class CrashStage(val label: String) {
    BOOT_APPLICATION("Application Boot"),
    CONTENT_PROVIDER("ContentProvider Init"),
    ACTIVITY_LAUNCH("Activity Launch"),
    NATIVE_LOAD("Native Library Load"),
    NATIVE_CRASH("Native Crash / Signal"),
    ANR("App Not Responding (ANR)"),
    RUNTIME_UNCAUGHT("Runtime Uncaught"),
    HISTORICAL_PROCESS_EXIT("Historical Process Exit"),
    UNKNOWN("Unknown")
}

/**
 * Persistent diagnostic crash report captured for a virtual app instance.
 * Never logs passwords, auth tokens, cookies, or private user data.
 */
data class CrashReport(
    val id: String,
    val timestamp: Long,
    val instanceId: String,
    val packageName: String,
    val appName: String,
    val stage: CrashStage,
    val exceptionClass: String,
    val message: String,
    val rootCauseHint: String,
    val stackTrace: String,
    val processName: String = "",
    val androidSdkInt: Int = 0,
    val androidRelease: String = "",
    val hostDeviceModel: String = "",
    val virtualProfileName: String? = null,
    val precedingLogs: List<String> = emptyList()
)

/**
 * Cross-module callback interface for reporting guest crashes without circular dependencies.
 */
interface CrashReportSink {
    fun recordCrash(
        instanceId: String,
        packageName: String,
        appName: String,
        stage: CrashStage,
        exceptionClass: String,
        message: String,
        stackTrace: String,
        processName: String = ""
    )
}
