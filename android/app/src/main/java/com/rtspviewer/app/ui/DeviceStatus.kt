package com.rtspviewer.app.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Battery1Bar
import androidx.compose.material.icons.filled.Battery2Bar
import androidx.compose.material.icons.filled.Battery3Bar
import androidx.compose.material.icons.filled.Battery4Bar
import androidx.compose.material.icons.filled.Battery5Bar
import androidx.compose.material.icons.filled.Battery6Bar
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatteryFull
import androidx.compose.material.icons.filled.SettingsEthernet
import androidx.compose.material.icons.filled.SignalCellular4Bar
import androidx.compose.material.icons.filled.SignalWifi0Bar
import androidx.compose.material.icons.filled.NetworkWifi1Bar
import androidx.compose.material.icons.filled.NetworkWifi2Bar
import androidx.compose.material.icons.filled.NetworkWifi3Bar
import androidx.compose.material.icons.filled.SignalWifi4Bar
import androidx.compose.material.icons.filled.SignalWifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat

private data class BatteryInfo(val percent: Int, val charging: Boolean)

private enum class Transport { WIFI, CELLULAR, ETHERNET, OTHER, OFFLINE }

/** Wi-Fi bars are 0–4; only meaningful for [Transport.WIFI]. */
private data class NetworkInfo(val transport: Transport, val bars: Int)

/** Battery percentage and connection type/strength of this phone – the fullscreen "status bar". */
@Composable
fun DeviceStatusPill() {
    val context = LocalContext.current
    var battery by remember { mutableStateOf<BatteryInfo?>(null) }
    var network by remember { mutableStateOf(NetworkInfo(Transport.OTHER, 0)) }

    DisposableEffect(Unit) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                battery = batteryFrom(intent)
            }
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )?.let { battery = batteryFrom(it) }

        val connectivity = context.getSystemService(ConnectivityManager::class.java)
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(changed: Network, capabilities: NetworkCapabilities) {
                network = networkFrom(context, capabilities)
            }

            override fun onLost(lost: Network) {
                network = NetworkInfo(Transport.OFFLINE, 0)
            }
        }
        connectivity.registerDefaultNetworkCallback(callback, Handler(Looper.getMainLooper()))

        onDispose {
            context.unregisterReceiver(receiver)
            connectivity.unregisterNetworkCallback(callback)
        }
    }

    Row(
        modifier = Modifier
            .height(28.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(OverlayBackground)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val (networkIcon, networkTint) = networkIcon(network)
        Icon(networkIcon, contentDescription = null, tint = networkTint, modifier = Modifier.size(16.dp))
        battery?.let { info ->
            Text("${info.percent}%", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            val (batteryIcon, batteryTint) = batteryIcon(info)
            Icon(batteryIcon, contentDescription = null, tint = batteryTint, modifier = Modifier.size(16.dp))
        }
    }
}

private fun batteryFrom(intent: Intent): BatteryInfo? {
    val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
    val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
    if (level < 0 || scale <= 0) return null
    val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
    val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
    return BatteryInfo(percent = level * 100 / scale, charging = charging)
}

private fun networkFrom(context: Context, capabilities: NetworkCapabilities): NetworkInfo = when {
    capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkInfo(Transport.WIFI, wifiBars(context, capabilities))
    capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkInfo(Transport.CELLULAR, 0)
    capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> NetworkInfo(Transport.ETHERNET, 0)
    else -> NetworkInfo(Transport.OTHER, 0)
}

@Suppress("DEPRECATION")
private fun wifiBars(context: Context, capabilities: NetworkCapabilities): Int {
    val rssi = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        capabilities.signalStrength
    } else {
        context.applicationContext.getSystemService(WifiManager::class.java)?.connectionInfo?.rssi
            ?: NetworkCapabilities.SIGNAL_STRENGTH_UNSPECIFIED
    }
    return when {
        rssi == NetworkCapabilities.SIGNAL_STRENGTH_UNSPECIFIED -> 4
        rssi >= -55 -> 4
        rssi >= -66 -> 3
        rssi >= -77 -> 2
        rssi >= -88 -> 1
        else -> 0
    }
}

private fun networkIcon(network: NetworkInfo): Pair<ImageVector, Color> = when (network.transport) {
    Transport.WIFI -> when (network.bars) {
        4 -> Icons.Filled.SignalWifi4Bar
        3 -> Icons.Filled.NetworkWifi3Bar
        2 -> Icons.Filled.NetworkWifi2Bar
        1 -> Icons.Filled.NetworkWifi1Bar
        else -> Icons.Filled.SignalWifi0Bar
    } to Color.White
    Transport.CELLULAR -> Icons.Filled.SignalCellular4Bar to Color.White
    Transport.ETHERNET -> Icons.Filled.SettingsEthernet to Color.White
    Transport.OTHER -> Icons.Filled.SignalWifi4Bar to Color.White
    Transport.OFFLINE -> Icons.Filled.SignalWifiOff to Color(0xFFFF5252)
}

private fun batteryIcon(info: BatteryInfo): Pair<ImageVector, Color> = when {
    info.charging -> Icons.Filled.BatteryChargingFull to Color(0xFF66BB6A)
    info.percent >= 95 -> Icons.Filled.BatteryFull to Color.White
    info.percent >= 85 -> Icons.Filled.Battery6Bar to Color.White
    info.percent >= 70 -> Icons.Filled.Battery5Bar to Color.White
    info.percent >= 55 -> Icons.Filled.Battery4Bar to Color.White
    info.percent >= 40 -> Icons.Filled.Battery3Bar to Color.White
    info.percent >= 25 -> Icons.Filled.Battery2Bar to Color.White
    info.percent > 10 -> Icons.Filled.Battery1Bar to Color(0xFFFF5252)
    else -> Icons.Filled.BatteryAlert to Color(0xFFFF5252)
}
