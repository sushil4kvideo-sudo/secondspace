package com.nextvm.feature.launcher

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.nextvm.core.model.LauncherFolder
import com.nextvm.core.model.LauncherItem
import com.nextvm.core.model.SystemAppIcon
import com.nextvm.core.model.VirtualApp

sealed class HomeGridEntry(val id: String) {
    data class Single(val item: LauncherItem) : HomeGridEntry(item.id)
    data class Folder(val folder: LauncherFolder, val members: List<LauncherItem>) : HomeGridEntry(folder.id)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeAppTile(
    item: LauncherItem,
    showLabel: Boolean = true,
    iconSize: Dp = 58.dp,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(vertical = 6.dp, horizontal = 4.dp)
            .testTag("home_icon_${item.id}"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(contentAlignment = Alignment.TopEnd) {
            AppIconArtwork(item = item, size = iconSize)
            if (item is LauncherItem.Virtual && item.app.isRunning) {
                Box(
                    modifier = Modifier
                        .padding(2.dp)
                        .size(11.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF34D399))
                        .border(1.5.dp, Color(0xFF0E1320), CircleShape)
                )
            }
        }
        if (showLabel) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = item.displayName,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
fun AppIconArtwork(
    item: LauncherItem,
    size: Dp = 58.dp,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(size * 0.28f)
    when (item) {
        is LauncherItem.Virtual -> {
            val bitmap = remember(item.app.instanceId, item.app.icon) {
                try {
                    item.app.icon?.toBitmap(128, 128)?.asImageBitmap()
                } catch (_: Exception) {
                    null
                }
            }
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = item.displayName,
                    modifier = modifier
                        .size(size)
                        .clip(shape)
                )
            } else {
                Surface(
                    shape = shape,
                    color = Color(0xFF2563EB).copy(alpha = 0.85f),
                    modifier = modifier.size(size)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.Android,
                            contentDescription = item.displayName,
                            tint = Color.White,
                            modifier = Modifier.size(size * 0.56f)
                        )
                    }
                }
            }
        }
        is LauncherItem.System -> {
            val (colors, vector) = systemAppVisuals(item.systemApp.iconType)
            Box(
                modifier = modifier
                    .size(size)
                    .clip(shape)
                    .background(Brush.linearGradient(colors)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = vector,
                    contentDescription = item.displayName,
                    tint = Color.White,
                    modifier = Modifier.size(size * 0.52f)
                )
            }
        }
    }
}

