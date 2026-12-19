package com.nextvm.app

import android.app.Application
import com.nextvm.core.model.VmResult
import com.nextvm.core.virtualization.engine.VirtualEngine
import com.nextvm.core.virtualization.ui.FloatingIconSettings
import com.nextvm.core.virtualization.ui.FloatingSpaceIconController
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

@HiltAndroidApp
class NextVmApplication : Application() {

    @Inject
    lateinit var engine: VirtualEngine

    // Application-level coroutine scope
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val floatingSpaceIcon = FloatingSpaceIconController(this)

    override fun onCreate() {
        super.onCreate()
        FloatingIconSettings.captureHostFilesDir(this)
        registerActivityLifecycleCallbacks(floatingSpaceIcon)

        // 1. Initialize logging (+ sanitized ring buffer for crash reports)
        if (BuildConfig.DEBUG) {
            Timber.plant(Timber.DebugTree())
        }
        Timber.plant(object : Timber.Tree() {
            override fun log(priority: Int, tag: String?, message: String, t: Throwable?) {
                val level = when (priority) {
                    android.util.Log.ERROR -> "E"
                    android.util.Log.WARN -> "W"
                    android.util.Log.INFO -> "I"
                    else -> "D"
                }
                com.nextvm.core.common.CrashLogBuffer.append(tag ?: "SecondSpace", level, message)
            }
        })
        Timber.i("SecondSpace Application started — Android ${android.os.Build.VERSION.SDK_INT}")

        // 1.5. Initialize crash diagnostics storage & uncaught exception capture early
        engine.crashDiagnostics.initialize(this)
        engine.crashDiagnostics.installUncaughtExceptionHandler()

        // 2. CRITICAL: Install ATHook SYNCHRONOUSLY on main thread FIRST!
        engine.installActivityThreadHookEarly(this)

        // 3. Initialize the rest of the Virtual Engine on a background thread
        //    (remaining steps are heavy — don't block main thread)
        appScope.launch {
            Timber.i("Initializing VirtualEngine...")
            when (val result = engine.initialize()) {
                is VmResult.Success -> {
                    Timber.i("VirtualEngine initialized successfully ✓")
                }
                is VmResult.Error -> {
                    Timber.e(result.exception, "VirtualEngine initialization failed: ${result.message}")
                }
                is VmResult.Loading -> { /* no-op */ }
            }
        }
    }
}
