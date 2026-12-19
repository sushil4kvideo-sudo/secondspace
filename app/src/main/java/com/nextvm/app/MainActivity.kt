package com.nextvm.app

import android.app.Activity
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.nextvm.core.common.HostPermissionInspector
import com.nextvm.core.designsystem.theme.NextVmTheme
import com.nextvm.core.model.PermissionSupportStatus
import com.nextvm.core.model.RealPermissionGrantState
import com.nextvm.core.model.WallpaperPreset
import com.nextvm.core.virtualization.engine.VirtualEngine
import com.nextvm.feature.appmanager.AppManagerScreen
import com.nextvm.feature.filemanager.FileManagerScreen
import com.nextvm.feature.launcher.LauncherScreen
import com.nextvm.feature.launcher.RecentAppsScreen
import com.nextvm.feature.settings.CompatibilityDashboardScreen
import com.nextvm.feature.settings.CrashDiagnosticsScreen
import com.nextvm.feature.settings.DeviceProfilesScreen
import com.nextvm.feature.settings.HostPermissionRationaleDialog
import com.nextvm.feature.settings.InstantCrashDialog
import com.nextvm.feature.settings.PermissionBridgeScreen
import com.nextvm.feature.settings.SettingsScreen
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var engine: VirtualEngine

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            NextVmTheme {
                SecondSpaceApp(engine = engine)
            }
        }
    }
}

