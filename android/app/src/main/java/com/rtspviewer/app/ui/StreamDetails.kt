package com.rtspviewer.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.rtspviewer.app.data.RtspUrl
import com.rtspviewer.app.data.StreamItem
import com.rtspviewer.app.player.StreamPlayer
import java.util.Locale

/** Information shown under the video in the normal (non-fullscreen) layout. */
@Composable
fun StreamDetails(stream: StreamItem, ui: StreamPlayer.Ui, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Section("Stan")
        InfoRow("Status", statusTitle(ui))
        ui.message?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        Section("Strumień")
        InfoRow("Kodek wideo", ui.videoCodec)
        InfoRow("Dźwięk", ui.audioCodec)
        InfoRow("Rozdzielczość", if (ui.width > 0) "${ui.width}×${ui.height}" else "—")
        InfoRow("Klatki/s", if (ui.framesPerSecond > 0) String.format(Locale.US, "%.0f", ui.framesPerSecond) else "—")
        InfoRow("Bufor", "${ui.bufferMs} ms")
        InfoRow("Tempo zegara", String.format(Locale.US, "%.2f×", ui.clockRate))
        InfoRow("Przeskoki do „na żywo”", ui.liveJumps.toString())
        InfoRow("Ponowne połączenia", ui.reconnects.toString())

        Section("Adres")
        SelectionContainer {
            Text(RtspUrl.redacted(stream.url), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
        }

        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        Text(
            "Rozsuń dwa palce, aby przybliżyć obraz. Dwukrotne stuknięcie przybliża lub przywraca widok.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Section(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 8.dp),
    )
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.End)
    }
}
