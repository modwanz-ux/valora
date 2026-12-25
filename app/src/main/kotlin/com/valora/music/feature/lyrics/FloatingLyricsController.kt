package com.valora.music.feature.lyrics

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.TextPaint
import android.text.TextUtils
import android.util.Log
import android.view.Choreographer
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.Toast
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.valora.engine.lyrics.Lyrics
import com.valora.music.AppGraph
import com.valora.music.R
import com.valora.music.feature.lockscreen.LockScreenActivity
import com.valora.music.feature.lockscreen.OverlayPermission
import com.valora.music.ui.theme.CoverPalette
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * System-wide Floating Lyrics overlay for VALORA.
 *
 * Behavior & visual fidelity:
 * - Circular album art head (`54dp`) that docks cleanly to the LEFT or RIGHT screen edge.
 * - Expands smoothly outward into a frosted dark-glass 2-line synced lyrics capsule
 *   with karaoke word/character fill highlight, smooth marquee scrolling, and vertical
 *   line-slide transitions.
 * - Tap capsule/avatar to reveal inline Play/Pause button + mini progress bar (auto-hides).
 * - Dragging collapses the capsule back to the circular avatar and reveals two bottom
 *   dismiss targets ("Tutup" & "Jangan tampilkan lagi") with red hover highlight & haptics.
 * - Synced directly to Media3 [Player] via [PlayerHub] and [LyricsRepository] with 60fps
 *   Choreographer interpolation (zero drift across play, pause, resume, seek, and track change).
 */
@SuppressLint("StaticFieldLeak")
object FloatingLyricsController {
    private const val TAG = "ValoraFloatingLyrics"
    private const val CONTROLS_AUTO_HIDE_MS = 3800L

    private lateinit var app: Context
    private lateinit var graph: AppGraph
    private val main = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var wm: WindowManager? = null
    private var started = false
    private var density = 3f
    private var screenW = 1080
    private var screenH = 2400
    private var statusBarH = 72
    private var navBarH = 96
    private var touchSlop = 24f

    // App foreground tracking (hide inside VALORA, show over Home/other apps)
    private var foregroundCount = 0

    // Feature preferences & session state
    private var enabledPref = false
    private var dockRight = false
    private var yFrac = 0.30f
    private var dismissedForMediaId: String? = null

    // Live player & lyrics state
    private var player: Player? = null
    private var currentMediaId: String? = null
    private var trackTitle = ""
    private var trackArtist = ""
    private var isPlaying = false
    private var basePosMs = 0L
    private var basePosUptime = 0L
    private var durationMs = 0L
    private var playbackSpeed = 1f

    private var lyrics: Lyrics? = null
    private var lyricsJob: Job? = null
    private var lyricsJobKey: String? = null
    private var coverBmp: Bitmap? = null
    private var coverTintColor: Int = Color.rgb(34, 40, 52)
    private var coverJob: Job? = null

    // Lyric display & transition state
    private var currentLineIdx = -1
    private var currentLineText = ""
    private var prevLineText = ""
    private var nextLineText = ""
    private var currentFillChars = 0f
    private var lineSlide = 0f // 1f -> 0f spring on line change

    // Interactive states
    private var dragging = false
    private var controlsVisible = false
    private var controlsHideAt = 0L
    private var hoverDismissMode = 0 // 0 = none, 1 = close, 2 = dont_show_again

    // Smooth animation scalars (updated at 60fps via Choreographer)
    private var expandProgress = 1f // 1 = pill expanded, 0 = collapsed circle while dragging
    private var controlsProgress = 0f // 0..1 inline play/pause + progress bar reveal
    private var lastFrameUptime = 0L
    private var animRunning = false

    // Overlay windows
    private var bubbleView: FloatingBubbleView? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var dismissView: DismissZoneView? = null
    private var dismissParams: WindowManager.LayoutParams? = null

    // Window geometry in px
    private var winX = 0f
    private var winY = 0f
    private var targetWinX = 0f
    private var targetWinY = 0f

    // Touch drag tracking
    private var downRawX = 0f
    private var downRawY = 0f
    private var downWinX = 0f
    private var downWinY = 0f
    private var dragMoved = false

