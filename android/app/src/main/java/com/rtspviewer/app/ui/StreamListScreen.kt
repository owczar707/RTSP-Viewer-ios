package com.rtspviewer.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rtspviewer.app.data.RtspUrl
import com.rtspviewer.app.data.StreamItem
import com.rtspviewer.app.data.StreamRepository

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StreamListScreen(
    streams: List<StreamItem>,
    repository: StreamRepository,
    onOpen: (StreamItem) -> Unit,
) {
    var creating by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<StreamItem?>(null) }
    var deleting by remember { mutableStateOf<StreamItem?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Kamery") },
                actions = {
                    IconButton(onClick = { creating = true }) {
                        Icon(Icons.Filled.Add, contentDescription = "Dodaj strumień")
                    }
                },
            )
        },
    ) { padding ->
        if (streams.isEmpty()) {
            EmptyState(Modifier.fillMaxSize().padding(padding), onAdd = { creating = true })
        } else {
            LazyColumn(Modifier.fillMaxSize().padding(padding)) {
                itemsIndexed(streams, key = { _, item -> item.id }) { index, stream ->
                    StreamRow(
                        stream = stream,
                        canMoveUp = index > 0,
                        canMoveDown = index < streams.lastIndex,
                        onOpen = { onOpen(stream) },
                        onEdit = { editing = stream },
                        onDelete = { deleting = stream },
                        onMove = { delta -> repository.move(stream.id, delta) },
                    )
                    HorizontalDivider()
                }
            }
        }
    }

    if (creating) {
        StreamEditorDialog(
            initial = null,
            onDismiss = { creating = false },
            onSave = { repository.upsert(it); creating = false },
        )
    }
    editing?.let { stream ->
        StreamEditorDialog(
            initial = stream,
            onDismiss = { editing = null },
            onSave = { repository.upsert(it); editing = null },
        )
    }
    deleting?.let { stream ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Usunąć „${stream.name}”?") },
            confirmButton = {
                TextButton(onClick = { repository.delete(stream.id); deleting = null }) { Text("Usuń") }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }) { Text("Anuluj") }
            },
        )
    }
}

@Composable
private fun EmptyState(modifier: Modifier, onAdd: () -> Unit) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(32.dp),
        ) {
            Icon(Icons.Filled.VideocamOff, contentDescription = null, modifier = Modifier.size(64.dp))
            Text("Brak strumieni", style = MaterialTheme.typography.titleLarge)
            Text(
                "Dodaj adres RTSP swojej kamery i nadaj mu przyjazną nazwę.",
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodyMedium,
            )
            Button(onClick = onAdd) { Text("Dodaj strumień") }
        }
    }
}

@Composable
private fun StreamRow(
    stream: StreamItem,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onMove: (Int) -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    ListItem(
        modifier = Modifier.clickable(onClick = onOpen),
        leadingContent = { Icon(Icons.Filled.Videocam, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        headlineContent = { Text(stream.name) },
        supportingContent = {
            Text(RtspUrl.redacted(stream.url), maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        trailingContent = {
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Filled.MoreVert, contentDescription = "Więcej")
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(text = { Text("Edytuj") }, onClick = { menuOpen = false; onEdit() })
                    if (canMoveUp) {
                        DropdownMenuItem(text = { Text("Przesuń w górę") }, onClick = { menuOpen = false; onMove(-1) })
                    }
                    if (canMoveDown) {
                        DropdownMenuItem(text = { Text("Przesuń w dół") }, onClick = { menuOpen = false; onMove(1) })
                    }
                    DropdownMenuItem(
                        text = { Text("Kopiuj adres") },
                        onClick = { menuOpen = false; clipboard.setText(AnnotatedString(stream.url)) },
                    )
                    DropdownMenuItem(text = { Text("Usuń") }, onClick = { menuOpen = false; onDelete() })
                }
            }
        },
    )
}
