package com.rtspviewer.app.ui

import android.view.Gravity
import android.view.TextureView
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import com.rtspviewer.app.player.StreamPlayer

private const val MAX_ZOOM = 8f
private const val DOUBLE_TAP_ZOOM = 3f

/** The video with pinch-to-zoom (up to 8×), drag to pan and double-tap to zoom in / reset. */
@OptIn(UnstableApi::class)
@Composable
fun ZoomableVideo(player: StreamPlayer, modifier: Modifier = Modifier) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var size by remember { mutableStateOf(IntSize.Zero) }

    fun clamp(value: Offset, zoom: Float): Offset {
        val maxX = size.width * (zoom - 1f) / 2f
        val maxY = size.height * (zoom - 1f) / 2f
        return Offset(value.x.coerceIn(-maxX, maxX), value.y.coerceIn(-maxY, maxY))
    }

    Box(
        modifier
            .onSizeChanged {
                // Rotation / fullscreen changed the size – start again from a fitted picture.
                size = it
                scale = 1f
                offset = Offset.Zero
            }
            .pointerInput(Unit) {
                detectTransformGestures { centroid, pan, zoom, _ ->
                    val newScale = (scale * zoom).coerceIn(1f, MAX_ZOOM)
                    // Keep the point under the fingers in place while zooming (scaling is about the centre).
                    val fromCentre = centroid - Offset(size.width / 2f, size.height / 2f)
                    val newOffset = fromCentre - (fromCentre - offset) * (newScale / scale) + pan
                    scale = newScale
                    offset = clamp(newOffset, newScale)
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = { tap ->
                        if (scale > 1.01f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            val fromCentre = tap - Offset(size.width / 2f, size.height / 2f)
                            scale = DOUBLE_TAP_ZOOM
                            offset = clamp(fromCentre * (1f - DOUBLE_TAP_ZOOM), DOUBLE_TAP_ZOOM)
                        }
                    },
                )
            },
    ) {
        AndroidView(
            factory = { context ->
                AspectRatioFrameLayout(context).apply {
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    val texture = TextureView(context)
                    addView(
                        texture,
                        FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.MATCH_PARENT,
                            FrameLayout.LayoutParams.MATCH_PARENT,
                            Gravity.CENTER,
                        ),
                    )
                    player.attach(texture, this)
                }
            },
            onRelease = { layout ->
                (layout.getChildAt(0) as? TextureView)?.let(player::detach)
            },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                },
        )
    }
}
