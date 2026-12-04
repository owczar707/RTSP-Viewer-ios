package com.rtspviewer.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val UNLOCK_HOLD_MS = 3_000f

/**
 * Covers the whole screen and swallows every touch while the touch lock is on – the Android
 * counterpart of iOS Guided Access. Unlock by holding the padlock for 3 seconds.
 */
@Composable
fun TouchLockLayer(onUnlock: () -> Unit, modifier: Modifier = Modifier) {
    var hintShownAt by remember { mutableIntStateOf(0) }
    var progress by remember { mutableFloatStateOf(0f) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(hintShownAt) {
        if (hintShownAt > 0) {
            delay(2_500)
            hintShownAt = 0
        }
    }

    Box(
        modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.type == PointerEventType.Press) hintShownAt++
                        event.changes.forEach { it.consume() }
                    }
                }
            },
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(10.dp)
                .size(44.dp)
                .clip(CircleShape)
                .background(OverlayBackground)
                .semantics { contentDescription = "Ekran zablokowany – przytrzymaj 3 sekundy, aby odblokować" }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onPress = {
                            val hold = scope.launch {
                                val start = withFrameMillis { it }
                                while (progress < 1f) {
                                    progress = ((withFrameMillis { it } - start) / UNLOCK_HOLD_MS).coerceAtMost(1f)
                                }
                                onUnlock()
                            }
                            tryAwaitRelease()
                            hold.cancel()
                            progress = 0f
                        },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            if (progress > 0f) {
                CircularProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.size(40.dp),
                    color = Color.White,
                    strokeWidth = 3.dp,
                )
            }
            Icon(Icons.Filled.Lock, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
        }

        if (hintShownAt > 0) {
            Text(
                "Ekran zablokowany – przytrzymaj kłódkę 3 s, aby odblokować",
                color = Color.White,
                fontSize = 14.sp,
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(12.dp))
                    .background(OverlayBackground)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            )
        }
    }
}
