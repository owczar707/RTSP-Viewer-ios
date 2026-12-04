package com.rtspviewer.app.player

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.rtsp.RtspMediaSource
import androidx.media3.ui.AspectRatioFrameLayout
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/**
 * One RTSP camera stream: ExoPlayer over RTP/TCP plus the behaviour of the iOS app –
 * a small jitter buffer, faster playback to catch up after a hiccup, a jump to live when the
 * delay gets too big, and automatic reconnects. All methods are called on the main thread.
 */
@OptIn(UnstableApi::class)
class StreamPlayer(context: Context) {

    enum class Status { IDLE, CONNECTING, BUFFERING, LIVE, CATCHING_UP, DISCONNECTED }

    data class Ui(
        val status: Status = Status.IDLE,
        val rate: Float = 1f,
        val message: String? = null,
        val videoCodec: String = "—",
        val audioCodec: String = "—",
        val width: Int = 0,
        val height: Int = 0,
        val framesPerSecond: Float = 0f,
        val bufferMs: Long = 0,
        val clockRate: Float = 0f,
        val liveJumps: Int = 0,
        val reconnects: Int = 0,
    )

    private val handler = Handler(Looper.getMainLooper())
    private val _ui = MutableStateFlow(Ui())
    val ui: StateFlow<Ui> = _ui.asStateFlow()

    // Decoder fallback: when the phone's hardware decoder refuses a stream (e.g. 2K from a cheap
    // SoC), try the next decoder, down to Android's software decoders, instead of failing.
    private val exo: ExoPlayer = ExoPlayer.Builder(
        context.applicationContext,
        DefaultRenderersFactory(context.applicationContext).setEnableDecoderFallback(true),
    )
        .setLoadControl(
            DefaultLoadControl.Builder()
                .setBufferDurationsMs(
                    /* minBufferMs = */ 2_000,
                    /* maxBufferMs = */ 30_000,
                    /* bufferForPlaybackMs = */ TARGET_BUFFER_MS.toInt(),
                    /* bufferForPlaybackAfterRebufferMs = */ TARGET_BUFFER_MS.toInt(),
                )
                .build(),
        )
        .build()

    private var uri: Uri? = null
    private var active = false
    private var everPlayed = false
    private var sessionStartedAt = 0L
    private var retryPending = false
    private var nextRetryAt = 0L
    private var reconnectAttempt = 0
    private var reconnectCount = 0
    private var liveJumps = 0
    private var lastError: String? = null
    private var bufferingSince: Long? = null
    private var shownStatus = Status.IDLE
    private var catchUpCheckAt = 0L
    private var catchUpCheckLead = 0L
    private var clockSampleAt = 0L
    private var clockSamplePosition = 0L
    private var measuredClock = 0f
    private var fpsSampleAt = 0L
    private var fpsSampleFrames = 0
    private var measuredFps = 0f

    private var textureView: TextureView? = null
    private var aspectLayout: AspectRatioFrameLayout? = null

    private val tick = object : Runnable {
        override fun run() {
            update()
            handler.postDelayed(this, TICK_MS)
        }
    }
    private val retry = Runnable { startSession() }