private fun systemAppVisuals(type: SystemAppIcon): Pair<List<Color>, ImageVector> = when (type) {
    SystemAppIcon.FILE_MANAGER -> listOf(Color(0xFFF59E0B), Color(0xFFD97706)) to Icons.Filled.Folder
    SystemAppIcon.APP_MANAGER -> listOf(Color(0xFF3B82F6), Color(0xFF1D4ED8)) to Icons.Filled.Apps
    SystemAppIcon.SETTINGS -> listOf(Color(0xFF64748B), Color(0xFF334155)) to Icons.Filled.Settings
    SystemAppIcon.RECENT_APPS -> listOf(Color(0xFF8B5CF6), Color(0xFF6D28D9)) to Icons.Filled.History
    SystemAppIcon.DEVICE_PROFILES -> listOf(Color(0xFF06B6D4), Color(0xFF0284C7)) to Icons.Filled.PhoneAndroid
    SystemAppIcon.DIAGNOSTICS -> listOf(Color(0xFFEF4444), Color(0xFFB91C1C)) to Icons.Filled.BugReport
    SystemAppIcon.PERMISSIONS -> listOf(Color(0xFF10B981), Color(0xFF047857)) to Icons.Filled.Security
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FolderTile(
    folder: LauncherFolder,
    members: List<LauncherItem>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 4.dp)
            .testTag("home_folder_${folder.id}"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color.White.copy(alpha = 0.22f),
            modifier = Modifier
                .size(58.dp)
                .border(1.dp, Color.White.copy(alpha = 0.30f), RoundedCornerShape(18.dp))
        ) {
            Column(
                modifier = Modifier.padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val preview = members.take(4)
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    preview.getOrNull(0)?.let { AppIconArtwork(it, size = 20.dp) }
                    preview.getOrNull(1)?.let { AppIconArtwork(it, size = 20.dp) }
                }
                if (preview.size > 2) {
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        preview.getOrNull(2)?.let { AppIconArtwork(it, size = 20.dp) }
                        preview.getOrNull(3)?.let { AppIconArtwork(it, size = 20.dp) }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = folder.name,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
fun ExpandedFolderDialog(
    folder: LauncherFolder,
    members: List<LauncherItem>,
    onDismiss: () -> Unit,
    onLaunchItem: (LauncherItem) -> Unit,
    onRemoveFromFolder: (String) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(folder.name, fontWeight = FontWeight.SemiBold) },
        text = {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(members, key = { it.id }) { member ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                onDismiss()
                                onLaunchItem(member)
                            }
                            .padding(6.dp)
                    ) {
                        AppIconArtwork(item = member, size = 50.dp)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = member.displayName,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        TextButton(
                            onClick = { onRemoveFromFolder(member.id) },
                            modifier = Modifier.height(32.dp)
                        ) {
                            Text("Remove", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VirtualAppOptionsSheet(
    app: VirtualApp,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
    onAppInfo: () -> Unit,
    onDeviceProfile: () -> Unit,
    onPermissions: () -> Unit,
    onMoveLeft: () -> Unit,
    onMoveRight: () -> Unit,
    onAddToFolder: (String) -> Unit,
    onRemoveFromHome: () -> Unit,
    onUninstall: () -> Unit
) {
    var showFolderInput by remember { mutableStateOf(false) }
    var folderName by remember { mutableStateOf("Apps") }

    if (showFolderInput) {
        AlertDialog(
            onDismissRequest = { showFolderInput = false },
            title = { Text("Add to Folder") },
            text = {
                OutlinedTextField(
                    value = folderName,
                    onValueChange = { folderName = it },
                    label = { Text("Folder name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showFolderInput = false
                        onAddToFolder(folderName.trim().ifBlank { "Apps" })
                        onDismiss()
                    }
                ) { Text("Add") }
            },
            dismissButton = {
                TextButton(onClick = { showFolderInput = false }) { Text("Cancel") }
            }
        )
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(modifier = Modifier.padding(bottom = 24.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AppIconArtwork(item = LauncherItem.Virtual(app), size = 44.dp)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = app.appName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${app.packageName} • v${app.versionName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

            ListItem(
                headlineContent = { Text("Open") },
                leadingContent = { Icon(Icons.Filled.OpenInNew, contentDescription = null) },
                modifier = Modifier.clickable { onDismiss(); onOpen() }
            )
            ListItem(
                headlineContent = { Text("App Info") },
                supportingContent = { Text("Instance: ${app.instanceId.takeLast(8)}") },
                leadingContent = { Icon(Icons.Filled.Info, contentDescription = null) },
                modifier = Modifier.clickable { onDismiss(); onAppInfo() }
            )
            ListItem(
                headlineContent = { Text("Virtual Device Profile") },
                supportingContent = { Text(app.deviceProfile?.name ?: "Default profile") },
                leadingContent = { Icon(Icons.Filled.PhoneAndroid, contentDescription = null) },
                modifier = Modifier.clickable { onDismiss(); onDeviceProfile() }
            )
            ListItem(
                headlineContent = { Text("Permissions") },
                supportingContent = { Text("Real Android permission bridge") },
                leadingContent = { Icon(Icons.Filled.Security, contentDescription = null) },
                modifier = Modifier.clickable { onDismiss(); onPermissions() }
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onMoveLeft(); onDismiss() }
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Move Left", style = MaterialTheme.typography.labelLarge)
                    }
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onMoveRight(); onDismiss() }
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Move Right", style = MaterialTheme.typography.labelLarge)
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                }
            }
            ListItem(
                headlineContent = { Text("Add to Folder") },
                leadingContent = { Icon(Icons.Filled.CreateNewFolder, contentDescription = null) },
                modifier = Modifier.clickable { showFolderInput = true }
            )
            ListItem(
                headlineContent = { Text("Remove from Home Screen") },
                supportingContent = { Text("Stays installed in App Drawer") },
                leadingContent = { Icon(Icons.Filled.VisibilityOff, contentDescription = null) },
                modifier = Modifier.clickable { onDismiss(); onRemoveFromHome() }
            )
            ListItem(
                headlineContent = {
                    Text("Uninstall Virtual App", color = MaterialTheme.colorScheme.error)
                },
                leadingContent = {
                    Icon(Icons.Filled.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                },
                modifier = Modifier.clickable { onDismiss(); onUninstall() }
            )
        }
    }
}