@Composable
fun SecondSpaceApp(engine: VirtualEngine) {
    val context = LocalContext.current
    val activity = context as? Activity
    val lifecycleOwner = LocalLifecycleOwner.current
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination

    val permissionManager = remember(engine) { engine.getPermissionManager() }
    val pendingPermissionRequest by permissionManager.pendingRequest.collectAsState()
    val activeCrash by engine.crashDiagnostics.activeCrash.collectAsState()

    var showRationaleForRequestId by remember { mutableStateOf<String?>(null) }
    var activeRuntimeRequestId by remember { mutableStateOf<String?>(null) }
    var activeSpecialRequestId by remember { mutableStateOf<String?>(null) }
    var activeSpecialPermission by remember { mutableStateOf<String?>(null) }
    var pendingDiagReportId by remember { mutableStateOf<String?>(null) }

    val wallpaperDrawables = remember {
        mapOf(
            WallpaperPreset.AURORA to R.drawable.wallpaper_aurora_clean_1797675452516,
            WallpaperPreset.HORIZON to R.drawable.img_wallpaper_horizon_1797675402679
        )
    }

    // REAL Android OS runtime multi-permission launcher
    val runtimePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { resultsMap ->
        val reqId = activeRuntimeRequestId
        activeRuntimeRequestId = null
        val mapped = resultsMap.mapValues { (perm, granted) ->
            if (granted) RealPermissionGrantState.GRANTED
            else HostPermissionInspector.checkHostPermissionState(context, perm)
        }
        val permanentlyDenied = resultsMap.filter { (perm, granted) ->
            !granted && activity != null &&
                !ActivityCompat.shouldShowRequestPermissionRationale(activity, perm)
        }.keys
        if (reqId != null) {
            permissionManager.submitHostPermissionResult(reqId, mapped, permanentlyDenied)
        }
        engine.syncAllPermissionsWithHost()
    }

    // REAL Android OS special-permission Settings screen launcher
    val specialSettingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        val reqId = activeSpecialRequestId
        val perm = activeSpecialPermission
        activeSpecialRequestId = null
        activeSpecialPermission = null
        engine.syncAllPermissionsWithHost()
        if (reqId != null && perm != null) {
            val realState = HostPermissionInspector.checkHostPermissionState(context, perm)
            permissionManager.submitHostPermissionResult(reqId, mapOf(perm to realState))
        }
    }

    // Sync real host permissions + check API 30+ process exit reasons on every resume
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            engine.syncAllPermissionsWithHost()
            engine.crashDiagnostics.checkHistoricalExitReasons(context)
        }
    }

    LaunchedEffect(pendingPermissionRequest?.requestId) {
        if (pendingPermissionRequest != null) {
            showRationaleForRequestId = pendingPermissionRequest?.requestId
        }
    }

    val navItems = listOf(
        NavItem("launcher", "Home", Icons.Outlined.Home, Icons.Filled.Home),
        NavItem("appmanager", "Apps", Icons.Outlined.Apps, Icons.Filled.Apps),
        NavItem("recent", "Recent", Icons.Outlined.History, Icons.Filled.History),
        NavItem("settings", "Settings", Icons.Outlined.Settings, Icons.Filled.Settings)
    )

    val currentRoute = currentDestination?.route
    val showBottomBar = currentRoute in navItems.map { it.route }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp
                ) {
                    navItems.forEach { item ->
                        val selected = currentDestination?.hierarchy?.any { it.route == item.route } == true
                        NavigationBarItem(
                            icon = {
                                Icon(
                                    if (selected) item.selectedIcon else item.icon,
                                    contentDescription = item.label,
                                    modifier = Modifier.size(24.dp)
                                )
                            },
                            label = {
                                Text(
                                    item.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                )
                            },
                            selected = selected,
                            onClick = {
                                navController.navigate(item.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        val navModifier = if (currentRoute == "launcher") {
            Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding())
        } else {
            Modifier
                .fillMaxSize()
                .padding(innerPadding)
        }

        NavHost(
            navController = navController,
            startDestination = "launcher",
            modifier = navModifier,
            enterTransition = { fadeIn(tween(240)) },
            exitTransition = { fadeOut(tween(180)) },
            popEnterTransition = { fadeIn(tween(240)) },
            popExitTransition = { fadeOut(tween(180)) }
        ) {
            composable("launcher") {
                LauncherScreen(
                    wallpaperDrawables = wallpaperDrawables,
                    onNavigateToRoute = { route -> navController.navigate(route) },
                    onNavigateToAppInfo = { navController.navigate("appmanager") }
                )
            }
            composable("appmanager") {
                AppManagerScreen(
                    onNavigateBack = { navController.popBackStack() }
                )
            }
            composable("recent") {
                RecentAppsScreen(
                    engine = engine,
                    onSwitchToApp = { app -> engine.launchApp(app.instanceId) },
                    onCloseApp = { app -> engine.stopApp(app.instanceId) },
                    onCloseAll = { engine.closeAllRunningApps() },
                    onBackToHome = { navController.navigate("launcher") }
                )
            }
            composable("filemanager") {
                FileManagerScreen(
                    onNavigateBack = { navController.popBackStack() }
                )
            }
            composable("settings") {
                SettingsScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onNavigateToDeviceProfiles = { navController.navigate("deviceprofiles") },
                    onNavigateToPermissions = { navController.navigate("permissions") },
                    onNavigateToDiagnostics = { navController.navigate("diagnostics") },
                    onNavigateToCompatibility = { navController.navigate("compatibility") }
                )
            }
            composable("deviceprofiles") {
                DeviceProfilesScreen(
                    onNavigateBack = { navController.popBackStack() }
                )
            }
            composable("permissions") {
                PermissionBridgeScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onRequestRuntimePermission = { perm ->
                        runtimePermissionLauncher.launch(arrayOf(perm))
                    },
                    onOpenSpecialSettings = { perm ->
                        HostPermissionInspector.buildSpecialSettingsIntent(context, perm)?.let { intent ->
                            specialSettingsLauncher.launch(intent)
                        }
                    }
                )
            }
            composable("diagnostics") {
                CrashDiagnosticsScreen(
                    onNavigateBack = {
                        pendingDiagReportId = null
                        navController.popBackStack()
                    },
                    initialReportId = pendingDiagReportId
                )
            }
            composable("compatibility") {
                CompatibilityDashboardScreen(
                    engine = engine,
                    onNavigateBack = { navController.popBackStack() }
                )
            }
        }
    }

    // Phase 13: Guest Permission Rationale Popup → Real Android OS Prompt / Settings
    val activeReq = pendingPermissionRequest
    if (activeReq != null && showRationaleForRequestId == activeReq.requestId) {
        HostPermissionRationaleDialog(
            request = activeReq,
            onContinueToOsDialog = {
                showRationaleForRequestId = null
                val runtimePerms = activeReq.permissions.filter {
                    HostPermissionInspector.classify(it) == PermissionSupportStatus.RUNTIME_SUPPORTED
                }
                val specialPerms = activeReq.permissions.filter {
                    HostPermissionInspector.classify(it) == PermissionSupportStatus.SPECIAL_SETTINGS
                }
                when {
                    runtimePerms.isNotEmpty() -> {
                        activeRuntimeRequestId = activeReq.requestId
                        runtimePermissionLauncher.launch(runtimePerms.toTypedArray())
                    }
                    specialPerms.isNotEmpty() -> {
                        val first = specialPerms.first()
                        val intent = HostPermissionInspector.buildSpecialSettingsIntent(context, first)
                        if (intent != null) {
                            activeSpecialRequestId = activeReq.requestId
                            activeSpecialPermission = first
                            specialSettingsLauncher.launch(intent)
                        } else {
                            permissionManager.denyActiveRequest(activeReq.requestId)
                        }
                    }
                    else -> {
                        // Unsupported / install-time permissions — return exact honest result
                        val honest = activeReq.permissions.associateWith {
                            HostPermissionInspector.checkHostPermissionState(context, it)
                        }
                        permissionManager.submitHostPermissionResult(activeReq.requestId, honest)
                    }
                }
            },
            onDeny = {
                showRationaleForRequestId = null
                permissionManager.denyActiveRequest(activeReq.requestId)
            }
        )
    }

    // Phase 16: Instant Crash Detection Dialog
    val crash = activeCrash
    if (crash != null) {
        val exportText = remember(crash) { engine.crashDiagnostics.exportReportAsText(crash) }
        InstantCrashDialog(
            report = crash,
            formattedExport = exportText,
            onViewFullReport = {
                pendingDiagReportId = crash.id
                engine.crashDiagnostics.dismissActiveCrash()
                navController.navigate("diagnostics")
            },
            onRestartApp = {
                engine.restartApp(crash.instanceId)
            },
            onReturnHome = {
                engine.crashDiagnostics.dismissActiveCrash()
                navController.navigate("launcher") {
                    popUpTo(navController.graph.findStartDestination().id) { inclusive = false }
                    launchSingleTop = true
                }
            }
        )
    }
}

private data class NavItem(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector
)
