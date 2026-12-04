package com.rtspviewer.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rtspviewer.app.player.StreamPlayer
import java.util.Locale

internal val OverlayBackground = Color.Black.copy(alpha = 0.5f)

/**
 * Controls over the video: touch-lock padlock top-left, status badge top-right (with the phone's
 * battery and network below it in fullscreen), reconnect button bottom-left, fullscreen button
 * bottom-right. While the touch lock is on only the status stays – [TouchLockLayer] shows the padlock.
 */
@Composable
fun PlayerOverlay(
    ui: StreamPlayer.Ui,
    fullscreen: Boolean,
    touchLocked: Boolean,
    onLock: () -> Unit,
    onReconnect: () -> Unit,
    onToggleFullscreen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier.padding(10.dp)) {
        Column(
            modifier = Modifier.align(Alignment.TopEnd),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            StatusBadge(ui)
            if (fullscreen) DeviceStatusPill()
        }
        if (touchLocked) return@Box
        OverlayButton(
            icon = Icons.Filled.LockOpen,
            description = "Zablokuj dotyk",
            onClick = onLock,
            modifier = Modifier.align(Alignment.TopStart),
        )
        OverlayButton(
            icon = Icons.Filled.Refresh,
            description = "Połącz ponownie z kamerą",
            onClick = onReconnect,
            modifier = Modifier.align(Alignment.BottomStart),
        )
        OverlayButton(
            icon = if (fullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
            description = if (fullscreen) "Zamknij pełny ekran" else "Pełny ekran",
            onClick = onToggleFullscreen,
            modifier = Modifier.align(Alignment.BottomEnd),
        )
    }
}

@Composable
private fun OverlayButton(icon: ImageVector, description: String, onClick: () -> Unit, modifier: Modifier) {
    Box(
        modifier = modifier
            .systemGestureExclusion()
            .size(48.dp)
            .clip(CircleShape)
            .background(OverlayBackground)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = description, tint = Color.White, modifier = Modifier.size(26.dp))
    }
}

/** Spinner while connecting or stalled, stop when disconnected, LIVE arrow, forward while catching up. */
@Composable
fun StatusBadge(ui: StreamPlayer.Ui) {
    val description = statusTitle(ui)
    val semantics = Modifier.semantics { contentDescription = description }
    when (ui.status) {
        StreamPlayer.Status.CONNECTING, StreamPlayer.Status.BUFFERING -> Box(
            modifier = semantics.size(34.dp).clip(CircleShape).background(OverlayBackground),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
        }
        StreamPlayer.Status.LIVE -> Pill(semantics, Icons.Filled.PlayArrow, "LIVE", Color(0xFFE53935))
        StreamPlayer.Status.CATCHING_UP -> Pill(
            semantics,
            Icons.Filled.FastForward,
            String.format(Locale.US, "%.1f×", ui.rate),
            Color(0xFFFB8C00),
        )
        StreamPlayer.Status.IDLE, StreamPlayer.Status.DISCONNECTED -> Box(
            modifier = semantics.size(34.dp).clip(CircleShape).background(OverlayBackground),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.Stop, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun Pill(modifier: Modifier, icon: ImageVector, text: String, color: Color) {
    Row(
        modifier = modifier
            .height(28.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(color.copy(alpha = 0.9f))
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
        Text(text, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

fun statusTitle(ui: StreamPlayer.Ui): String = when (ui.status) {
    StreamPlayer.Status.IDLE -> "Zatrzymany"
    StreamPlayer.Status.CONNECTING -> "Łączenie…"
    StreamPlayer.Status.BUFFERING -> "Oczekiwanie na obraz…"
    StreamPlayer.Status.LIVE -> "Na żywo"
    StreamPlayer.Status.CATCHING_UP -> String.format(Locale.US, "Nadrabianie opóźnienia (%.1f×)", ui.rate)
    StreamPlayer.Status.DISCONNECTED -> "Brak połączenia"
}