    fun start(context: Context, appGraph: AppGraph) {
        if (started) return
        started = true
        app = context.applicationContext
        graph = appGraph
        wm = app.getSystemService(WindowManager::class.java)
        density = app.resources.displayMetrics.density
        touchSlop = ViewConfiguration.get(app).scaledTouchSlop.toFloat().coerceAtLeast(8f * density)
        measureScreen()

        (app as? Application)?.registerActivityLifecycleCallbacks(lifecycleCallbacks)

        PlayerHub.watch { p ->
            main.post { safe { attachPlayer(p) } }
        }

        scope.launch {
            graph.prefs.snapshot
                .map {
                    if (it == null) null
                    else Triple(
                        graph.prefs.now(LyricsPrefs.FloatingLyrics),
                        graph.prefs.now(LyricsPrefs.FloatingLyricsDockRight),
                        graph.prefs.now(LyricsPrefs.FloatingLyricsYFrac),
                    )
                }
                .distinctUntilChanged()
                .collect { tuple ->
                    if (tuple == null) return@collect
                    safe {
                        val wasEnabled = enabledPref
                        enabledPref = tuple.first
                        dockRight = tuple.second
                        yFrac = tuple.third.coerceIn(0.10f, 0.78f)
                        if (enabledPref && !wasEnabled) {
                            dismissedForMediaId = null
                        }
                        evaluateVisibility()
                    }
                }
        }
    }

    /** Called when user toggles Floating Lyrics ON from the player menu. */
    fun onUserEnabled() {
        main.post {
            safe {
                dismissedForMediaId = null
                evaluateVisibility()
            }
        }
    }

    /** Called when user toggles Floating Lyrics OFF from the player menu. */
    fun onUserDisabled() {
        main.post {
            safe {
                removeAllWindows()
            }
        }
    }

    private val lifecycleCallbacks = object : Application.ActivityLifecycleCallbacks {
        override fun onActivityStarted(activity: Activity) {
            if (activity is LockScreenActivity) return
            foregroundCount++
            safe { removeAllWindows() }
        }

        override fun onActivityStopped(activity: Activity) {
            if (activity is LockScreenActivity) return
            foregroundCount = (foregroundCount - 1).coerceAtLeast(0)
            if (foregroundCount == 0) {
                main.postDelayed({ safe { evaluateVisibility() } }, 220L)
            }
        }

        override fun onActivityCreated(a: Activity, b: Bundle?) {}
        override fun onActivityResumed(a: Activity) {}
        override fun onActivityPaused(a: Activity) {}
        override fun onActivitySaveInstanceState(a: Activity, b: Bundle) {}
        override fun onActivityDestroyed(a: Activity) {}
    }

    private val playerListener = object : Player.Listener {
        override fun onEvents(p: Player, events: Player.Events) {
            safe { onPlayerUpdated(p) }
        }
    }

    private fun attachPlayer(p: Player?) {
        player?.removeListener(playerListener)
        player = p
        p?.addListener(playerListener)
        if (p == null) {
            removeAllWindows()
        } else {
            onPlayerUpdated(p)
        }
    }

    private fun onPlayerUpdated(p: Player) {
        val item = p.currentMediaItem
        val id = item?.mediaId
        if (id != currentMediaId) {
            currentMediaId = id
            if (dismissedForMediaId != null && dismissedForMediaId != id) {
                dismissedForMediaId = null
            }
            trackTitle = item?.mediaMetadata?.title?.toString().orEmpty()
            trackArtist = item?.mediaMetadata?.artist?.toString().orEmpty()
            currentLineIdx = -1
            currentLineText = ""
            prevLineText = ""
            nextLineText = ""
            currentFillChars = 0f
            lineSlide = 0f
            loadCover(item)
            observeLyrics(item)
        }
        isPlaying = p.isPlaying
        basePosMs = p.currentPosition.coerceAtLeast(0L)
        basePosUptime = SystemClock.uptimeMillis()
        durationMs = p.duration.takeIf { it > 0L } ?: 0L
        playbackSpeed = p.playbackParameters.speed.coerceIn(0.25f, 3.0f)

        evaluateVisibility()
        bubbleView?.invalidate()
    }

    private fun currentInterpolatedPosMs(nowUptime: Long): Long {
        val raw = if (isPlaying) {
            basePosMs + ((nowUptime - basePosUptime).coerceAtLeast(0L) * playbackSpeed).toLong()
        } else {
            basePosMs
        }
        return if (durationMs > 0L) raw.coerceIn(0L, durationMs) else raw.coerceAtLeast(0L)
    }

    private fun observeLyrics(item: MediaItem?) {
        val key = item?.mediaId
        if (key == lyricsJobKey) return
        lyricsJobKey = key
        lyricsJob?.cancel()
        lyrics = null
        if (item == null) return
        lyricsJob = scope.launch {
            LyricsRepository.get(graph).state(item, lookUp = true).collect { st ->
                lyrics = (st as? LyricsState.Ready)?.lyrics
                bubbleView?.invalidate()
            }
        }
    }

