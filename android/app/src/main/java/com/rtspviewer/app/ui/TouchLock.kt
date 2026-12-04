package com.rtspviewer.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.systemGestureExclusion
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
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val UNLOCK_HOLD_MS = 2_000f
private const val PANEL_VISIBLE_MS = 5_000L
private const val PIN_WARNING_DELAY_MS = 4_000L

/**
 * Covers the whole screen and swallows every touch while the touch lock is on – the Android
 * counterpart of iOS Guided Access. A touch anywhere shows a large unlock button in the middle;
 * holding it (or the small padlock in the corner) for 2 seconds unlocks.
 */
@Composable
fun TouchLockLayer(
    onUnlock: () -> Unit,
    pinned: Boolean,
    onPin: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var panelShownAt by remember { mutableIntStateOf(0) }
    var progress by remember { mutableFloatStateOf(0f) }
    // Give Android's "pin this app?" question a moment before warning that pinning is off.
    var showPinWarning by remember { mutableStateOf(false) }
    LaunchedEffect(pinned) {
        showPinWarning = false
        if (!pinned) {
            delay(PIN_WARNING_DELAY_MS)
            showPinWarning = true
        }
    }
    val scope = rememberCoroutineScope()
    val currentOnUnlock by rememberUpdatedState(onUnlock)

    // Hide the unlock panel a few seconds after the last touch, but never in the middle of a hold.
    LaunchedEffect(panelShownAt) {
        if (panelShownAt > 0) {
            delay(PANEL_VISIBLE_MS)
            while (progress > 0f) delay(200)
            panelShownAt = 0
        }
    }

    // Shared by both unlock buttons: the finger may drift while holding, only lifting it cancels.
    val holdToUnlock = Modifier.pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            val hold = scope.launch {
                val start = withFrameMillis { it }
                while (progress < 1f) {
                    progress = ((withFrameMillis { it } - start) / UNLOCK_HOLD_MS).coerceAtMost(1f)
                }
                currentOnUnlock()
            }
            do {
                val event = awaitPointerEvent()
                panelShownAt++
            } while (event.changes.any { it.pressed })
            hold.cancel()
            progress = 0f
        }
    }

    Box(
        modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.type == PointerEventType.Press) panelShownAt++
                        event.changes.forEach { it.consume() }
                    }
                }
            },
    ) {
        // Small padlock in the corner: shows that the lock is on, and can be held as well.
        UnlockButton(
            size = 52.dp,
            iconSize = 24.dp,
            progress = progress,
            modifier = Modifier
                .align(Alignment.TopStart)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(16.dp)
                .then(holdToUnlock),
        )

        AnimatedVisibility(
            visible = panelShownAt > 0,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center),
        ) {
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(OverlayBackground)
                    .padding(horizontal = 24.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text("Ekran zablokowany", color = Color.White, fontSize = 17.sp)
                UnlockButton(
                    size = 96.dp,
                    iconSize = 40.dp,
                    progress = progress,
                    modifier = holdToUnlock,
                )
                Text(
                    "Przytrzymaj kłódkę 2 sekundy,\naby odblokować",
                    color = Color.White,
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center,
                )
            }
        }

        if (showPinWarning) {
            PinWarning(
                onPin = onPin,
                onOpenSettings = onOpenSettings,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(16.dp),
            )
        }
    }
}

/** Shown while the app is not pinned: the swiped-in navigation bar can still leave the app. */
@Composable
private fun PinWarning(onPin: () -> Unit, onOpenSettings: () -> Unit, modifier: Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xE6B71C1C))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            "Aplikacja nie jest przypięta – z dołu ekranu da się ją zamknąć",
            color = Color.White,
            fontSize = 14.sp,
            textAlign = TextAlign.Center,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            WarningAction("Przypnij", onPin)
            WarningAction("Ustawienia", onOpenSettings)
        }
    }
}

@Composable
private fun WarningAction(label: String, onClick: () -> Unit) {
    Text(
        label,
        color = Color.White,
        fontSize = 15.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .systemGestureExclusion()
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(alpha = 0.2f))
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp),
    )
}

@Composable
private fun UnlockButton(size: Dp, iconSize: Dp, progress: Float, modifier: Modifier) {
    Box(
        modifier = modifier
            .systemGestureExclusion()
            .size(size)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.2f))
            .semantics { contentDescription = "Ekran zablokowany – przytrzymaj 2 sekundy, aby odblokować" },
        contentAlignment = Alignment.Center,
    ) {
        if (progress > 0f) {
            CircularProgressIndicator(
                progress = { progress },
                modifier = Modifier.size(size - 4.dp),
                color = Color.White,
                strokeWidth = 4.dp,
            )
        }
        Icon(Icons.Filled.Lock, contentDescription = null, tint = Color.White, modifier = Modifier.size(iconSize))
    }
}
