package com.rtspviewer.app.ui

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.core.content.ContextCompat

/** Lets the player appear over the lock screen (no PIN needed to see the camera) while it is open. */
@Composable
fun ShowOverLockScreen(activity: Activity?) {
    DisposableEffect(activity) {
        activity?.setShowOverLockScreen(true)
        onDispose { activity?.setShowOverLockScreen(false) }
    }
}

/**
 * While the touch lock is on, an accidental press of the power button must not take the camera
 * away: apps cannot block that button, so as soon as the screen goes off we switch it back on.
 */
@Composable
fun KeepScreenOnAgainstPowerButton(enabled: Boolean, context: Context) {
    DisposableEffect(enabled, context) {
        if (!enabled) return@DisposableEffect onDispose { }
        val handler = Handler(Looper.getMainLooper())
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(receiverContext: Context, intent: Intent) {
                // A short delay lets the "screen off" transition finish, otherwise the wake-up is ignored.
                handler.postDelayed({ wakeScreen(context) }, 300)
            }
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(Intent.ACTION_SCREEN_OFF),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        onDispose {
            handler.removeCallbacksAndMessages(null)
            context.unregisterReceiver(receiver)
        }
    }
}

fun Context.isScreenOn(): Boolean = getSystemService(PowerManager::class.java)?.isInteractive ?: true

@Suppress("DEPRECATION") // SCREEN_BRIGHT_WAKE_LOCK + ACQUIRE_CAUSES_WAKEUP is the only way to turn the screen on
private fun wakeScreen(context: Context) {
    val power = context.getSystemService(PowerManager::class.java) ?: return
    if (power.isInteractive) return
    power.newWakeLock(
        PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP or PowerManager.ON_AFTER_RELEASE,
        "rtspviewer:touch-lock",
    ).acquire(3_000)
}

@Suppress("DEPRECATION")
private fun Activity.setShowOverLockScreen(show: Boolean) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
        setShowWhenLocked(show)
        setTurnScreenOn(show)
    } else {
        val flags = WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
        if (show) window.addFlags(flags) else window.clearFlags(flags)
    }
}
