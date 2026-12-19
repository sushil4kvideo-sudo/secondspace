package com.nextvm.core.virtualization.diagnostics

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.nextvm.core.common.CrashLogBuffer
import com.nextvm.core.model.CrashReport
import com.nextvm.core.model.CrashReportSink
import com.nextvm.core.model.CrashStage
import com.nextvm.core.model.DeviceProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import timber.log.Timber
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Persistent crash detection, root-cause classification, redaction, and log storage.
 *
 * Stores reports in app-private `filesDir/virtual/diagnostics/crashes/` with automatic
 * rotation (max 50 reports / 5 MB) so it never blocks the UI thread or fills storage.
 */
@Singleton
class CrashDiagnosticsManager @Inject constructor() : CrashReportSink {

    companion object {
        private const val TAG = "CrashDiagnostics"
        private const val MAX_REPORTS = 50
        private const val MAX_TOTAL_BYTES = 5L * 1024L * 1024L
        private const val PREF_LAST_EXIT_CHECK = "last_exit_check_ts"
        private const val PREFS_NAME = "nextvm_diagnostics_prefs"

        /**
         * Pure classifier (safe for JVM unit tests).
         */
        fun classifyRootCause(exceptionClass: String, message: String, stage: CrashStage): String {
            val combined = "$exceptionClass $message".lowercase(Locale.US)
            return when {
                exceptionClass.contains("ClassNotFoundException") || combined.contains("didn't find class") ->
                    "Missing class or multidex/split-APK component not loaded by the virtual ClassLoader."
                exceptionClass.contains("NoClassDefFoundError") ->
                    "Required class definition or static initializer failed during guest app startup."
                exceptionClass.contains("UnsatisfiedLinkError") || combined.contains("dlopen failed") ->
                    "Native library (.so) missing, incompatible ABI, or failed linker namespace lookup."
                exceptionClass.contains("Resources\$NotFoundException") || combined.contains("resource id") ->
                    "Guest APK resources or split resource table could not be resolved."
                exceptionClass.contains("SecurityException") ->
                    "Android denied a protected permission, IPC calling package, or system-only capability."
                exceptionClass.contains("ClassCastException") && combined.contains("application") ->
                    "Guest code expected its custom Application subclass instead of the host/wrapper context."
                exceptionClass.contains("OutOfMemoryError") ->
                    "Guest app exceeded the available JVM heap memory inside the virtual process."
                combined.contains("sigabrt") || combined.contains("sigsegv") || stage == CrashStage.NATIVE_CRASH ->
                    "Native process abort/signal reported by Android. Detailed native symbols may be unavailable without OS tombstones."
                stage == CrashStage.ANR ->
                    "Guest app stopped responding on the main thread (ANR reported by Android)."
                stage == CrashStage.CONTENT_PROVIDER ->
                    "A guest ContentProvider (e.g. Startup/WorkManager/Firebase) failed during initialization."
                stage == CrashStage.BOOT_APPLICATION ->
                    "The guest Application.onCreate() or attachBaseContext() threw an uncaught exception."
                stage == CrashStage.ACTIVITY_LAUNCH ->
                    "Launching the guest Activity failed during class swap or lifecycle creation."
                else ->
                    "Uncaught exception occurred in the virtualized guest instance."
            }
        }
    }

    private val gson: Gson = GsonBuilder().setPrettyPrinting().create()
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _crashReports = MutableStateFlow<List<CrashReport>>(emptyList())
    val crashReports: StateFlow<List<CrashReport>> = _crashReports.asStateFlow()

    private val _activeCrash = MutableStateFlow<CrashReport?>(null)
    val activeCrash: StateFlow<CrashReport?> = _activeCrash.asStateFlow()

    @Volatile
    private var crashDir: File? = null

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var handlerInstalled = false

    @Volatile
    private var activeGuestContextProvider: (() -> Triple<String, String, String>?)? = null

