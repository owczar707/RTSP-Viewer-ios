package com.rtspviewer.app.ui

import android.app.Activity
import android.app.ActivityManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay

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

/**
 * While the touch lock is on, pin the app (Android "screen pinning", like iOS Guided Access):
 * Home, Back and Recents from the swiped-in navigation bar can no longer leave the app. Android
 * asks for confirmation each time, and MIUI ignores the request while pinning is switched off in
 * its settings, so the actual state is polled and returned for the lock screen to show.
 * Runs as an effect, so the power-button guard is already removed when the app unpins itself
 * (unpinning may lock the phone, and that must not wake the screen again).
 */
@Composable
fun rememberAppPinnedWhileLocked(activity: Activity?, enabled: Boolean): Boolean {
    var pinned by remember { mutableStateOf(false) }
    LaunchedEffect(activity, enabled) {
        val target = activity ?: return@LaunchedEffect
        if (enabled) {
            target.pinApp()
            while (true) {
                pinned = target.isInLockTask()
                delay(500)
            }
        } else {
            pinned = false
            if (target.isInLockTask()) runCatching { target.stopLockTask() }
        }
    }
    DisposableEffect(activity) {
        onDispose { if (activity?.isInLockTask() == true) runCatching { activity.stopLockTask() } }
    }
    return pinned
}

fun Activity.pinApp() {
    if (!isInLockTask()) runCatching { startLockTask() }
}

/** Screen pinning has no settings shortcut of its own; it lives under security (or search for it). */
fun Context.openPinningSettings() {
    val intents = listOf(Intent(Settings.ACTION_SECURITY_SETTINGS), Intent(Settings.ACTION_SETTINGS))
    for (intent in intents) {
        val opened = runCatching { startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
        if (opened) return
    }
}

private fun Context.isInLockTask(): Boolean =
    getSystemService(ActivityManager::class.java)?.lockTaskModeState
        ?.let { it != ActivityManager.LOCK_TASK_MODE_NONE } ?: false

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
