package com.nextvm.feature.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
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
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nextvm.core.model.CameraModeCompat
import com.nextvm.core.model.CompatCheckItem
import com.nextvm.core.model.CompatStatus
import com.nextvm.core.model.HostCameraSnapshot
import com.nextvm.core.virtualization.engine.VirtualEngine
import kotlinx.coroutines.launch

/**
 * Compatibility Dashboard showing honest PASS / PARTIAL / UNSUPPORTED verdicts
 * for physical host hardware, virtual device identity (e.g. Samsung Galaxy S25 Ultra),
 * Samsung framework compatibility, real Camera2 hardware bridge, native libraries,
 * permissions, security limits, provider init truth, and last crash diagnostics.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CompatibilityDashboardScreen(
    engine: VirtualEngine,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var report by remember { mutableStateOf(engine.generateCompatibilityReport()) }
    var probeInProgress by remember { mutableStateOf(false) }

    val exportedText = remember(report) { engine.compatibilityReportGenerator.exportAsText(report) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Compatibility Dashboard") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            report = engine.generateCompatibilityReport()
                            scope.launch { snackbar.showSnackbar("Refreshed hardware & compatibility checks") }
                        },
                        modifier = Modifier.testTag("compat_refresh_btn")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh compatibility report")
                    }
                    IconButton(
                        onClick = {
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "SecondSpace Compatibility Report")
                                putExtra(Intent.EXTRA_TEXT, exportedText)
                            }
                            context.startActivity(
                                Intent.createChooser(send, "Export Compatibility Report")
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        },
                        modifier = Modifier.testTag("compat_export_btn")
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = "Export compatibility report")
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SummaryHeaderCard(
                    verdict = report.overallSamsungCameraVerdict,
                    passCount = report.passCount,
                    partialCount = report.partialCount,
                    unsupportedCount = report.unsupportedCount,
                    onCopyReport = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("Compatibility Report", exportedText))
                        scope.launch { snackbar.showSnackbar("Copied compatibility report") }
                    },
                    probeInProgress = probeInProgress,
                    onProbeCamera2 = {
                        probeInProgress = true
                        engine.camera2Bridge.probeDefaultCamera(
                            context = context,
                            permissionManager = engine.getPermissionManager()
                        ) { result ->
                            probeInProgress = false
                            report = engine.generateCompatibilityReport()
                            scope.launch {
                                result.onSuccess { msg -> snackbar.showSnackbar(msg) }
                                result.onFailure { err -> snackbar.showSnackbar(err.message ?: "Camera2 probe failed") }
                            }
                        }
                    }
                )
            }

            sectionHeader("Physical Host Hardware")
            items(report.physicalHostSummary, key = { it.id }) { CompatCheckCard(it) }

            sectionHeader("Virtual Device Profile")
            items(report.virtualProfileSummary, key = { it.id }) { CompatCheckCard(it) }

            sectionHeader("Samsung Framework & Runtime Integrity")
            items(report.samsungFrameworkChecks, key = { it.id }) { CompatCheckCard(it) }

            sectionHeader("Camera2 Hardware Bridge")
            items(report.cameraBridgeChecks, key = { it.id }) { CompatCheckCard(it) }
            if (report.hostCameras.isNotEmpty()) {
                items(report.hostCameras, key = { "cam_${it.cameraId}" }) { HostCameraCard(it) }
            }

            sectionHeader("Samsung Camera Mode Compatibility")
            items(report.cameraModes, key = { "mode_${it.modeName}" }) { CameraModeCard(it) }

            sectionHeader("Native Libraries & Sensors")
            items(report.nativeLibraryChecks, key = { it.id }) { CompatCheckCard(it) }

            sectionHeader("Real Host Permissions")
            items(report.permissionChecks, key = { it.id }) { CompatCheckCard(it) }

            sectionHeader("Security & Platform Limitations")
            items(report.securityLimitations, key = { it.id }) { CompatCheckCard(it) }

            sectionHeader("Last Diagnostics")
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Provider Initialization",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = report.lastProviderInitSummary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Last Crash",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = report.lastCrashSummary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.sectionHeader(title: String) {
    item {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = 6.dp)
        )
    }
}

@Composable
private fun SummaryHeaderCard(
    verdict: CompatStatus,
    passCount: Int,
    partialCount: Int,
    unsupportedCount: Int,
    probeInProgress: Boolean,
    onProbeCamera2: () -> Unit,
    onCopyReport: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.CameraAlt,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(28.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Samsung Camera Bridge: ${verdict.label}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = "Real hardware probe & honest One UI dependency audit",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                VerdictChip("PASS", passCount, Color(0xFF15803D))
                VerdictChip("PARTIAL", partialCount, Color(0xFFB45309))
                VerdictChip("UNSUPPORTED", unsupportedCount, Color(0xFFB91C1C))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = onProbeCamera2,
                    enabled = !probeInProgress,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("compat_probe_camera_btn")
                ) {
                    Text(if (probeInProgress) "Probing…" else "Test Camera2")
                }
                OutlinedButton(
                    onClick = onCopyReport,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Copy Report")
                }
            }
        }
    }
}

@Composable
private fun VerdictChip(label: String, count: Int, tint: Color) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = tint.copy(alpha = 0.14f)
    ) {
        Text(
            text = "$label: $count",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = tint,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun CompatCheckCard(item: CompatCheckItem) {
    val (tint, icon) = statusStyle(item.status)
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = item.status.label, tint = tint, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                Surface(shape = RoundedCornerShape(8.dp), color = tint.copy(alpha = 0.14f)) {
                    Text(
                        text = item.status.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = tint,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }
            Text(
                text = item.summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (item.details.isNotBlank()) {
                Text(
                    text = item.details,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (item.remediation.isNotBlank()) {
                Text(
                    text = "Tip: ${item.remediation}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun HostCameraCard(cam: HostCameraSnapshot) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = "Camera ${cam.cameraId} — ${cam.lensFacing} (${cam.hardwareLevel})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Photo: ${cam.maxPhotoSize} (${cam.supportedPhotoSizesCount}) • Video: ${cam.maxVideoSize} (${cam.supportedVideoSizesCount})",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "Zoom: ${String.format("%.1f", cam.maxDigitalZoom)}× • Flash=${cam.hasFlash} • AF=${cam.supportsAutofocus} • AE=${cam.supportsAutoExposure} • OIS=${cam.supportsOis} • RAW=${cam.supportsRaw}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (cam.supportedFpsRanges.isNotEmpty()) {
                Text(
                    text = "FPS: ${cam.supportedFpsRanges.joinToString()}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun CameraModeCard(mode: CameraModeCompat) {
    val (tint, icon) = statusStyle(mode.status)
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(icon, contentDescription = mode.status.label, tint = tint, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = mode.modeName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = mode.reason,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = mode.status.label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = tint
            )
        }
    }
}

private fun statusStyle(status: CompatStatus) = when (status) {
    CompatStatus.PASS -> Color(0xFF15803D) to Icons.Filled.CheckCircle
    CompatStatus.PARTIAL -> Color(0xFFB45309) to Icons.Filled.Warning
    CompatStatus.UNSUPPORTED -> Color(0xFFB91C1C) to Icons.Filled.ErrorOutline
}
