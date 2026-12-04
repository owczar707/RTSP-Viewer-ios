package com.rtspviewer.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rtspviewer.app.data.StreamRepository
import com.rtspviewer.app.ui.PlayerScreen
import com.rtspviewer.app.ui.RtspViewerTheme
import com.rtspviewer.app.ui.StreamListScreen

class MainActivity : ComponentActivity() {
    private val repository by lazy { StreamRepository(applicationContext) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            RtspViewerTheme {
                App(repository)
            }
        }
    }
}

@Composable
private fun App(repository: StreamRepository) {
    val streams by repository.streams.collectAsStateWithLifecycle()
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    val open = openId?.let { id -> streams.firstOrNull { it.id == id } }

    if (open != null) {
        BackHandler { openId = null }
        PlayerScreen(stream = open, onBack = { openId = null })
    } else {
        StreamListScreen(streams = streams, repository = repository, onOpen = { openId = it.id })
    }
}
