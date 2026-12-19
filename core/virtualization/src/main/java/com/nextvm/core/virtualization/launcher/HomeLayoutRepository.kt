package com.nextvm.core.virtualization.launcher

import android.content.Context
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.nextvm.core.model.LauncherFolder
import com.nextvm.core.model.VirtualHomeLayout
import com.nextvm.core.model.WallpaperPreset
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import timber.log.Timber
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Persists the virtual phone home screen layout (wallpaper, icon order, folders, dock, hidden icons).
 */
@Singleton
class HomeLayoutRepository @Inject constructor() {

    companion object {
        private const val TAG = "HomeLayoutRepo"
    }

    private val gson: Gson = GsonBuilder().setPrettyPrinting().create()

    private val _layout = MutableStateFlow(VirtualHomeLayout())
    val layout: StateFlow<VirtualHomeLayout> = _layout.asStateFlow()

    @Volatile
    private var storageFile: File? = null

    fun initialize(context: Context) {
        val dir = File(context.applicationContext.filesDir, "virtual").apply { mkdirs() }
        storageFile = File(dir, "launcher_layout.json")
        loadFromDisk()
    }

    fun setWallpaper(preset: WallpaperPreset) {
        update { it.copy(wallpaperId = preset.id) }
    }

    fun toggleHiddenFromHome(itemId: String, hidden: Boolean) {
        update { current ->
            val next = current.hiddenFromHomeIds.toMutableList()
            if (hidden && itemId !in next) next.add(itemId)
            if (!hidden) next.remove(itemId)
            current.copy(hiddenFromHomeIds = next)
        }
    }

    fun moveItem(itemId: String, currentOrderedIds: List<String>, delta: Int) {
        val list = currentOrderedIds.toMutableList()
        val idx = list.indexOf(itemId)
        if (idx < 0) return
        val target = (idx + delta).coerceIn(0, list.lastIndex)
        if (target == idx) return
        val moved = list.removeAt(idx)
        list.add(target, moved)
        update { it.copy(orderedItemIds = list) }
    }

    fun addItemToFolder(itemId: String, folderName: String) {
        update { current ->
            val existingIdx = current.folders.indexOfFirst { it.name.equals(folderName, ignoreCase = true) }
            val updatedFolders = current.folders.toMutableList()
            if (existingIdx >= 0) {
                val folder = updatedFolders[existingIdx]
                if (itemId !in folder.itemIds) {
                    updatedFolders[existingIdx] = folder.copy(itemIds = folder.itemIds + itemId)
                }
            } else {
                updatedFolders.add(
                    LauncherFolder(
                        id = "folder_${UUID.randomUUID().toString().take(8)}",
                        name = folderName.ifBlank { "Folder" },
                        itemIds = listOf(itemId)
                    )
                )
            }
            current.copy(folders = updatedFolders)
        }
    }

    fun removeItemFromFolder(itemId: String, folderId: String) {
        update { current ->
            val updated = current.folders.mapNotNull { folder ->
                if (folder.id != folderId) folder
                else {
                    val remaining = folder.itemIds.filterNot { it == itemId }
                    if (remaining.isEmpty()) null else folder.copy(itemIds = remaining)
                }
            }
            current.copy(folders = updated)
        }
    }

    fun renameFolder(folderId: String, newName: String) {
        if (newName.isBlank()) return
        update { current ->
            current.copy(
                folders = current.folders.map {
                    if (it.id == folderId) it.copy(name = newName.trim()) else it
                }
            )
        }
    }

    fun toggleDockPin(itemId: String) {
        update { current ->
            val dock = current.dockItemIds.toMutableList()
            if (itemId in dock) {
                dock.remove(itemId)
            } else if (dock.size < 4) {
                dock.add(itemId)
            }
            current.copy(dockItemIds = dock)
        }
    }

    fun clearItemReferences(itemId: String) {
        update { current ->
            current.copy(
                orderedItemIds = current.orderedItemIds.filterNot { it == itemId },
                hiddenFromHomeIds = current.hiddenFromHomeIds.filterNot { it == itemId },
                dockItemIds = current.dockItemIds.filterNot { it == itemId },
                folders = current.folders.mapNotNull { f ->
                    val rem = f.itemIds.filterNot { it == itemId }
                    if (rem.isEmpty()) null else f.copy(itemIds = rem)
                }
            )
        }
    }

    private fun update(transform: (VirtualHomeLayout) -> VirtualHomeLayout) {
        _layout.value = transform(_layout.value)
        persistToDisk()
    }

    private fun loadFromDisk() {
        val file = storageFile ?: return
        if (!file.exists()) return
        try {
            val loaded = gson.fromJson(file.readText(), VirtualHomeLayout::class.java)
            if (loaded != null) {
                _layout.value = loaded
            }
        } catch (e: Exception) {
            Timber.tag(TAG).w("Failed to load launcher layout: ${e.message}")
        }
    }

    private fun persistToDisk() {
        val file = storageFile ?: return
        try {
            file.writeText(gson.toJson(_layout.value))
        } catch (e: Exception) {
            Timber.tag(TAG).w("Failed to save launcher layout: ${e.message}")
        }
    }
}
