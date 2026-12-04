package com.rtspviewer.app.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.provider.Settings
import android.view.OrientationEventListener
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rtspviewer.app.data.RtspUrl
import com.rtspviewer.app.data.StreamItem
import com.rtspviewer.app.player.StreamPlayer

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(stream: StreamItem, onBack: () -> Unit) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val player = remember(stream.id) { StreamPlayer(context) }
    val ui by player.ui.collectAsStateWithLifecycle()
    var fullscreen by rememberSaveable { mutableStateOf(false) }
    var touchLocked by rememberSaveable { mutableStateOf(false) }
    val uri = remember(stream) { RtspUrl.withCredentials(stream.url, stream.username, stream.password) }

    // Play while the app is visible; stop in the background, resume on return. With the touch
    // lock on, a screen-off caused by the power button is undone at once, so keep the stream going.
    val lifecycleOwner = LocalLifecycleOwner.current
    val keepPlayingWhenScreenOff by rememberUpdatedState(touchLocked)
    DisposableEffect(lifecycleOwner, uri) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> player.start(uri)
                Lifecycle.Event.ON_STOP ->
                    if (!(keepPlayingWhenScreenOff && !context.isScreenOn())) player.stop()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) player.start(uri)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    DisposableEffect(player) {
        onDispose { player.release() }
    }

    KeepScreenOn(activity)
    ShowOverLockScreen(activity)
    KeepScreenOnAgainstPowerButton(enabled = touchLocked, context = context)
    val pinned = rememberAppPinnedWhileLocked(activity, enabled = touchLocked)
    FullscreenWindow(activity, fullscreen)
    // Turning the phone sideways enters fullscreen, turning it back leaves it (like the iOS app).
    DeviceRotation { landscape -> fullscreen = landscape }
    BackHandler(enabled = fullscreen) { fullscreen = false }
    // Registered last so it wins: while the touch lock is on, Back does nothing.
    BackHandler(enabled = touchLocked) { }

    Box(Modifier.fillMaxSize()) {
        PlayerContent(
            stream = stream,
            player = player,
            ui = ui,
            fullscreen = fullscreen,
            touchLocked = touchLocked,
            onLock = { touchLocked = true },
            onFullscreenChange = { fullscreen = it },
            onBack = onBack,
        )
        if (touchLocked) {
            TouchLockLayer(
                onUnlock = { touchLocked = false },
                pinned = pinned,
                onPin = { activity?.pinApp() },
                onOpenSettings = { context.openPinningSettings() },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlayerContent(
    stream: StreamItem,
    player: StreamPlayer,
    ui: StreamPlayer.Ui,
    fullscreen: Boolean,
    touchLocked: Boolean,
    onLock: () -> Unit,
    onFullscreenChange: (Boolean) -> Unit,
    onBack: () -> Unit,
) {
    if (fullscreen) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            ZoomableVideo(player, Modifier.fillMaxSize())
            PlayerOverlay(
                ui = ui,
                fullscreen = true,
                touchLocked = touchLocked,
                onLock = onLock,
                onReconnect = player::reconnect,
                onToggleFullscreen = { onFullscreenChange(false) },
                modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.displayCutout),
            )
        }
    } else {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(stream.name) },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Wstecz")
                        }
                    },
                )
            },
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding)) {
                // Video box follows the camera's aspect ratio (clamped so portrait cameras don't fill the screen).
                val aspect = if (ui.width > 0 && ui.height > 0) {
                    (ui.width.toFloat() / ui.height).coerceIn(1f, 2.4f)
                } else {
                    16f / 9f
                }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(aspect)
                        .background(Color.Black)
                        .clipToBounds(),
                ) {
                    ZoomableVideo(player, Modifier.fillMaxSize())
                    PlayerOverlay(
                        ui = ui,
                        fullscreen = false,
                        touchLocked = touchLocked,
                        onLock = onLock,
                        onReconnect = player::reconnect,
                        onToggleFullscreen = { onFullscreenChange(true) },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                StreamDetails(stream, ui, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun KeepScreenOn(activity: Activity?) {
    DisposableEffect(activity) {
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
}

/** Fullscreen: landscape, system bars hidden (swipe from the edge shows them briefly). */
@Composable
private fun FullscreenWindow(activity: Activity?, fullscreen: Boolean) {
    LaunchedEffect(activity, fullscreen) {
        val window = activity?.window ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        if (fullscreen) {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
    }
    DisposableEffect(activity) {
        onDispose {
            val window = activity?.window ?: return@onDispose
            WindowCompat.getInsetsController(window, window.decorView).show(WindowInsetsCompat.Type.systemBars())
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }
}

/**
 * Reports when the phone is physically turned between portrait and landscape, even while the
 * screen orientation is locked. Respects the system auto-rotate switch.
 */
@Composable
private fun DeviceRotation(onChange: (landscape: Boolean) -> Unit) {
    val context = LocalContext.current
    val currentOnChange by rememberUpdatedState(onChange)
    DisposableEffect(context) {
        var last: Boolean? = null
        val listener = object : OrientationEventListener(context) {
            override fun onOrientationChanged(degrees: Int) {
                if (degrees == ORIENTATION_UNKNOWN) return
                val autoRotate = Settings.System.getInt(
                    context.contentResolver,
                    Settings.System.ACCELEROMETER_ROTATION,
                    0,
                ) == 1
                if (!autoRotate) return
                val landscape = when {
                    degrees in 60..120 || degrees in 240..300 -> true
                    degrees <= 30 || degrees >= 330 -> false
                    else -> return // diagonal or upside down: ignore
                }
                val previous = last
                last = landscape
                if (previous != null && previous != landscape) currentOnChange(landscape)
            }
        }
        if (listener.canDetectOrientation()) listener.enable()
        onDispose { listener.disable() }
    }
}

private fun Context.findActivity(): Activity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}
