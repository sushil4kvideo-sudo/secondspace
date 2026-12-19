package com.nextvm.feature.launcher

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatteryFull
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class LiveDeviceStatus(
    val timeText: String = "",
    val batteryPct: Int = 100,
    val isCharging: Boolean = false,
    val isWifi: Boolean = false,
    val isCellular: Boolean = false
)

/**
 * Virtual phone status bar showing live time, REAL host battery state,
 * REAL host connectivity state, and the active virtual device profile badge.
 */
@Composable
fun VirtualStatusBar(
    activeProfileName: String,
    onProfileClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var status by remember { mutableStateOf(readLiveStatus(context)) }
    var tick by remember { mutableIntStateOf(0) }

    LaunchedEffect(tick) {
        status = readLiveStatus(context)
        delay(15_000L)
        tick++
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = status.timeText,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White
            )
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
                shape = RoundedCornerShape(50),
                color = Color.White.copy(alpha = 0.16f),
                modifier = Modifier
                    .clickable(onClick = onProfileClick)
                    .testTag("status_profile_chip")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.PhoneAndroid,
                        contentDescription = "Active virtual device profile",
                        tint = Color.White,
                        modifier = Modifier.size(12.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = activeProfileName,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val netIcon = when {
                status.isWifi -> Icons.Filled.Wifi
                status.isCellular -> Icons.Filled.SignalCellularAlt
                else -> Icons.Filled.WifiOff
            }
            val netDesc = when {
                status.isWifi -> "Connected to Wi-Fi"
                status.isCellular -> "Connected to mobile network"
                else -> "Offline"
            }
            Icon(
                imageVector = netIcon,
                contentDescription = netDesc,
                tint = Color.White.copy(alpha = if (status.isWifi || status.isCellular) 0.95f else 0.55f),
                modifier = Modifier.size(16.dp)
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "${status.batteryPct}%",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                    color = Color.White.copy(alpha = 0.95f)
                )
                Icon(
                    imageVector = when {
                        status.isCharging -> Icons.Filled.BatteryChargingFull
                        status.batteryPct >= 80 -> Icons.Filled.BatteryFull
                        else -> Icons.Filled.BatteryStd
                    },
                    contentDescription = if (status.isCharging) "Battery charging" else "Battery level",
                    tint = if (status.isCharging) Color(0xFF6EE7B7) else Color.White,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

private fun readLiveStatus(context: Context): LiveDeviceStatus {
    val timeText = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())

    var batteryPct = 100
    var charging = false
    try {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        if (intent != null) {
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            if (level >= 0 && scale > 0) {
                batteryPct = ((level * 100f) / scale).toInt().coerceIn(0, 100)
            }
            val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL
        }
    } catch (_: Exception) {
    }

    var wifi = false
    var cellular = false
    try {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
        if (caps != null) {
            wifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
            cellular = caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
        }
    } catch (_: Exception) {
    }

    return LiveDeviceStatus(
        timeText = timeText,
        batteryPct = batteryPct,
        isCharging = charging,
        isWifi = wifi,
        isCellular = cellular
    )
}
