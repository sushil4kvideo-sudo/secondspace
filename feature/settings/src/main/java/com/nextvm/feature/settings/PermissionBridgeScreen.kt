package com.nextvm.feature.settings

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.nextvm.core.common.HostPermissionInspector
import com.nextvm.core.model.GuestPermissionRequest
import com.nextvm.core.model.PermissionBridgeEntry
import com.nextvm.core.model.PermissionSupportStatus
import com.nextvm.core.model.RealPermissionGrantState

/**
 * Displays the REAL physical Android host permission status for every category
 * supported (or honestly unsupported) by the SecondSpace Permission Bridge.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PermissionBridgeScreen(
    onNavigateBack: () -> Unit,
    onRequestRuntimePermission: (String) -> Unit,
    onOpenSpecialSettings: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var entries by remember { mutableStateOf(HostPermissionInspector.buildBridgeEntries(context)) }

    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            entries = HostPermissionInspector.buildBridgeEntries(context)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Real Permission Bridge") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = { entries = HostPermissionInspector.buildBridgeEntries(context) },
                        modifier = Modifier.testTag("perm_refresh_btn")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh host permission status")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
                        Icon(Icons.Filled.Security, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Zero Fake Grants",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "Guest apps inside SecondSpace only receive permissions actually granted on your physical Android device via the real OS prompt or Settings screen.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.88f)
                            )
                        }
                    }
                }
            }

            items(entries, key = { it.permission }) { entry ->
                PermissionBridgeCard(
                    entry = entry,
                    onRequest = {
                        when (entry.supportStatus) {
                            PermissionSupportStatus.RUNTIME_SUPPORTED ->
                                onRequestRuntimePermission(entry.permission)
                            PermissionSupportStatus.SPECIAL_SETTINGS ->
                                onOpenSpecialSettings(entry.permission)
                            else -> Unit
                        }
                    }
                )
            }

            item { Spacer(modifier = Modifier.height(20.dp)) }
        }
    }
}

@Composable
private fun PermissionBridgeCard(
    entry: PermissionBridgeEntry,
    onRequest: () -> Unit
) {
    val (statusLabel, statusTint, icon) = when (entry.hostState) {
        RealPermissionGrantState.GRANTED ->
            Triple("Granted on host", MaterialTheme.colorScheme.primary, Icons.Filled.CheckCircle)
        RealPermissionGrantState.PARTIALLY_GRANTED ->
            Triple("Partial access", MaterialTheme.colorScheme.tertiary, Icons.Filled.Info)
        RealPermissionGrantState.NOT_REQUIRED_ON_API ->
            Triple("Not required on API", MaterialTheme.colorScheme.primary, Icons.Filled.CheckCircle)
        RealPermissionGrantState.UNSUPPORTED ->
            Triple("Unsupported (System-only)", MaterialTheme.colorScheme.outline, Icons.Filled.Block)
        RealPermissionGrantState.PERMANENTLY_DENIED ->
            Triple("Blocked in Settings", MaterialTheme.colorScheme.error, Icons.Filled.Warning)
        RealPermissionGrantState.DENIED ->
            Triple("Not granted", MaterialTheme.colorScheme.error, Icons.Filled.Warning)
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = statusTint, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = entry.displayName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "${entry.category} • $statusLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = statusTint
                    )
                }
                if (entry.supportStatus == PermissionSupportStatus.RUNTIME_SUPPORTED &&
                    entry.hostState != RealPermissionGrantState.GRANTED
                ) {
                    FilledTonalButton(onClick = onRequest) { Text("Allow") }
                } else if (entry.supportStatus == PermissionSupportStatus.SPECIAL_SETTINGS) {
                    FilledTonalButton(onClick = onRequest) {
                        Icon(Icons.Filled.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (entry.hostState == RealPermissionGrantState.GRANTED) "Manage" else "Open")
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = entry.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * SecondSpace rationale dialog displayed BEFORE triggering the REAL Android OS
 * runtime permission dialog or Settings screen for a requesting guest instance.
 */
@Composable
fun HostPermissionRationaleDialog(
    request: GuestPermissionRequest,
    onContinueToOsDialog: () -> Unit,
    onDeny: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDeny,
        icon = { Icon(Icons.Filled.Security, contentDescription = null) },
        title = {
            Text("${request.appName} requests permission", fontWeight = FontWeight.SemiBold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Package: ${request.packageName}\nInstance: ${request.instanceId.takeLast(8)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (request.rationale.isNotBlank()) {
                    Text(request.rationale, style = MaterialTheme.typography.bodySmall)
                }
                request.permissions.forEach { perm ->
                    val status = HostPermissionInspector.classify(perm)
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = HostPermissionInspector.getDisplayName(perm),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = when (status) {
                                    PermissionSupportStatus.SPECIAL_SETTINGS -> "Opens real Android Settings screen"
                                    PermissionSupportStatus.UNSUPPORTED_SYSTEM_ONLY -> "Cannot be delegated (system-only)"
                                    else -> "Triggers real Android OS dialog"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onContinueToOsDialog,
                modifier = Modifier.testTag("perm_rationale_continue_btn")
            ) {
                Text("Continue to Android Prompt")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDeny,
                modifier = Modifier.testTag("perm_rationale_deny_btn")
            ) {
                Text("Deny")
            }
        }
    )
}
