package com.nextvm.feature.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import com.nextvm.core.model.DeviceProfile
import com.nextvm.core.model.VirtualApp
import com.nextvm.core.virtualization.engine.VirtualEngine
import com.nextvm.core.virtualization.profile.DeviceProfileRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class DeviceProfilesViewModel @Inject constructor(
    private val engine: VirtualEngine
) : ViewModel() {
    val repo: DeviceProfileRepository get() = engine.deviceProfileRepository
    val customProfiles: StateFlow<List<DeviceProfile>> get() = repo.customProfiles
    val defaultProfileId: StateFlow<String> get() = repo.defaultProfileId
    val installedApps: StateFlow<List<VirtualApp>> get() = engine.installedApps

    fun allProfiles(): List<DeviceProfile> = repo.getAllProfiles()
    fun setDefault(id: String) = repo.setDefaultProfileId(id)
    fun resetToHost() = repo.resetToHostOriginal()
    fun saveCustom(profile: DeviceProfile) = repo.saveCustomProfile(profile)
    fun duplicate(profile: DeviceProfile) = repo.duplicateProfile(profile)
    fun deleteCustom(id: String) = repo.deleteCustomProfile(id)
    fun exportJson(profile: DeviceProfile): String = repo.exportProfileJson(profile)
    fun importJson(json: String): Result<DeviceProfile> = repo.importProfileJson(json)
    fun applyToApp(instanceId: String, profile: DeviceProfile): Boolean =
        engine.setAppDeviceProfile(instanceId, profile)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeviceProfilesScreen(
    onNavigateBack: () -> Unit,
    viewModel: DeviceProfilesViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    val customProfiles by viewModel.customProfiles.collectAsState()
    val defaultId by viewModel.defaultProfileId.collectAsState()
    val installedApps by viewModel.installedApps.collectAsState()

    val allProfiles = remember(customProfiles) { viewModel.allProfiles() }
    val manufacturers = remember(allProfiles) {
        listOf("All", "Custom") + allProfiles.map { it.manufacturer }.distinct().sorted()
    }

    var searchQuery by remember { mutableStateOf("") }
    var selectedMfr by remember { mutableStateOf("All") }
    var editingProfile by remember { mutableStateOf<DeviceProfile?>(null) }
    var showCreateEditor by remember { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }
    var applyTargetProfile by remember { mutableStateOf<DeviceProfile?>(null) }

    val filtered = remember(allProfiles, searchQuery, selectedMfr) {
        allProfiles.filter { p ->
            val matchesMfr = when (selectedMfr) {
                "All" -> true
                "Custom" -> p.isCustom
                else -> p.manufacturer.equals(selectedMfr, ignoreCase = true)
            }
            val matchesSearch = searchQuery.isBlank() ||
                p.name.contains(searchQuery, true) ||
                p.model.contains(searchQuery, true) ||
                p.manufacturer.contains(searchQuery, true) ||
                p.socName.contains(searchQuery, true)
            matchesMfr && matchesSearch
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Device Profiles") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = { showImportDialog = true },
                        modifier = Modifier.testTag("profile_import_btn")
                    ) {
                        Icon(Icons.Filled.FileUpload, contentDescription = "Import JSON profile")
                    }
                    IconButton(
                        onClick = {
                            viewModel.resetToHost()
                            scope.launch { snackbar.showSnackbar("Default reset to host device") }
                        },
                        modifier = Modifier.testTag("profile_reset_btn")
                    ) {
                        Icon(Icons.Filled.Restore, contentDescription = "Reset to host original")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showCreateEditor = true },
                modifier = Modifier.testTag("profile_create_fab")
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Create custom device profile")
            }
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                // Honest capability disclosure banner
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            Icons.Filled.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Controlled Compatibility Profiles",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "Adjusts guest-visible Build.* & VERSION metadata only. Does NOT spoof IMEI, serial, MAC, attestation, or Play Integrity. Physical CPU, GPU, kernel, ABIs, and sensors remain host hardware.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.88f)
                            )
                        }
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search brand, model, or SoC…") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_search_input")
                )
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    manufacturers.forEach { mfr ->
                        FilterChip(
                            selected = selectedMfr == mfr,
                            onClick = { selectedMfr = mfr },
                            label = { Text(mfr) }
                        )
                    }
                }
            }

            items(filtered, key = { it.id }) { profile ->
                val isDefault = profile.id == defaultId
                DeviceProfileCard(
                    profile = profile,
                    isDefault = isDefault,
                    onSetDefault = {
                        viewModel.setDefault(profile.id)
                        scope.launch { snackbar.showSnackbar("Default profile: ${profile.name}") }
                    },
                    onApplyToApp = { applyTargetProfile = profile },
                    onDuplicate = {
                        viewModel.duplicate(profile)
                        scope.launch { snackbar.showSnackbar("Duplicated as custom profile") }
                    },
                    onEdit = if (profile.isCustom) ({ editingProfile = profile }) else null,
                    onDelete = if (profile.isCustom) ({
                        viewModel.deleteCustom(profile.id)
                        scope.launch { snackbar.showSnackbar("Deleted ${profile.name}") }
                    }) else null,
                    onExport = {
                        val json = viewModel.exportJson(profile)
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("DeviceProfile JSON", json))
                        scope.launch { snackbar.showSnackbar("Copied profile JSON to clipboard") }
                    }
                )
            }

            item { Spacer(modifier = Modifier.height(80.dp)) }
        }
    }

    if (showCreateEditor || editingProfile != null) {
        ProfileEditorDialog(
            initial = editingProfile ?: DeviceProfile(
                id = "",
                name = "Custom Phone",
                manufacturer = "Google",
                brand = "google",
                model = "Pixel 9",
                device = "tokay",
                product = "tokay",
                board = "tokay",
                hardware = "tokay",
                buildId = "AP4A.250105.002",
                fingerprint = "google/tokay/tokay:15/AP4A.250105.002/12701944:user/release-keys",
                androidVersion = "15",
                sdkInt = 35,
                isCustom = true
            ),
            onDismiss = {
                showCreateEditor = false
                editingProfile = null
            },
            onSave = { updated ->
                viewModel.saveCustom(updated)
                showCreateEditor = false
                editingProfile = null
                scope.launch { snackbar.showSnackbar("Saved ${updated.name}") }
            }
        )
    }

    if (showImportDialog) {
        var jsonInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            title = { Text("Import Profile JSON") },
            text = {
                OutlinedTextField(
                    value = jsonInput,
                    onValueChange = { jsonInput = it },
                    label = { Text("Paste DeviceProfile JSON") },
                    minLines = 5,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    val result = viewModel.importJson(jsonInput)
                    showImportDialog = false
                    scope.launch {
                        result.onSuccess { snackbar.showSnackbar("Imported ${it.name}") }
                            .onFailure { snackbar.showSnackbar("Import failed: ${it.message}") }
                    }
                }) { Text("Import") }
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) { Text("Cancel") }
            }
        )
    }

    val toApply = applyTargetProfile
    if (toApply != null) {
        ModalBottomSheet(onDismissRequest = { applyTargetProfile = null }) {
            Column(modifier = Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
                Text(
                    text = "Apply \"${toApply.name}\" to App",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Changes take effect on next app launch (running apps require restart).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
                if (installedApps.isEmpty()) {
                    Text(
                        "No virtual apps installed yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 16.dp)
                    )
                } else {
                    installedApps.forEach { app ->
                        ListItem(
                            headlineContent = { Text(app.appName) },
                            supportingContent = {
                                Text(if (app.isRunning) "${app.packageName} • Running (restart needed)" else app.packageName)
                            },
                            leadingContent = { Icon(Icons.Filled.PhoneAndroid, contentDescription = null) },
                            modifier = Modifier.clickable {
                                val needsRestart = viewModel.applyToApp(app.instanceId, toApply)
                                applyTargetProfile = null
                                scope.launch {
                                    snackbar.showSnackbar(
                                        if (needsRestart) "Applied to ${app.appName}. Restart app to take effect."
                                        else "Applied ${toApply.name} to ${app.appName}."
                                    )
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DeviceProfileCard(
    profile: DeviceProfile,
    isDefault: Boolean,
    onSetDefault: () -> Unit,
    onApplyToApp: () -> Unit,
    onDuplicate: () -> Unit,
    onEdit: (() -> Unit)?,
    onDelete: (() -> Unit)?,
    onExport: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isDefault) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
            else MaterialTheme.colorScheme.surfaceContainerLow
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.PhoneAndroid,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = profile.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (isDefault) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                Icons.Filled.CheckCircle,
                                contentDescription = "Default profile",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    Text(
                        text = "${profile.manufacturer} • ${profile.model} • Android ${profile.androidVersion} (API ${profile.sdkInt})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onExport) {
                    Icon(Icons.Filled.FileDownload, contentDescription = "Export JSON")
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "${profile.resolutionPx} @ ${profile.densityDpi}dpi • ${profile.socName.ifBlank { profile.hardware }}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!isDefault) {
                    OutlinedButton(onClick = onSetDefault) { Text("Set Default") }
                }
                Button(onClick = onApplyToApp) { Text("Apply to App") }
                Spacer(modifier = Modifier.weight(1f))
                IconButton(onClick = onDuplicate) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = "Duplicate profile", modifier = Modifier.size(18.dp))
                }
                if (onEdit != null) {
                    IconButton(onClick = onEdit) {
                        Icon(Icons.Filled.Edit, contentDescription = "Edit profile", modifier = Modifier.size(18.dp))
                    }
                }
                if (onDelete != null) {
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Filled.Delete, contentDescription = "Delete profile", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileEditorDialog(
    initial: DeviceProfile,
    onDismiss: () -> Unit,
    onSave: (DeviceProfile) -> Unit
) {
    var name by remember { mutableStateOf(initial.name) }
    var manufacturer by remember { mutableStateOf(initial.manufacturer) }
    var brand by remember { mutableStateOf(initial.brand) }
    var model by remember { mutableStateOf(initial.model) }
    var device by remember { mutableStateOf(initial.device) }
    var androidVersion by remember { mutableStateOf(initial.androidVersion) }
    var sdkInt by remember { mutableStateOf(initial.sdkInt.toString()) }
    var buildId by remember { mutableStateOf(initial.buildId) }
    var fingerprint by remember { mutableStateOf(initial.fingerprint) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.id.isBlank()) "New Custom Profile" else "Edit Profile") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(name, { name = it }, label = { Text("Display Name") }, singleLine = true)
                OutlinedTextField(manufacturer, { manufacturer = it }, label = { Text("Manufacturer") }, singleLine = true)
                OutlinedTextField(brand, { brand = it }, label = { Text("Brand") }, singleLine = true)
                OutlinedTextField(model, { model = it }, label = { Text("Model") }, singleLine = true)
                OutlinedTextField(device, { device = it }, label = { Text("Device Codename") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(androidVersion, { androidVersion = it }, label = { Text("Android") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(sdkInt, { sdkInt = it.filter(Char::isDigit) }, label = { Text("API") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(buildId, { buildId = it }, label = { Text("Build ID") }, singleLine = true)
                OutlinedTextField(fingerprint, { fingerprint = it }, label = { Text("Fingerprint") }, maxLines = 3)
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(
                    initial.copy(
                        name = name.trim().ifBlank { model.ifBlank { "Custom Profile" } },
                        manufacturer = manufacturer.trim(),
                        brand = brand.trim(),
                        model = model.trim(),
                        device = device.trim(),
                        product = device.trim(),
                        androidVersion = androidVersion.trim().ifBlank { "14" },
                        sdkInt = sdkInt.toIntOrNull()?.coerceIn(21, 40) ?: 34,
                        buildId = buildId.trim(),
                        fingerprint = fingerprint.trim(),
                        isCustom = true
                    )
                )
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