    @Volatile
    private var activeProfileProvider: ((String) -> DeviceProfile?)? = null

    private val appNameLookup = java.util.concurrent.ConcurrentHashMap<String, String>()

    fun initialize(context: Context) {
        val ctx = context.applicationContext
        appContext = ctx
        crashDir = File(ctx.filesDir, "virtual/diagnostics/crashes").apply { mkdirs() }
        ioScope.launch {
            loadReportsFromDisk()
            checkHistoricalExitReasons(ctx)
        }
        Timber.tag(TAG).i("CrashDiagnosticsManager initialized at ${crashDir?.absolutePath}")
    }

    fun registerAppLabel(instanceId: String, appName: String) {
        appNameLookup[instanceId] = appName
    }

    fun setContextProviders(
        activeGuest: () -> Triple<String, String, String>?, // (instanceId, packageName, appName)
        profileForInstance: (String) -> DeviceProfile?
    ) {
        activeGuestContextProvider = activeGuest
        activeProfileProvider = profileForInstance
    }

    /**
     * Installs an uncaught exception handler that records sanitized crash details synchronously
     * to app-private disk before chaining to the previous handler.
     */
    fun installUncaughtExceptionHandler() {
        if (handlerInstalled) return
        handlerInstalled = true
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                val active = activeGuestContextProvider?.invoke()
                val processName = getCurrentProcessName()
                val isGuestProcess = processName.contains(":p")
                val instanceId = active?.first ?: if (isGuestProcess) processName else "host"
                val pkg = active?.second ?: appContext?.packageName ?: "unknown"
                val label = active?.third ?: if (isGuestProcess) "Virtual App ($processName)" else "SecondSpace"

                val report = buildReport(
                    instanceId = instanceId,
                    packageName = pkg,
                    appName = label,
                    stage = if (isGuestProcess) CrashStage.RUNTIME_UNCAUGHT else CrashStage.UNKNOWN,
                    throwable = throwable,
                    extraMessage = "Thread: ${thread.name}, Process: $processName"
                )
                persistReportSync(report)
            } catch (_: Exception) {
                // Never throw inside uncaught exception handler
            } finally {
                previous?.uncaughtException(thread, throwable)
            }
        }
    }

    override fun recordCrash(
        instanceId: String,
        packageName: String,
        appName: String,
        stage: CrashStage,
        exceptionClass: String,
        message: String,
        stackTrace: String,
        processName: String
    ) {
        val safeMsg = CrashLogBuffer.redactSensitive(message)
        val safeTrace = CrashLogBuffer.redactSensitive(stackTrace)
        val rootCause = classifyRootCause(exceptionClass, safeMsg, stage)
        val resolvedName = appName.ifBlank { appNameLookup[instanceId] ?: packageName }
        val profile = activeProfileProvider?.invoke(instanceId)
        val logs = CrashLogBuffer.snapshot(80)

        val report = CrashReport(
            id = UUID.randomUUID().toString(),
            timestamp = System.currentTimeMillis(),
            instanceId = instanceId,
            packageName = packageName,
            appName = resolvedName,
            stage = stage,
            exceptionClass = exceptionClass,
            message = safeMsg,
            rootCauseHint = rootCause,
            stackTrace = safeTrace,
            processName = processName.ifBlank { getCurrentProcessName() },
            androidSdkInt = Build.VERSION.SDK_INT,
            androidRelease = Build.VERSION.RELEASE ?: "unknown",
            hostDeviceModel = "${Build.MANUFACTURER} ${Build.MODEL}",
            virtualProfileName = profile?.name,
            precedingLogs = logs
        )

        recordAndPublish(report, showModal = true)
    }

    fun recordThrowable(
        instanceId: String,
        packageName: String,
        appName: String = "",
        stage: CrashStage,
        throwable: Throwable,
        showModal: Boolean = true
    ): CrashReport {
        val report = buildReport(
            instanceId = instanceId,
            packageName = packageName,
            appName = appName.ifBlank { appNameLookup[instanceId] ?: packageName },
            stage = stage,
            throwable = throwable
        )
        recordAndPublish(report, showModal = showModal)
        return report
    }

    /**
     * Checks Android 11+ (API 30) historical process exit reasons so SIGABRT/SIGSEGV/ANR/OOM
     * kills in guest `:p*` processes are surfaced honestly after restart.
     */
    fun checkHistoricalExitReasons(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        try {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val lastChecked = prefs.getLong(PREF_LAST_EXIT_CHECK, 0L)
            var newest = lastChecked

            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return
            val reasons = am.getHistoricalProcessExitReasons(context.packageName, 0, 12)
            for (info in reasons) {
                if (info.timestamp <= lastChecked) continue
                if (info.timestamp > newest) newest = info.timestamp

                val interesting = info.reason == ApplicationExitInfo.REASON_CRASH_NATIVE ||
                    info.reason == ApplicationExitInfo.REASON_CRASH ||
                    info.reason == ApplicationExitInfo.REASON_ANR ||
                    info.reason == ApplicationExitInfo.REASON_LOW_MEMORY ||
                    info.reason == ApplicationExitInfo.REASON_SIGNALED

                if (!interesting) continue
                if (!info.processName.contains(":p") && info.reason != ApplicationExitInfo.REASON_CRASH_NATIVE) {
                    continue
                }

                val stage = when (info.reason) {
                    ApplicationExitInfo.REASON_CRASH_NATIVE, ApplicationExitInfo.REASON_SIGNALED -> CrashStage.NATIVE_CRASH
                    ApplicationExitInfo.REASON_ANR -> CrashStage.ANR
                    else -> CrashStage.HISTORICAL_PROCESS_EXIT
                }
                val reasonLabel = exitReasonLabel(info.reason)
                val traceSnippet = try {
                    info.traceInputStream?.bufferedReader()?.use { it.readText().take(4000) }.orEmpty()
                } catch (_: Exception) {
                    ""
                }
                val description = buildString {
                    append(reasonLabel)
                    if (!info.description.isNullOrBlank()) append(": ${info.description}")
                    append(" (status=${info.status}, pss=${info.pss / 1024}MB)")
                }
                val note = if (traceSnippet.isBlank() && stage == CrashStage.NATIVE_CRASH) {
                    "NATIVE TRACE NOT PROVIDED BY ANDROID"
                } else {
                    traceSnippet
                }

                val report = CrashReport(
                    id = "exit-${info.pid}-${info.timestamp}",
                    timestamp = info.timestamp,
                    instanceId = info.processName.substringAfter(":", "unknown"),
                    packageName = context.packageName,
                    appName = "Process ${info.processName}",
                    stage = stage,
                    exceptionClass = reasonLabel,
                    message = CrashLogBuffer.redactSensitive(description),
                    rootCauseHint = classifyRootCause(reasonLabel, description, stage),
                    stackTrace = CrashLogBuffer.redactSensitive(note),
                    processName = info.processName,
                    androidSdkInt = Build.VERSION.SDK_INT,
                    androidRelease = Build.VERSION.RELEASE ?: "unknown",
                    hostDeviceModel = "${Build.MANUFACTURER} ${Build.MODEL}",
                    precedingLogs = emptyList()
                )
                recordAndPublish(report, showModal = false)
            }
            if (newest > lastChecked) {
                prefs.edit().putLong(PREF_LAST_EXIT_CHECK, newest).apply()
            }
        } catch (e: Exception) {
            Timber.tag(TAG).w("Historical exit reason check failed: ${e.message}")
        }
    }

    fun dismissActiveCrash() {
        _activeCrash.value = null
    }

    fun deleteReport(id: String) {
        val current = _crashReports.value
        _crashReports.value = current.filterNot { it.id == id }
        if (_activeCrash.value?.id == id) _activeCrash.value = null
        ioScope.launch {
            crashDir?.let { File(it, "$id.json").delete() }
        }
    }

    fun clearOldReports(olderThanDays: Int = 7) {
        val cutoff = System.currentTimeMillis() - olderThanDays * 24L * 60L * 60L * 1000L
        val keep = _crashReports.value.filter { it.timestamp >= cutoff }
        val remove = _crashReports.value.filter { it.timestamp < cutoff }
        _crashReports.value = keep
        ioScope.launch {
            val dir = crashDir ?: return@launch
            remove.forEach { File(dir, "${it.id}.json").delete() }
        }
    }

    fun clearAllReports() {
        _crashReports.value = emptyList()
        _activeCrash.value = null
        ioScope.launch {
            crashDir?.listFiles()?.forEach { it.delete() }
        }
    }

    fun exportReportAsText(report: CrashReport): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss z", Locale.US)
        return buildString {
            appendLine("=== SecondSpace Crash Report ===")
            appendLine("Report ID: ${report.id}")
            appendLine("Timestamp: ${fmt.format(Date(report.timestamp))}")
            appendLine("App: ${report.appName} (${report.packageName})")
            appendLine("Instance ID: ${report.instanceId}")
            appendLine("Process: ${report.processName}")
            appendLine("Stage: ${report.stage.label}")
            appendLine("Exception: ${report.exceptionClass}")
            appendLine("Message: ${CrashLogBuffer.redactSensitive(report.message)}")
            appendLine("Root Cause Hint: ${report.rootCauseHint}")
            appendLine("Host Device: ${report.hostDeviceModel} (Android ${report.androidRelease}, SDK ${report.androidSdkInt})")
            if (!report.virtualProfileName.isNullOrBlank()) {
                appendLine("Virtual Profile: ${report.virtualProfileName}")
            }
            appendLine()
            appendLine("--- Stack Trace ---")
            appendLine(CrashLogBuffer.redactSensitive(report.stackTrace).ifBlank { "(none provided by Android)" })
            if (report.precedingLogs.isNotEmpty()) {
                appendLine()
                appendLine("--- Preceding Sanitized Logs ---")
                report.precedingLogs.forEach { appendLine(CrashLogBuffer.redactSensitive(it)) }
            }
        }
    }

    fun exportBundleText(reports: List<CrashReport> = _crashReports.value): String {
        return buildString {
            appendLine("SecondSpace Diagnostic Bundle (${reports.size} reports)")
            appendLine("Exported: ${Date()}")
            appendLine()
            reports.forEach {
                appendLine(exportReportAsText(it))
                appendLine("----------------------------------------")
            }
        }
    }

    private fun buildReport(
        instanceId: String,
        packageName: String,
        appName: String,
        stage: CrashStage,
        throwable: Throwable,
        extraMessage: String = ""
    ): CrashReport {
        val sw = StringWriter()
        throwable.printStackTrace(PrintWriter(sw))
        val rawMsg = buildString {
            append(throwable.message ?: throwable.javaClass.simpleName)
            if (extraMessage.isNotBlank()) append(" | $extraMessage")
        }
        val safeMsg = CrashLogBuffer.redactSensitive(rawMsg)
        val safeTrace = CrashLogBuffer.redactSensitive(sw.toString().take(12_000))
        val exClass = throwable.javaClass.name
        val profile = activeProfileProvider?.invoke(instanceId)

        return CrashReport(
            id = UUID.randomUUID().toString(),
            timestamp = System.currentTimeMillis(),
            instanceId = instanceId,
            packageName = packageName,
            appName = appName,
            stage = stage,
            exceptionClass = exClass,
            message = safeMsg,
            rootCauseHint = classifyRootCause(exClass, safeMsg, stage),
            stackTrace = safeTrace,
            processName = getCurrentProcessName(),
            androidSdkInt = Build.VERSION.SDK_INT,
            androidRelease = Build.VERSION.RELEASE ?: "unknown",
            hostDeviceModel = "${Build.MANUFACTURER} ${Build.MODEL}",
            virtualProfileName = profile?.name,
            precedingLogs = CrashLogBuffer.snapshot(80)
        )
    }

    private fun recordAndPublish(report: CrashReport, showModal: Boolean) {
        val updated = (listOf(report) + _crashReports.value.filterNot { it.id == report.id })
            .sortedByDescending { it.timestamp }
            .take(MAX_REPORTS)
        _crashReports.value = updated
        if (showModal) {
            _activeCrash.value = report
        }
        ioScope.launch {
            persistReportSync(report)
            enforceRotation()
        }
    }

    private fun persistReportSync(report: CrashReport) {
        val dir = crashDir ?: return
        try {
            if (!dir.exists()) dir.mkdirs()
            val file = File(dir, "${report.id}.json")
            file.writeText(gson.toJson(report))
        } catch (e: Exception) {
            Timber.tag(TAG).w("Failed to persist crash report: ${e.message}")
        }
    }

    private fun loadReportsFromDisk() {
        val dir = crashDir ?: return
        val files = dir.listFiles { f -> f.extension == "json" } ?: return
        val loaded = files.mapNotNull { file ->
            try {
                gson.fromJson(file.readText(), CrashReport::class.java)
            } catch (_: Exception) {
                file.delete()
                null
            }
        }.sortedByDescending { it.timestamp }
        _crashReports.value = loaded
    }

    private fun enforceRotation() {
        val dir = crashDir ?: return
        val files = dir.listFiles { f -> f.extension == "json" }
            ?.sortedByDescending { it.lastModified() }
            ?: return

        var totalBytes = 0L
        files.forEachIndexed { index, file ->
            totalBytes += file.length()
            if (index >= MAX_REPORTS || totalBytes > MAX_TOTAL_BYTES) {
                file.delete()
            }
        }
    }

    private fun exitReasonLabel(reason: Int): String = when (reason) {
        ApplicationExitInfo.REASON_CRASH -> "Java/Kotlin Crash"
        ApplicationExitInfo.REASON_CRASH_NATIVE -> "Native Crash (SIGABRT/SIGSEGV)"
        ApplicationExitInfo.REASON_ANR -> "Application Not Responding (ANR)"
        ApplicationExitInfo.REASON_LOW_MEMORY -> "Killed (Low Memory / OOM)"
        ApplicationExitInfo.REASON_SIGNALED -> "Process Terminated by Signal"
        else -> "Process Exit ($reason)"
    }

    fun recordCameraFailure(
        instanceId: String,
        packageName: String,
        appName: String,
        message: String,
        cause: Throwable? = null
    ) {
        recordCrash(
            instanceId = instanceId,
            packageName = packageName,
            appName = appName,
            stage = CrashStage.RUNTIME_UNCAUGHT,
            exceptionClass = cause?.javaClass?.name ?: "CameraServiceFailure",
            message = message,
            stackTrace = cause?.let { android.util.Log.getStackTraceString(it) } ?: "",
            processName = getCurrentProcessName()
        )
    }

    fun recordFrameworkInitFailure(
        instanceId: String,
        packageName: String,
        appName: String,
        message: String,
        cause: Throwable? = null
    ) {
        recordCrash(
            instanceId = instanceId,
            packageName = packageName,
            appName = appName,
            stage = CrashStage.BOOT_APPLICATION,
            exceptionClass = cause?.javaClass?.name ?: "FrameworkInitFailure",
            message = message,
            stackTrace = cause?.let { android.util.Log.getStackTraceString(it) } ?: "",
            processName = getCurrentProcessName()
        )
    }

    private fun getCurrentProcessName(): String {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                android.app.Application.getProcessName()
            } else {
                "unknown"
            }
        } catch (_: Exception) {
            "unknown"
        }
    }
}

/**
 * Alias matching the VirtualCrashMonitor contract requested for Phase 9.
 */
typealias VirtualCrashMonitor = CrashDiagnosticsManager