    private fun loadCover(item: MediaItem?) {
        coverJob?.cancel()
        val uri = item?.mediaMetadata?.artworkUri
        if (uri == null) {
            coverBmp = null
            coverTintColor = Color.rgb(34, 40, 52)
            bubbleView?.invalidate()
            return
        }
        coverJob = scope.launch {
            val bmp = try {
                val req = ImageRequest.Builder(app).data(uri).size(160).allowHardware(false).build()
                (SingletonImageLoader.get(app).execute(req) as? SuccessResult)?.image?.toBitmap()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            val tinted = bmp?.let { b ->
                withContext(Dispatchers.Default) {
                    runCatching {
                        val pal = CoverPalette.of(b)
                        blendDarkGlass(pal.base)
                    }.getOrDefault(Color.rgb(34, 40, 52))
                }
            } ?: Color.rgb(34, 40, 52)
            coverBmp = bmp
            coverTintColor = tinted
            bubbleView?.invalidate()
        }
    }

    private fun blendDarkGlass(color: Int): Int {
        val r = (Color.red(color) * 0.30f + 24f * 0.70f).toInt().coerceIn(18, 72)
        val g = (Color.green(color) * 0.30f + 28f * 0.70f).toInt().coerceIn(20, 76)
        val b = (Color.blue(color) * 0.30f + 38f * 0.70f).toInt().coerceIn(26, 88)
        return Color.rgb(r, g, b)
    }

    private fun shouldShow(): Boolean {
        if (!enabledPref) return false
        if (foregroundCount > 0) return false
        if (!OverlayPermission.granted(app)) return false
        val id = currentMediaId ?: return false
        if (dismissedForMediaId == id) return false
        return player != null
    }

    private fun evaluateVisibility() {
        if (shouldShow()) {
            ensureBubbleWindow()
            startChoreographer()
        } else {
            removeAllWindows()
        }
    }

    private fun measureScreen() {
        val dm = app.resources.displayMetrics
        density = dm.density
        if (Build.VERSION.SDK_INT >= 30) {
            val metrics = wm?.currentWindowMetrics
            if (metrics != null) {
                screenW = metrics.bounds.width()
                screenH = metrics.bounds.height()
            } else {
                screenW = dm.widthPixels
                screenH = dm.heightPixels
            }
        } else {
            screenW = dm.widthPixels
            screenH = dm.heightPixels
        }
        val sbRes = app.resources.getIdentifier("status_bar_height", "dimen", "android")
        statusBarH = if (sbRes > 0) app.resources.getDimensionPixelSize(sbRes) else (28 * density).toInt()
        val nbRes = app.resources.getIdentifier("navigation_bar_height", "dimen", "android")
        navBarH = if (nbRes > 0) app.resources.getDimensionPixelSize(nbRes) else (44 * density).toInt()
    }

    private fun dp(v: Float): Float = v * density

    private fun fullWindowWidthPx(): Int =
        min((screenW * 0.88f).toInt(), dp(348f).toInt()).coerceAtLeast(dp(240f).toInt())

    private fun fullWindowHeightPx(): Int = dp(104f).toInt()

    private fun edgeMarginPx(): Float = dp(10f)

    private fun computeDockedX(winW: Int): Float =
        if (dockRight) (screenW - winW - edgeMarginPx()).coerceAtLeast(0f) else edgeMarginPx()

    private fun computeDockedY(winH: Int): Float {
        val minY = statusBarH + dp(12f)
        val maxY = (screenH - navBarH - winH - dp(16f)).coerceAtLeast(minY + 10f)
        return (minY + yFrac * (maxY - minY)).coerceIn(minY, maxY)
    }

    private fun ensureBubbleWindow() {
        val wManager = wm ?: return
        if (bubbleView != null) return
        measureScreen()
        val w = fullWindowWidthPx()
        val h = fullWindowHeightPx()
        winX = computeDockedX(w)
        winY = computeDockedY(h)
        targetWinX = winX
        targetWinY = winY

        val params = WindowManager.LayoutParams(
            w,
            h,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = winX.roundToInt()
            y = winY.roundToInt()
            windowAnimations = 0
            title = "VALORA Floating Lyrics"
            if (Build.VERSION.SDK_INT >= 30) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else if (Build.VERSION.SDK_INT >= 28) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        val view = FloatingBubbleView(app)
        runCatching {
            wManager.addView(view, params)
            bubbleView = view
            bubbleParams = params
        }.onFailure {
            Log.w(TAG, "Failed adding floating lyrics window", it)
        }
    }

    private fun ensureDismissWindow() {
        val wManager = wm ?: return
        if (dismissView != null) return
        val w = screenW
        val h = dp(86f).toInt()
        val params = WindowManager.LayoutParams(
            w,
            h,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 0
            y = (screenH - navBarH - h - dp(12f)).toInt().coerceAtLeast(statusBarH)
            windowAnimations = 0
            title = "VALORA Floating Lyrics Dismiss"
        }
        val view = DismissZoneView(app)
        runCatching {
            wManager.addView(view, params)
            dismissView = view
            dismissParams = params
        }
    }

    private fun removeDismissWindow() {
        val v = dismissView ?: return
        dismissView = null
        dismissParams = null
        hoverDismissMode = 0
        runCatching { wm?.removeViewImmediate(v) }
    }

    private fun removeAllWindows() {
        stopChoreographer()
        removeDismissWindow()
        val v = bubbleView
        bubbleView = null
        bubbleParams = null
        dragging = false
        controlsVisible = false
        controlsProgress = 0f
        if (v != null) {
            runCatching { wm?.removeViewImmediate(v) }
        }
    }

    // ---- 60fps Choreographer Loop ----------------------------------------------------------------

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!animRunning || bubbleView == null) return
            safe { stepFrame() }
            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    private fun startChoreographer() {
        if (animRunning) return
        animRunning = true
        lastFrameUptime = SystemClock.uptimeMillis()
        Choreographer.getInstance().postFrameCallback(frameCallback)
    }

    private fun stopChoreographer() {
        if (!animRunning) return
        animRunning = false
        Choreographer.getInstance().removeFrameCallback(frameCallback)
    }

    private fun stepFrame() {
        val now = SystemClock.uptimeMillis()
        val dt = ((now - lastFrameUptime) / 1000f).coerceIn(0.001f, 0.05f)
        lastFrameUptime = now

        // Auto-hide inline controls after timeout
        if (controlsVisible && !dragging && now >= controlsHideAt) {
            controlsVisible = false
        }

        // Smooth exponential springs
        val kExpand = 1f - exp(-15f * dt)
        val targetExpand = if (dragging) 0f else 1f
        expandProgress += (targetExpand - expandProgress) * kExpand

        val kCtrl = 1f - exp(-14f * dt)
        val targetCtrl = if (controlsVisible && !dragging) 1f else 0f
        controlsProgress += (targetCtrl - controlsProgress) * kCtrl

        // Line slide decay
        if (lineSlide > 0.002f) {
            lineSlide *= exp(-12f * dt)
            if (lineSlide < 0.002f) lineSlide = 0f
        }

        // Edge-snap position spring when not dragging
        if (!dragging) {
            val kPos = 1f - exp(-16f * dt)
            val dx = targetWinX - winX
            val dy = targetWinY - winY
            if (abs(dx) > 0.4f || abs(dy) > 0.4f) {
                winX += dx * kPos
                winY += dy * kPos
                updateBubbleWindowPosition()
            }
        }

        // Update synced lyrics from interpolated playback timestamp
        updateLyricsAt(currentInterpolatedPosMs(now))

        bubbleView?.invalidate()
        if (dismissView != null) dismissView?.invalidate()
    }

    private fun updateLyricsAt(posMs: Long) {
        val l = lyrics
        if (l == null || !l.synced) {
            currentLineIdx = -1
            currentLineText = trackTitle.ifBlank { "VALORA" }
            nextLineText = trackArtist
            currentFillChars = currentLineText.length.toFloat()
            return
        }
        val t = posMs + l.offsetMs
        val tl = l.timeline
        var idx = tl.singleLineAt(t, 120L)
        if (idx < 0) {
            val last = tl.latestStarted(t)
            if (last >= 0 && t - tl.singleLineEnd(last) < 3_200L) {
                idx = last
            }
        }
        if (idx >= 0 && idx in tl.lines.indices) {
            val lineText = tl.lines[idx].text.trim()
            if (idx != currentLineIdx) {
                if (currentLineIdx >= 0 && currentLineText.isNotEmpty()) {
                    prevLineText = currentLineText
                    lineSlide = 1f
                }
                currentLineIdx = idx
                currentLineText = lineText
            }
            currentFillChars = tl.filledChars(idx, t)

            // Find next upcoming main line
            val mainIdxPos = tl.mainLines.indexOf(idx)
            nextLineText = if (mainIdxPos >= 0 && mainIdxPos + 1 < tl.mainLines.size) {
                tl.lines[tl.mainLines[mainIdxPos + 1]].text.trim()
            } else if (idx + 1 < tl.lines.size) {
                tl.lines[idx + 1].text.trim()
            } else {
                ""
            }
        } else {
            // Before first lyric or during long instrumental break
            val firstMain = tl.mainLines.firstOrNull()
            currentLineIdx = -1
            currentLineText = trackTitle.ifBlank { "♪" }
            nextLineText = if (firstMain != null && firstMain in tl.lines.indices) {
                tl.lines[firstMain].text.trim()
            } else {
                trackArtist
            }
            currentFillChars = currentLineText.length.toFloat()
        }
    }

    private fun updateBubbleWindowPosition() {
        val p = bubbleParams ?: return
        val v = bubbleView ?: return
        p.x = winX.roundToInt()
        p.y = winY.roundToInt()
        runCatching { wm?.updateViewLayout(v, p) }
    }

    // ---- Touch & Drag Handling -------------------------------------------------------------------

    private fun handleTouch(view: FloatingBubbleView, event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downRawX = event.rawX
                downRawY = event.rawY
                downWinX = winX
                downWinY = winY
                dragMoved = false
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val dx = event.rawX - downRawX
                val dy = event.rawY - downRawY
                if (!dragMoved && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
                    dragMoved = true
                    dragging = true
                    controlsVisible = false
                    ensureDismissWindow()
                }
                if (dragMoved) {
                    val w = bubbleParams?.width ?: fullWindowWidthPx()
                    val h = bubbleParams?.height ?: fullWindowHeightPx()
                    val avatarCenterXInWin = if (dockRight) w - dp(32f) else dp(32f)
                    val avatarCenterYInWin = dp(34f)
                    winX = (event.rawX - avatarCenterXInWin).coerceIn(-dp(20f), screenW - dp(34f))
                    winY = (event.rawY - avatarCenterYInWin).coerceIn(statusBarH.toFloat(), screenH - dp(68f))
                    targetWinX = winX
                    targetWinY = winY
                    updateBubbleWindowPosition()

                    // Check hover over bottom dismiss targets
                    val prevHover = hoverDismissMode
                    val dismissTop = screenH - navBarH - dp(104f)
                    hoverDismissMode = if (event.rawY >= dismissTop) {
                        if (event.rawX < screenW * 0.44f) 1 else 2
                    } else {
                        0
                    }
                    if (hoverDismissMode != prevHover && hoverDismissMode != 0) {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                }
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (dragMoved) {
                    val mode = hoverDismissMode
                    dragging = false
                    dragMoved = false
                    removeDismissWindow()
                    if (mode == 1) {
                        // Close for current song/session
                        dismissedForMediaId = currentMediaId
                        removeAllWindows()
                        return true
                    } else if (mode == 2) {
                        // Don't show again -> turn preference OFF
                        scope.launch {
                            graph.prefs.set(LyricsPrefs.FloatingLyrics, false)
                        }
                        removeAllWindows()
                        Toast.makeText(app, app.getString(R.string.lyrics_floating_disabled_toast), Toast.LENGTH_LONG).show()
                        return true
                    }

                    // Snap cleanly to LEFT or RIGHT edge
                    val w = bubbleParams?.width ?: fullWindowWidthPx()
                    val h = bubbleParams?.height ?: fullWindowHeightPx()
                    val avatarCenterX = winX + (if (dockRight) w - dp(32f) else dp(32f))
                    val newDockRight = avatarCenterX > screenW * 0.5f
                    dockRight = newDockRight
                    targetWinX = computeDockedX(w)
                    val minY = statusBarH + dp(12f)
                    val maxY = (screenH - navBarH - h - dp(16f)).coerceAtLeast(minY + 10f)
                    targetWinY = winY.coerceIn(minY, maxY)
                    yFrac = ((targetWinY - minY) / (maxY - minY)).coerceIn(0.05f, 0.92f)
                    scope.launch {
                        graph.prefs.set(LyricsPrefs.FloatingLyricsDockRight, dockRight)
                        graph.prefs.set(LyricsPrefs.FloatingLyricsYFrac, yFrac)
                    }
                } else {
                    // Tap interaction
                    handleTap(view, event.x, event.y)
                }
                return true
            }
        }
        return false
    }