    init {
        exo.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                handleFailure(describe(error))
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) everPlayed = true
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                applyAspectRatio()
            }
        })
    }

    // region Lifecycle

    fun start(target: Uri) {
        if (active && target == uri) return
        uri = target
        active = true
        reconnectAttempt = 0
        lastError = null
        startSession()
        handler.removeCallbacks(tick)
        handler.post(tick)
    }

    fun stop() {
        active = false
        retryPending = false
        handler.removeCallbacks(tick)
        handler.removeCallbacks(retry)
        exo.stop()
        _ui.value = _ui.value.copy(status = Status.IDLE, rate = 1f, message = null, bufferMs = 0)
    }

    /** Manual reconnect button: drop the session and buffered media, connect from scratch. */
    fun reconnect() {
        if (!active) return
        handler.removeCallbacks(retry)
        reconnectAttempt = 0
        lastError = null
        startSession()
    }

    fun release() {
        stop()
        exo.release()
    }

    // endregion

    // region Video surface

    fun attach(view: TextureView, layout: AspectRatioFrameLayout) {
        textureView = view
        aspectLayout = layout
        exo.setVideoTextureView(view)
        applyAspectRatio()
    }

    fun detach(view: TextureView) {
        exo.clearVideoTextureView(view) // no-op if another view took over already
        if (textureView === view) {
            textureView = null
            aspectLayout = null
        }
    }

    private fun applyAspectRatio() {
        val size = exo.videoSize
        if (size.width > 0 && size.height > 0) {
            aspectLayout?.setAspectRatio(size.width * size.pixelWidthHeightRatio / size.height)
        }
    }

    // endregion

    // region Session management

    private fun startSession() {
        val target = uri ?: return
        handler.removeCallbacks(retry)
        retryPending = false
        everPlayed = false
        bufferingSince = null
        catchUpCheckAt = 0
        clockSampleAt = 0
        fpsSampleAt = 0
        measuredFps = 0f
        sessionStartedAt = SystemClock.elapsedRealtime()
        exo.setPlaybackSpeed(1f)
        val source = RtspMediaSource.Factory()
            .setForceUseRtpTcp(true) // TCP keeps delayed data instead of dropping it, so we can catch up
            .setTimeoutMs(DATA_TIMEOUT_MS)
            .createMediaSource(MediaItem.fromUri(target))
        exo.setMediaSource(source)
        exo.prepare()
        exo.playWhenReady = true
    }

    private fun handleFailure(message: String) {
        if (!active) return
        lastError = message
        retryPending = true
        reconnectCount++
        val delay = RECONNECT_DELAYS_MS[minOf(reconnectAttempt, RECONNECT_DELAYS_MS.lastIndex)]
        reconnectAttempt++
        nextRetryAt = SystemClock.elapsedRealtime() + delay
        exo.stop()
        handler.removeCallbacks(retry)
        handler.postDelayed(retry, delay)
    }

    /** Too far behind: reconnecting is the quickest way back to the live picture. */
    private fun jumpToLive() {
        liveJumps++
        startSession()
    }

    // endregion

    // region Periodic control

    private fun update() {
        if (!active) return
        val now = SystemClock.elapsedRealtime()
        val state = exo.playbackState

        if (!retryPending) {
            if (!everPlayed && now - sessionStartedAt > CONNECT_TIMEOUT_MS) {
                handleFailure("Przekroczono czas nawiązywania połączenia.")
            } else if (everPlayed && now - sessionStartedAt > STABLE_SESSION_MS) {
                reconnectAttempt = 0
            }
        }

        val lead = if (state == Player.STATE_READY || state == Player.STATE_BUFFERING) exo.totalBufferedDuration else 0L
        if (!retryPending && state == Player.STATE_READY && exo.isPlaying) {
            controlRate(lead, now)
        } else if (state == Player.STATE_BUFFERING && exo.playbackParameters.speed != 1f) {
            exo.setPlaybackSpeed(1f)
        }
        measureClock(now)
        measureFps(now)
        publish(now, state, lead)
    }

    private fun controlRate(lead: Long, now: Long) {
        val speed = exo.playbackParameters.speed
        val excess = lead - TARGET_BUFFER_MS
        when {
            lead > MAX_LAG_MS -> jumpToLive()
            speed > 1f && excess <= CATCH_UP_EXIT_MS -> setSpeed(1f)
            speed > 1f && catchUpIneffective(lead, now) -> jumpToLive()
            speed > 1f -> setSpeed(rateFor(excess))
            excess > CATCH_UP_START_MS -> setSpeed(rateFor(excess))
        }
    }

    private fun rateFor(excess: Long): Float = when {
        excess >= 2_500 -> 3f
        excess >= 1_000 -> 2f
        else -> 1.5f
    }

    private fun setSpeed(speed: Float) {
        if (exo.playbackParameters.speed == speed) return
        exo.setPlaybackSpeed(speed)
        if (speed <= 1f) catchUpCheckAt = 0
    }

    /** Fast playback that doesn't shrink the delay over a few seconds is pointless – jump instead. */
    private fun catchUpIneffective(lead: Long, now: Long): Boolean {
        if (catchUpCheckAt == 0L) {
            catchUpCheckAt = now
            catchUpCheckLead = lead
            return false
        }
        val elapsed = now - catchUpCheckAt
        if (elapsed < CATCH_UP_CHECK_MS) return false
        val ineffective = catchUpCheckLead - lead < elapsed * CATCH_UP_MIN_PROGRESS
        catchUpCheckAt = now
        catchUpCheckLead = lead
        return ineffective
    }

    private fun measureClock(now: Long) {
        val position = exo.currentPosition
        if (clockSampleAt == 0L || position < clockSamplePosition) {
            clockSampleAt = now
            clockSamplePosition = position
            return
        }
        val elapsed = now - clockSampleAt
        if (elapsed >= 1_000) {
            measuredClock = (position - clockSamplePosition).toFloat() / elapsed
            clockSampleAt = now
            clockSamplePosition = position
        }
    }

    /** Frames actually shown per second – cameras like Tapo don't announce their frame rate. */
    private fun measureFps(now: Long) {
        val counters = exo.videoDecoderCounters ?: return
        counters.ensureUpdated()
        val frames = counters.renderedOutputBufferCount
        if (fpsSampleAt == 0L || frames < fpsSampleFrames) {
            fpsSampleAt = now
            fpsSampleFrames = frames
            return
        }
        val elapsed = now - fpsSampleAt
        if (elapsed >= 1_000) {
            measuredFps = (frames - fpsSampleFrames) * 1_000f / elapsed
            fpsSampleAt = now
            fpsSampleFrames = frames
        }
    }

    private fun publish(now: Long, state: Int, lead: Long) {
        val speed = exo.playbackParameters.speed
        val status = when {
            retryPending -> Status.DISCONNECTED
            !everPlayed -> Status.CONNECTING
            state == Player.STATE_BUFFERING -> {
                val since = bufferingSince ?: now.also { bufferingSince = it }
                if (now - since >= STALL_INDICATOR_MS) Status.BUFFERING else shownStatus
            }
            speed > 1f -> Status.CATCHING_UP
            else -> Status.LIVE
        }
        if (state != Player.STATE_BUFFERING) bufferingSince = null
        shownStatus = status
        if (status == Status.LIVE) lastError = null

        val message = when {
            status == Status.DISCONNECTED && lastError != null -> {
                val seconds = ((nextRetryAt - now + 999) / 1000).coerceAtLeast(0)
                "$lastError Ponowna próba za $seconds s."
            }
            status != Status.LIVE -> lastError
            else -> null
        }

        val video = exo.videoFormat
        val size = exo.videoSize
        _ui.value = Ui(
            status = status,
            rate = speed,
            message = message,
            videoCodec = codecName(video?.sampleMimeType),
            audioCodec = audioDescription(exo.audioFormat),
            width = size.width,
            height = size.height,
            framesPerSecond = measuredFps.takeIf { it > 0 } ?: video?.frameRate?.takeIf { it > 0 } ?: 0f,
            bufferMs = lead.coerceAtLeast(0),
            clockRate = measuredClock,
            liveJumps = liveJumps,
            reconnects = reconnectCount,
        )
    }

    // endregion

    private fun codecName(mime: String?): String = when (mime) {
        null -> "—"
        MimeTypes.VIDEO_H264 -> "H.264"
        MimeTypes.VIDEO_H265 -> "H.265 (HEVC)"
        MimeTypes.AUDIO_AAC -> "AAC"
        MimeTypes.AUDIO_ALAW -> "G.711 A-law"
        MimeTypes.AUDIO_MLAW -> "G.711 µ-law"
        MimeTypes.AUDIO_RAW -> "PCM"
        MimeTypes.AUDIO_OPUS -> "Opus"
        else -> mime
    }

    private fun audioDescription(format: Format?): String {
        if (format == null) return if (everPlayed) "Brak" else "—"
        val parts = mutableListOf(codecName(format.sampleMimeType))
        if (format.sampleRate != Format.NO_VALUE) {
            val khz = format.sampleRate / 1000f
            parts += if (khz % 1f == 0f) "${khz.toInt()} kHz" else String.format(Locale.US, "%.1f kHz", khz)
        }
        when (format.channelCount) {
            1 -> parts += "mono"
            2 -> parts += "stereo"
            Format.NO_VALUE -> {}
            else -> parts += "${format.channelCount} kan."
        }
        return parts.joinToString(", ")
    }

    /** A readable reason plus the underlying exception, so problems can be diagnosed from the screen. */
    private fun describe(error: PlaybackException): String {
        val causes = generateSequence<Throwable>(error) { it.cause }.toList()
        val text = causes.mapNotNull { it.message }.joinToString(" ")
        val root = causes.last()
        val detail = listOfNotNull(root.javaClass.simpleName, root.message?.take(160)).joinToString(": ")
        val reason = when {
            causes.any { it is java.net.NoRouteToHostException } ->
                "Brak trasy do kamery – czy telefon jest w tej samej sieci Wi-Fi co kamera?"
            causes.any { it is java.net.UnknownHostException } -> "Nie można odnaleźć adresu kamery."
            causes.any { it is java.net.ConnectException } -> "Kamera odrzuciła połączenie albo jest nieosiągalna."
            causes.any { it is java.net.SocketTimeoutException } -> "Przekroczono czas połączenia."
            "401" in text || "Unauthorized" in text -> "Nieprawidłowy login lub hasło."
            error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> "Przekroczono czas połączenia."
            error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED -> "Kamera jest nieosiągalna."
            error.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
                error.errorCode == PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED ->
                "Telefon nie potrafi zdekodować tego strumienia (spróbuj strumienia o niższej jakości, np. stream2)."
            else -> "Błąd odtwarzania (${error.errorCodeName})."
        }
        return "$reason [$detail]"
    }

    private companion object {
        const val TICK_MS = 250L
        /** Jitter buffer: 0.8 s smooths out small network hiccups. */
        const val TARGET_BUFFER_MS = 800L
        const val CATCH_UP_START_MS = 700L
        const val CATCH_UP_EXIT_MS = 150L
        const val MAX_LAG_MS = 12_000L
        const val CATCH_UP_CHECK_MS = 3_000L
        /** Delay must shrink by at least this many ms per ms of fast playback (1.5× gives 0.5). */
        const val CATCH_UP_MIN_PROGRESS = 0.15
        const val STALL_INDICATOR_MS = 600L
        const val DATA_TIMEOUT_MS = 8_000L
        const val CONNECT_TIMEOUT_MS = 10_000L
        const val STABLE_SESSION_MS = 15_000L
        val RECONNECT_DELAYS_MS = longArrayOf(500, 1_000, 2_000, 3_000, 5_000)
    }
}
