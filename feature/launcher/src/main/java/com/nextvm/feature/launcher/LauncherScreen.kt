package com.nextvm.feature.launcher

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.nextvm.core.model.EngineStatus
import com.nextvm.core.model.LauncherItem
import com.nextvm.core.model.WallpaperPreset
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Virtual Android Phone Home Screen — Phase 14 redesign.
 *
 * Full-bleed configurable wallpaper, live status bar (real battery & connectivity),
 * clock widget, searchable pill, multi-page 4-column rounded icon grid with folders,
 * bottom translucent dock, App Drawer sheet, and smooth icon-to-window launch overlay.
 */
@Composable
fun LauncherScreen(
    viewModel: LauncherViewModel = hiltViewModel(),
    wallpaperDrawables: Map<WallpaperPreset, Int> = emptyMap(),
    onNavigateToRoute: (String) -> Unit = {},
    onNavigateToAppInfo: (String) -> Unit = {}
) {
    val state by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is LauncherEffect.ShowError -> snackbarHostState.showSnackbar(effect.message)
                is LauncherEffect.AppUninstalled -> snackbarHostState.showSnackbar("Uninstalled ${effect.appName}")
                is LauncherEffect.NavigateToRoute -> onNavigateToRoute(effect.route)
                is LauncherEffect.AppLaunched -> Unit
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        WallpaperBackground(
            preset = state.wallpaperPreset,
            wallpaperDrawables = wallpaperDrawables
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
        ) {
            VirtualStatusBar(
                activeProfileName = state.activeProfileName,
                onProfileClick = { onNavigateToRoute("deviceprofiles") }
            )

            // Virtual Home Clock Widget
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 14.dp)
            ) {
                val timeBig = remember { SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date()) }
                val dateSub = remember { SimpleDateFormat("EEEE, MMMM d", Locale.getDefault()).format(Date()) }
                Text(
                    text = timeBig,
                    style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Light),
                    color = Color.White
                )
                Text(
                    text = "$dateSub • ${state.virtualAppCount} virtual apps",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.80f)
                )
            }

            // Quick Search / App Drawer Trigger Pill
            Surface(
                shape = RoundedCornerShape(50),
                color = Color.White.copy(alpha = 0.16f),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .height(48.dp)
                    .clickable { viewModel.onIntent(LauncherIntent.SetAppDrawerVisible(true)) }
                    .testTag("home_search_pill")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = "Search virtual apps",
                            tint = Color.White.copy(alpha = 0.88f),
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Search apps or open drawer…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.82f)
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.18f),
                        modifier = Modifier
                            .size(30.dp)
                            .clickable { onNavigateToRoute("appmanager") }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = "Install APK",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (state.engineStatus != EngineStatus.READY && state.homeEntries.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = Color.White)
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Starting SecondSpace…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                }
            } else {
                // Multi-page 4-column home grid (16 icons per page)
                val pages = remember(state.homeEntries) {
                    state.homeEntries.chunked(16).ifEmpty { listOf(emptyList()) }
                }
                val pagerState = rememberPagerState(pageCount = { pages.size })

                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) { pageIndex ->
                    val pageEntries = pages[pageIndex]
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        pageEntries.chunked(4).forEach { rowEntries ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                rowEntries.forEach { entry ->
                                    Box(modifier = Modifier.weight(1f)) {
                                        when (entry) {
                                            is HomeGridEntry.Single -> HomeAppTile(
                                                item = entry.item,
                                                onClick = {
                                                    when (val item = entry.item) {
                                                        is LauncherItem.Virtual -> viewModel.onIntent(LauncherIntent.LaunchApp(item.app))
                                                        is LauncherItem.System -> viewModel.onIntent(LauncherIntent.LaunchSystemApp(item.systemApp.route))
                                                    }
                                                },
                                                onLongClick = {
                                                    if (entry.item is LauncherItem.Virtual) {
                                                        viewModel.onIntent(LauncherIntent.ShowAppOptions(entry.item.app))
                                                    }
                                                }
                                            )
                                            is HomeGridEntry.Folder -> FolderTile(
                                                folder = entry.folder,
                                                members = entry.members,
                                                onClick = { viewModel.onIntent(LauncherIntent.OpenFolder(entry.folder)) }
                                            )
                                        }
                                    }
                                }
                                repeat(4 - rowEntries.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }

                // Page Indicator Dots
                if (pages.size > 1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        repeat(pages.size) { idx ->
                            val selected = pagerState.currentPage == idx
                            Box(
                                modifier = Modifier
                                    .padding(horizontal = 4.dp)
                                    .size(if (selected) 8.dp else 6.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = if (selected) 0.95f else 0.35f))
                            )
                        }
                    }
                }
            }

            // Translucent Bottom Dock
            Surface(
                shape = RoundedCornerShape(30.dp),
                color = Color.White.copy(alpha = 0.16f),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .testTag("home_bottom_dock")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    state.dockItems.take(4).forEach { dockItem ->
                        HomeAppTile(
                            item = dockItem,
                            showLabel = false,
                            iconSize = 52.dp,
                            onClick = {
                                when (dockItem) {
                                    is LauncherItem.Virtual -> viewModel.onIntent(LauncherIntent.LaunchApp(dockItem.app))
                                    is LauncherItem.System -> {
                                        if (dockItem.systemApp.id == "sys:apps") {
                                            viewModel.onIntent(LauncherIntent.SetAppDrawerVisible(true))
                                        } else {
                                            viewModel.onIntent(LauncherIntent.LaunchSystemApp(dockItem.systemApp.route))
                                        }
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Snackbar Host
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(bottom = 96.dp)
        )

        // Expanded Folder Modal
        val activeFolder = state.openFolder
        if (activeFolder != null) {
            val members = activeFolder.itemIds.mapNotNull { id -> state.allItems.firstOrNull { it.id == id } }
            ExpandedFolderDialog(
                folder = activeFolder,
                members = members,
                onDismiss = { viewModel.onIntent(LauncherIntent.OpenFolder(null)) },
                onLaunchItem = { item ->
                    when (item) {
                        is LauncherItem.Virtual -> viewModel.onIntent(LauncherIntent.LaunchApp(item.app))
                        is LauncherItem.System -> viewModel.onIntent(LauncherIntent.LaunchSystemApp(item.systemApp.route))
                    }
                },
                onRemoveFromFolder = { itemId ->
                    viewModel.onIntent(LauncherIntent.RemoveFromFolder(itemId, activeFolder.id))
                }
            )
        }

        // Long-Press App Options Sheet
        val selected = state.selectedApp
        if (selected != null) {
            VirtualAppOptionsSheet(
                app = selected,
                onDismiss = { viewModel.onIntent(LauncherIntent.ShowAppOptions(null)) },
                onOpen = { viewModel.onIntent(LauncherIntent.LaunchApp(selected)) },
                onAppInfo = { onNavigateToAppInfo(selected.instanceId) },
                onDeviceProfile = { onNavigateToRoute("deviceprofiles") },
                onPermissions = { onNavigateToRoute("permissions") },
                onMoveLeft = { viewModel.onIntent(LauncherIntent.MoveItem(selected.instanceId, -1)) },
                onMoveRight = { viewModel.onIntent(LauncherIntent.MoveItem(selected.instanceId, 1)) },
                onAddToFolder = { folderName ->
                    viewModel.onIntent(LauncherIntent.AddToFolder(selected.instanceId, folderName))
                },
                onRemoveFromHome = { viewModel.onIntent(LauncherIntent.RemoveFromHome(selected.instanceId)) },
                onUninstall = { viewModel.onIntent(LauncherIntent.UninstallApp(selected)) }
            )
        }

        // Searchable App Drawer Sheet
        if (state.showAppDrawer) {
            AppDrawerSheet(
                allItems = state.allItems,
                onDismiss = { viewModel.onIntent(LauncherIntent.SetAppDrawerVisible(false)) },
                onItemClick = { item ->
                    when (item) {
                        is LauncherItem.Virtual -> viewModel.onIntent(LauncherIntent.LaunchApp(item.app))
                        is LauncherItem.System -> viewModel.onIntent(LauncherIntent.LaunchSystemApp(item.systemApp.route))
                    }
                },
                onItemLongClick = { app -> viewModel.onIntent(LauncherIntent.ShowAppOptions(app)) },
                onInstallApkClick = { onNavigateToRoute("appmanager") }
            )
        }

        // Smooth Icon-to-Window Launch Transition Overlay
        val launching = state.launchingApp
        if (launching != null) {
            LaunchTransitionOverlay(
                app = launching,
                onAnimationComplete = {
                    viewModel.onIntent(LauncherIntent.CompleteLaunchAnimation(launching))
                }
            )
        }
    }
}