    private fun handleTap(view: FloatingBubbleView, localX: Float, localY: Float) {
        val now = SystemClock.uptimeMillis()
        if (controlsVisible && view.playPauseHitRect.contains(localX, localY)) {
            val p = player ?: return
            if (p.isPlaying) p.pause() else p.play()
            controlsHideAt = now + CONTROLS_AUTO_HIDE_MS
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            view.invalidate()
            return
        }
        controlsVisible = !controlsVisible
        if (controlsVisible) {
            controlsHideAt = now + CONTROLS_AUTO_HIDE_MS
        }
        view.invalidate()
    }

    private inline fun safe(block: () -> Unit) {
        try {
            block()
        } catch (e: RuntimeException) {
            Log.w(TAG, "FloatingLyrics error", e)
        }
    }

    private fun formatTime(ms: Long): String {
        val totalSec = (ms.coerceAtLeast(0L) / 1000L).toInt()
        val m = totalSec / 60
        val s = totalSec % 60
        return String.format("%d:%02d", m, s)
    }

    // ---- Custom 60fps Canvas View: Floating Bubble + Frosted 2-Line Lyrics Pill ------------------

    private inner class FloatingBubbleView(ctx: Context) : View(ctx) {
        val playPauseHitRect = RectF()

        private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val activeBasePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            isSubpixelText = true
        }
        private val activeFillPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            isSubpixelText = true
        }
        private val nextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            isSubpixelText = true
        }
        private val timePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            isSubpixelText = true
        }
        private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }

        private val pillRect = RectF()
        private val avatarRect = RectF()
        private val barTrackRect = RectF()
        private val barFillRect = RectF()
        private val clipPath = Path()
        private val avatarPath = Path()
        private val triPath = Path()
        private val srcRect = Rect()

        override fun onTouchEvent(event: MotionEvent): Boolean = handleTouch(this, event)

        override fun onDraw(canvas: Canvas) {
            val wf = width.toFloat()
            if (wf <= 0f) return

            val now = SystemClock.uptimeMillis()
            val tSec = now / 1000f
            // Subtle gentle floating hover when docked (never stiff)
            val floatDy = if (dragging) 0f else sin(tSec * 1.55f).toFloat() * dp(1.6f)

            val avatarD = dp(52f)
            val avatarR = avatarD * 0.5f
            val pillH = dp(56f)
            val topY = dp(6f) + floatDy
            val padSide = dp(6f)

            val exp = expandProgress.coerceIn(0f, 1f)
            val ctrl = controlsProgress.coerceIn(0f, 1f)

            val avatarCx = if (dockRight) wf - padSide - avatarR else padSide + avatarR
            val avatarCy = topY + pillH * 0.5f

            // 1. Draw Expanded Frosted Glass Lyrics Capsule
            if (exp > 0.03f) {
                val maxPillW = wf - padSide * 2f
                val curPillW = avatarD + (maxPillW - avatarD) * exp
                val leftX = if (dockRight) wf - padSide - curPillW else padSide
                val rightX = leftX + curPillW
                val cornerR = pillH * 0.5f
                pillRect.set(leftX, topY, rightX, topY + pillH)

                // Soft elevation shadow
                shadowPaint.color = Color.argb((72 * exp).toInt(), 0, 0, 0)
                canvas.drawRoundRect(
                    pillRect.left,
                    pillRect.top + dp(3f),
                    pillRect.right,
                    pillRect.bottom + dp(5f),
                    cornerR,
                    cornerR,
                    shadowPaint,
                )

                // Frosted dark glass body tinted subtly from album cover
                pillPaint.color = Color.argb(
                    (222 * exp).toInt().coerceIn(0, 228),
                    Color.red(coverTintColor),
                    Color.green(coverTintColor),
                    Color.blue(coverTintColor),
                )
                canvas.drawRoundRect(pillRect, cornerR, cornerR, pillPaint)

                // Subtle top specular rim
                rimPaint.strokeWidth = dp(1f)
                rimPaint.color = Color.argb((48 * exp).toInt(), 255, 255, 255)
                canvas.drawRoundRect(pillRect, cornerR, cornerR, rimPaint)

                // Controls play/pause slot (expands smoothly next to album art on tap)
                val ctrlSlotW = dp(38f) * ctrl
                val textLeft: Float
                val textRight: Float
                if (dockRight) {
                    textLeft = leftX + dp(16f)
                    textRight = rightX - avatarD - dp(10f) - ctrlSlotW
                } else {
                    textLeft = leftX + avatarD + dp(10f) + ctrlSlotW
                    textRight = rightX - dp(16f)
                }

                // Draw inline Play/Pause button when tapped
                if (ctrl > 0.08f) {
                    val btnCx = if (dockRight) {
                        rightX - avatarD - dp(4f) - ctrlSlotW * 0.5f
                    } else {
                        leftX + avatarD + dp(4f) + ctrlSlotW * 0.5f
                    }
                    val btnCy = avatarCy
                    val hitHalf = dp(24f)
                    playPauseHitRect.set(btnCx - hitHalf, topY, btnCx + hitHalf, topY + pillH)
                    iconPaint.alpha = (245 * ctrl * exp).toInt().coerceIn(0, 255)
                    if (isPlaying) {
                        val bw = dp(3.6f)
                        val bh = dp(13f)
                        val gap = dp(4.5f)
                        canvas.drawRoundRect(btnCx - gap - bw, btnCy - bh * 0.5f, btnCx - gap, btnCy + bh * 0.5f, dp(1.5f), dp(1.5f), iconPaint)
                        canvas.drawRoundRect(btnCx + gap, btnCy - bh * 0.5f, btnCx + gap + bw, btnCy + bh * 0.5f, dp(1.5f), dp(1.5f), iconPaint)
                    } else {
                        val sz = dp(7.5f)
                        triPath.reset()
                        triPath.moveTo(btnCx - sz * 0.65f, btnCy - sz)
                        triPath.lineTo(btnCx + sz * 1.05f, btnCy)
                        triPath.lineTo(btnCx - sz * 0.65f, btnCy + sz)
                        triPath.close()
                        canvas.drawPath(triPath, iconPaint)
                    }
                } else {
                    playPauseHitRect.setEmpty()
                }

                // 2. Draw 2-Line Synced Lyrics inside clipped text viewport
                val textW = (textRight - textLeft).coerceAtLeast(0f)
                if (textW > dp(32f) && exp > 0.25f) {
                    val textAlpha = ((exp - 0.25f) / 0.75f).coerceIn(0f, 1f)
                    canvas.save()
                    canvas.clipRect(textLeft, topY + dp(4f), textRight, topY + pillH - dp(4f))

                    activeBasePaint.textSize = dp(13.8f)
                    activeFillPaint.textSize = dp(13.8f)
                    nextPaint.textSize = dp(11.6f)

                    val slideOffset = lineSlide * dp(15f)
                    val line1Y = topY + dp(23.5f) + slideOffset
                    val line2Y = topY + dp(42.5f) + slideOffset

                    // Line 1: Active lyric with karaoke fill & smart marquee tracking
                    val line1 = currentLineText
                    if (line1.isNotEmpty()) {
                        val totalW = activeBasePaint.measureText(line1)
                        val fillLen = currentFillChars.coerceIn(0f, line1.length.toFloat())
                        val fillPx = measurePrefixPx(activeBasePaint, line1, fillLen)

                        // Smooth marquee: keep sung position comfortably inside viewport
                        val scrollX = if (totalW > textW) {
                            val maxScroll = totalW - textW
                            val desired = (fillPx - textW * 0.55f).coerceIn(0f, maxScroll)
                            desired
                        } else {
                            0f
                        }

                        val drawX = textLeft - scrollX
                        // Base un-sung text (soft white)
                        activeBasePaint.color = Color.argb((148 * textAlpha).toInt(), 255, 255, 255)
                        canvas.drawText(line1, drawX, line1Y, activeBasePaint)

                        // Karaoke sung highlight pass (crisp pure white)
                        if (fillPx > 0.5f) {
                            canvas.save()
                            canvas.clipRect(textLeft, topY, (drawX + fillPx).coerceAtMost(textRight), topY + pillH)
                            activeFillPaint.color = Color.argb((255 * textAlpha).toInt(), 255, 255, 255)
                            canvas.drawText(line1, drawX, line1Y, activeFillPaint)
                            canvas.restore()
                        }
                    }

                    // Line 2: Upcoming next lyric preview
                    val line2 = nextLineText
                    if (line2.isNotEmpty()) {
                        nextPaint.color = Color.argb((168 * textAlpha).toInt(), 218, 224, 236)
                        val ellip = TextUtils.ellipsize(line2, nextPaint, textW, TextUtils.TruncateAt.END).toString()
                        canvas.drawText(ellip, textLeft, line2Y, nextPaint)
                    }

                    canvas.restore()
                }
            }

            // 3. Draw Circular Album Art Bubble Head
            avatarRect.set(avatarCx - avatarR, avatarCy - avatarR, avatarCx + avatarR, avatarCy + avatarR)
            shadowPaint.color = Color.argb(105, 0, 0, 0)
            canvas.drawCircle(avatarCx, avatarCy + dp(2.5f), avatarR + dp(1f), shadowPaint)

            canvas.save()
            avatarPath.reset()
            avatarPath.addCircle(avatarCx, avatarCy, avatarR, Path.Direction.CW)
            canvas.clipPath(avatarPath)
            val bmp = coverBmp
            if (bmp != null && !bmp.isRecycled) {
                srcRect.set(0, 0, bmp.width, bmp.height)
                canvas.drawBitmap(bmp, srcRect, avatarRect, bmpPaint)
            } else {
                pillPaint.color = Color.rgb(42, 48, 64)
                canvas.drawCircle(avatarCx, avatarCy, avatarR, pillPaint)
                activeFillPaint.textSize = dp(18f)
                activeFillPaint.color = Color.WHITE
                val noteW = activeFillPaint.measureText("♪")
                canvas.drawText("♪", avatarCx - noteW * 0.5f, avatarCy + dp(6f), activeFillPaint)
            }
            canvas.restore()

            // Crisp ring around album avatar
            rimPaint.strokeWidth = dp(1.4f)
            rimPaint.color = Color.argb(95, 255, 255, 255)
            canvas.drawCircle(avatarCx, avatarCy, avatarR - dp(0.7f), rimPaint)

            // 4. Draw Mini Progress Bar & Timestamps underneath when inline controls are revealed
            if (ctrl > 0.05f && exp > 0.5f) {
                val barY = topY + pillH + dp(10f)
                val barLeft = padSide + dp(12f)
                val barRight = wf - padSide - dp(12f)
                val barH = dp(3.2f)
                val a = (ctrl * exp).coerceIn(0f, 1f)
                val posMs = currentInterpolatedPosMs(now)
                val frac = if (durationMs > 0L) (posMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f

                // Track background
                pillPaint.color = Color.argb((125 * a).toInt(), 255, 255, 255)
                barTrackRect.set(barLeft, barY, barRight, barY + barH)
                canvas.drawRoundRect(barTrackRect, barH, barH, pillPaint)

                // Active progress fill
                val fillW = (barRight - barLeft) * frac
                pillPaint.color = Color.argb((245 * a).toInt(), 255, 255, 255)
                barFillRect.set(barLeft, barY, barLeft + fillW, barY + barH)
                canvas.drawRoundRect(barFillRect, barH, barH, pillPaint)

                // Elapsed & Total time labels
                timePaint.textSize = dp(10.5f)
                timePaint.color = Color.argb((225 * a).toInt(), 255, 255, 255)
                timePaint.setShadowLayer(dp(2f), 0f, dp(1f), Color.argb((150 * a).toInt(), 0, 0, 0))
                val curStr = formatTime(posMs)
                val totStr = formatTime(durationMs)
                val textY = barY + barH + dp(13f)
                canvas.drawText(curStr, barLeft, textY, timePaint)
                val totW = timePaint.measureText(totStr)
                canvas.drawText(totStr, barRight - totW, textY, timePaint)
                timePaint.clearShadowLayer()
            }
        }

        private fun measurePrefixPx(paint: TextPaint, text: String, charCount: Float): Float {
            if (charCount <= 0f || text.isEmpty()) return 0f
            val whole = charCount.toInt().coerceIn(0, text.length)
            val base = if (whole > 0) paint.measureText(text, 0, whole) else 0f
            val rem = charCount - whole
            if (rem <= 0.001f || whole >= text.length) return base
            val nextW = paint.measureText(text, whole, whole + 1)
            return base + nextW * rem
        }
    }

    // ---- Bottom Drag-to-Dismiss Bar ("Tutup" & "Jangan tampilkan lagi") --------------------------

    private inner class DismissZoneView(ctx: Context) : View(ctx) {
        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = dp(1f)
        }
        private val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textSize = dp(13f)
            color = Color.WHITE
            isSubpixelText = true
        }
        private val rect = RectF()

        override fun onDraw(canvas: Canvas) {
            val wf = width.toFloat()
            val hf = height.toFloat()
            if (wf <= 0f) return

            val closeLabel = "✕  ${app.getString(R.string.lyrics_floating_close)}"
            val neverLabel = "✕  ${app.getString(R.string.lyrics_floating_dont_show)}"

            val pillH = dp(44f)
            val padH = dp(18f)
            val gap = dp(12f)
            val w1 = (textPaint.measureText(closeLabel) + padH * 2f).coerceAtLeast(dp(106f))
            val w2 = (textPaint.measureText(neverLabel) + padH * 2f).coerceAtLeast(dp(168f))
            val totalW = w1 + gap + w2
            val startX = (wf - totalW) * 0.5f
            val topY = (hf - pillH) * 0.5f

            drawChip(canvas, startX, topY, w1, pillH, closeLabel, highlighted = hoverDismissMode == 1)
            drawChip(canvas, startX + w1 + gap, topY, w2, pillH, neverLabel, highlighted = hoverDismissMode == 2)
        }

        private fun drawChip(
            canvas: Canvas,
            x: Float,
            y: Float,
            w: Float,
            h: Float,
            label: String,
            highlighted: Boolean,
        ) {
            rect.set(x, y, x + w, y + h)
            val r = h * 0.5f
            bgPaint.color = if (highlighted) Color.argb(242, 229, 57, 53) else Color.argb(220, 20, 24, 32)
            canvas.drawRoundRect(rect, r, r, bgPaint)
            rimPaint.color = if (highlighted) Color.argb(160, 255, 255, 255) else Color.argb(46, 255, 255, 255)
            canvas.drawRoundRect(rect, r, r, rimPaint)
            val tw = textPaint.measureText(label)
            val ty = y + h * 0.5f - (textPaint.descent() + textPaint.ascent()) * 0.5f
            canvas.drawText(label, x + (w - tw) * 0.5f, ty, textPaint)
        }
    }
}
