package com.nextvm.feature.launcher

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nextvm.core.model.EngineStatus
import com.nextvm.core.model.LauncherFolder
import com.nextvm.core.model.LauncherItem
import com.nextvm.core.model.SystemApp
import com.nextvm.core.model.SystemAppIcon
import com.nextvm.core.model.VirtualApp
import com.nextvm.core.model.VirtualHomeLayout
import com.nextvm.core.model.VmResult
import com.nextvm.core.model.WallpaperPreset
import com.nextvm.core.virtualization.engine.VirtualEngine
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

data class LauncherUiState(
    val isLoading: Boolean = true,
    val engineStatus: EngineStatus = EngineStatus.NOT_INITIALIZED,
    val allItems: List<LauncherItem> = emptyList(),
    val homeEntries: List<HomeGridEntry> = emptyList(),
    val dockItems: List<LauncherItem> = emptyList(),
    val wallpaperPreset: WallpaperPreset = WallpaperPreset.AURORA,
    val activeProfileName: String = "Host Original",
    val runningCount: Int = 0,
    val error: String? = null,
    val selectedApp: VirtualApp? = null,
    val launchingApp: VirtualApp? = null,
    val openFolder: LauncherFolder? = null,
    val showAppDrawer: Boolean = false
) {
    val virtualAppCount: Int get() = allItems.count { it is LauncherItem.Virtual }
}

sealed class LauncherIntent {
    data object Refresh : LauncherIntent()
    data class LaunchApp(val app: VirtualApp) : LauncherIntent()
    data class CompleteLaunchAnimation(val app: VirtualApp) : LauncherIntent()
    data class LaunchSystemApp(val route: String) : LauncherIntent()
    data class ShowAppOptions(val app: VirtualApp?) : LauncherIntent()
    data class UninstallApp(val app: VirtualApp) : LauncherIntent()
    data class RemoveFromHome(val itemId: String) : LauncherIntent()
    data class MoveItem(val itemId: String, val delta: Int) : LauncherIntent()
    data class AddToFolder(val itemId: String, val folderName: String) : LauncherIntent()
    data class RemoveFromFolder(val itemId: String, val folderId: String) : LauncherIntent()
    data class OpenFolder(val folder: LauncherFolder?) : LauncherIntent()
    data class SetAppDrawerVisible(val visible: Boolean) : LauncherIntent()
    data class SetWallpaper(val preset: WallpaperPreset) : LauncherIntent()
}

sealed class LauncherEffect {
    data class ShowError(val message: String) : LauncherEffect()
    data class AppLaunched(val appName: String) : LauncherEffect()
    data class AppUninstalled(val appName: String) : LauncherEffect()
    data class NavigateToRoute(val route: String) : LauncherEffect()
}

