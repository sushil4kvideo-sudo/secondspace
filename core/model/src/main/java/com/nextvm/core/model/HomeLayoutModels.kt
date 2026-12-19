package com.nextvm.core.model

/**
 * Configurable wallpapers for the virtual Android phone home screen.
 */
enum class WallpaperPreset(val id: String, val displayName: String) {
    AURORA("aurora", "Aurora"),
    HORIZON("horizon", "Horizon Dusk"),
    OCEAN_GLASS("ocean_glass", "Ocean Glass"),
    SUNSET_SILK("sunset_silk", "Sunset Silk"),
    OBSIDIAN("obsidian", "Obsidian Minimal"),
    MINT_BREEZE("mint_breeze", "Mint Breeze");

    companion object {
        fun fromId(id: String?): WallpaperPreset =
            entries.firstOrNull { it.id == id } ?: AURORA
    }
}

/**
 * A user-created folder on the virtual Android phone home screen.
 */
data class LauncherFolder(
    val id: String,
    val name: String,
    val itemIds: List<String> = emptyList()
)

/**
 * Persisted virtual phone home layout state.
 */
data class VirtualHomeLayout(
    val wallpaperId: String = WallpaperPreset.AURORA.id,
    val orderedItemIds: List<String> = emptyList(),
    val hiddenFromHomeIds: List<String> = emptyList(),
    val dockItemIds: List<String> = listOf("sys:apps", "sys:files", "sys:recent", "sys:settings"),
    val folders: List<LauncherFolder> = emptyList(),
    val defaultProfileId: String = "host_default"
)