@HiltViewModel
class LauncherViewModel @Inject constructor(
    private val engine: VirtualEngine
) : ViewModel() {

    companion object {
        val SYSTEM_APPS = listOf(
            SystemApp(
                id = "sys:apps",
                appName = "Apps",
                route = "appmanager",
                iconType = SystemAppIcon.APP_MANAGER
            ),
            SystemApp(
                id = "sys:files",
                appName = "Files",
                route = "filemanager",
                iconType = SystemAppIcon.FILE_MANAGER
            ),
            SystemApp(
                id = "sys:recent",
                appName = "Recent",
                route = "recent",
                iconType = SystemAppIcon.RECENT_APPS
            ),
            SystemApp(
                id = "sys:settings",
                appName = "Settings",
                route = "settings",
                iconType = SystemAppIcon.SETTINGS
            ),
            SystemApp(
                id = "sys:profiles",
                appName = "Device",
                route = "deviceprofiles",
                iconType = SystemAppIcon.DEVICE_PROFILES
            ),
            SystemApp(
                id = "sys:permissions",
                appName = "Permissions",
                route = "permissions",
                iconType = SystemAppIcon.PERMISSIONS
            ),
            SystemApp(
                id = "sys:diagnostics",
                appName = "Diagnostics",
                route = "diagnostics",
                iconType = SystemAppIcon.DIAGNOSTICS
            )
        )
    }

    private val _uiState = MutableStateFlow(LauncherUiState())
    val uiState: StateFlow<LauncherUiState> = _uiState.asStateFlow()

    private val _effects = MutableSharedFlow<LauncherEffect>()
    val effects: SharedFlow<LauncherEffect> = _effects.asSharedFlow()

    init {
        viewModelScope.launch {
            engine.status.collect { status ->
                _uiState.update { it.copy(engineStatus = status) }
            }
        }

        viewModelScope.launch {
            combine(
                engine.installedApps,
                engine.homeLayoutRepository.layout,
                engine.deviceProfileRepository.defaultProfileId
            ) { apps, layout, _ ->
                Triple(apps, layout, engine.deviceProfileRepository.getDefaultProfile().name)
            }.collect { (apps, layout, profileName) ->
                val allItems = SYSTEM_APPS.map { LauncherItem.System(it) } +
                    apps.map { LauncherItem.Virtual(it) }
                val homeEntries = buildHomeEntries(allItems, layout)
                val dockItems = layout.dockItemIds
                    .mapNotNull { id -> allItems.firstOrNull { it.id == id } }
                    .ifEmpty { SYSTEM_APPS.take(4).map { LauncherItem.System(it) } }
                val wallpaper = WallpaperPreset.fromId(layout.wallpaperId)

                _uiState.update { current ->
                    val updatedFolder = current.openFolder?.let { f ->
                        layout.folders.firstOrNull { it.id == f.id }
                    }
                    current.copy(
                        isLoading = false,
                        allItems = allItems,
                        homeEntries = homeEntries,
                        dockItems = dockItems,
                        wallpaperPreset = wallpaper,
                        activeProfileName = profileName.substringBefore(" ("),
                        runningCount = apps.count { it.isRunning },
                        openFolder = updatedFolder,
                        error = null
                    )
                }
            }
        }
    }

    fun onIntent(intent: LauncherIntent) {
        when (intent) {
            is LauncherIntent.Refresh -> refreshApps()
            is LauncherIntent.LaunchApp -> {
                _uiState.update { it.copy(launchingApp = intent.app) }
            }
            is LauncherIntent.CompleteLaunchAnimation -> executeRealLaunch(intent.app)
            is LauncherIntent.LaunchSystemApp -> viewModelScope.launch {
                _effects.emit(LauncherEffect.NavigateToRoute(intent.route))
            }
            is LauncherIntent.ShowAppOptions -> _uiState.update { it.copy(selectedApp = intent.app) }
            is LauncherIntent.UninstallApp -> uninstallApp(intent.app)
            is LauncherIntent.RemoveFromHome -> engine.homeLayoutRepository.toggleHiddenFromHome(intent.itemId, true)
            is LauncherIntent.MoveItem -> {
                val ordered = _uiState.value.homeEntries.map { it.id }
                engine.homeLayoutRepository.moveItem(intent.itemId, ordered, intent.delta)
            }
            is LauncherIntent.AddToFolder -> engine.homeLayoutRepository.addItemToFolder(intent.itemId, intent.folderName)
            is LauncherIntent.RemoveFromFolder -> engine.homeLayoutRepository.removeItemFromFolder(intent.itemId, intent.folderId)
            is LauncherIntent.OpenFolder -> _uiState.update { it.copy(openFolder = intent.folder) }
            is LauncherIntent.SetAppDrawerVisible -> _uiState.update { it.copy(showAppDrawer = intent.visible) }
            is LauncherIntent.SetWallpaper -> engine.homeLayoutRepository.setWallpaper(intent.preset)
        }
    }

    private fun buildHomeEntries(
        allItems: List<LauncherItem>,
        layout: VirtualHomeLayout
    ): List<HomeGridEntry> {
        val byId = allItems.associateBy { it.id }
        val hiddenSet = layout.hiddenFromHomeIds.toSet()
        val dockSet = layout.dockItemIds.toSet()
        val inFolderIds = layout.folders.flatMap { it.itemIds }.toSet()

        val folderEntries = layout.folders.mapNotNull { folder ->
            val members = folder.itemIds.mapNotNull { byId[it] }
            if (members.isEmpty()) null else HomeGridEntry.Folder(folder, members)
        }

        val singleEntries = allItems
            .filter { it.id !in hiddenSet && it.id !in inFolderIds && it.id !in dockSet }
            .map { HomeGridEntry.Single(it) }

        val combined = (folderEntries + singleEntries).associateBy { it.id }
        val ordered = mutableListOf<HomeGridEntry>()
        for (id in layout.orderedItemIds) {
            combined[id]?.let { ordered.add(it) }
        }
        val placed = ordered.map { it.id }.toSet()
        combined.values.forEach { if (it.id !in placed) ordered.add(it) }
        return ordered
    }

    private fun refreshApps() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            try {
                engine.getInstalledApps()
                _uiState.update { it.copy(isLoading = false) }
            } catch (e: Exception) {
                Timber.tag("LauncherVM").e(e, "Failed to refresh apps")
                _uiState.update { it.copy(isLoading = false, error = e.message ?: "Unknown error") }
            }
        }
    }

    private fun executeRealLaunch(app: VirtualApp) {
        viewModelScope.launch {
            _uiState.update { it.copy(launchingApp = null) }
            when (val result = engine.launchApp(app.instanceId)) {
                is VmResult.Success -> _effects.emit(LauncherEffect.AppLaunched(app.appName))
                is VmResult.Error -> _effects.emit(LauncherEffect.ShowError("Failed to launch: ${result.message}"))
                is VmResult.Loading -> Unit
            }
        }
    }

    private fun uninstallApp(app: VirtualApp) {
        viewModelScope.launch {
            when (val result = engine.uninstallApp(app.instanceId)) {
                is VmResult.Success -> {
                    engine.homeLayoutRepository.clearItemReferences(app.instanceId)
                    _effects.emit(LauncherEffect.AppUninstalled(app.appName))
                }
                is VmResult.Error -> _effects.emit(LauncherEffect.ShowError("Failed to uninstall: ${result.message}"))
                is VmResult.Loading -> Unit
            }
        }
    }
}
