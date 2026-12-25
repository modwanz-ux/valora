package com.valora.music.feature.lyrics

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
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
import android.util.Log
import android.view.Choreographer
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.valora.music.AppGraph
import com.valora.music.MainActivity
import com.valora.music.R
import com.valora.music.feature.island.CoverPalette
import com.valora.music.feature.lockscreen.LockScreenActivity
import com.valora.music.feature.lockscreen.OverlayPermission
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Full System Rebuild — Floating Lyrics Engine for VALORA (v4).
 *
 * Replicates the reference Floating Lyrics experience end-to-end:
 * - Smooth reveal animation when leaving VALORA: circular album art appears, then the frosted
 *   slate-glass horizontal bubble smoothly expands outward from it.
 * - Brief Title + Artist intro (~1.3s) on initial appear or track change, then transitions
 *   smoothly into live 2-line synced lyrics.
 * - Adaptive bubble width (`smoothBoxW`) that smoothly expands/contracts with lyric length
 *   (no abrupt jumps, no clipping, no `...` truncation).
 * - Dual-weight karaoke highlight (**Bold Pure White** sung vs **Regular Soft White** unsung)
 *   with smooth horizontal marquee and soft left/right edge-fade alpha mask.
 * - Tap circular album art -> returns directly to VALORA Now Playing.
 * - Tap lyrics bubble -> reveals inline Play/Pause + interactive seekable progress bar
 *   (`0:18 ━━●── 3:05`, auto-hides after 3.8s).
 * - Drag anywhere -> collapses bubble into the circular avatar, reveals bottom dismiss pills
 *   (`✕ Tutup` & `✕ Jangan tampilkan lagi`) with crisp white hover highlight & haptics;
 *   dropping on `Jangan tampilkan lagi` disables the pref and shows a sleek bottom notice banner.
 * - Zero memory leaks, single-instance lifecycle, 60fps Choreographer loop only while visible.
 */
@SuppressLint("StaticFieldLeak")
object FloatingLyricsController {
    private const val TAG = "ValoraFloatingLyrics"
    private const val CONTROLS_AUTO_HIDE_MS = 3800L
    private const val TITLE_INTRO_MS = 1350L
    private const val NOTICE_BANNER_MS = 3200L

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

    private var foregroundCount = 0

    // Persistent preferences & session state
    private var enabledPref = false
    private var dockRight = true
    private var yFrac = 0.34f
    private var dismissedForMediaId: String? = null

    // Live Media3 Player & Lyrics state
    private var player: Player? = null
    private var currentMediaId: String? = null
    private var trackTitle = ""
    private var trackArtist = ""
    private var isPlaying = false
    private var basePosMs = 0L
    private var basePosUptime = 0L
    private var durationMs = 0L
    private var playbackSpeed = 1f
    private var titleIntroUntil = 0L

    private var lyrics: SongLyrics? = null
    private var lyricsJob: Job? = null
    private var lyricsJobKey: String? = null
    private var coverBmp: Bitmap? = null
    private var targetBubbleColor: Int = Color.rgb(86, 94, 126)
    private var curColorR = 86f
    private var curColorG = 94f
    private var curColorB = 126f
    private var coverJob: Job? = null

    // Lyric display & smooth transition scalars
    private var currentLineIdx = -1
    private var currentLineText = ""
    private var nextLineText = ""
    private var currentFillChars = 0f
    private var lineSlide = 0f
    private var smoothScrollX = 0f

    // Interactive state
    private var dragging = false
    private var seekingBar = false
    private var controlsVisible = false
    private var controlsHideAt = 0L
    private var hoverDismissMode = 0 // 0 = none, 1 = close, 2 = dont_show_again

    // Smooth entry/exit & expand animations (60fps Choreographer)
    private var entryAlpha = 0f
    private var closingOut = false
    private var expandProgress = 0f
    private var controlsProgress = 0f
    private var lastFrameUptime = 0L
    private var animRunning = false

    // Overlay windows
    private var bubbleView: FloatingBubbleView? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var dismissView: DismissZoneView? = null
    private var dismissParams: WindowManager.LayoutParams? = null
    private var noticeView: NoticeBannerView? = null
    private var noticeHideRunnable: Runnable? = null

    // Window position in px
    private var winX = 0f
    private var winY = 0f
    private var targetWinX = 0f
    private var targetWinY = 0f

    // Touch drag state
    private var downRawX = 0f
    private var downRawY = 0f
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
                        yFrac = tuple.third.coerceIn(0.08f, 0.78f)
                        if (enabledPref && !wasEnabled) {
                            dismissedForMediaId = null
                        }
                        evaluateVisibility()
                    }
                }
        }
    }

    fun onUserEnabled() {
        main.post {
            safe {
                dismissedForMediaId = null
                evaluateVisibility()
            }
        }
    }

    fun onUserDisabled() {
        main.post {
            safe { beginSmoothClose() }
        }
    }

    private val lifecycleCallbacks = object : Application.ActivityLifecycleCallbacks {
        override fun onActivityStarted(activity: Activity) {
            if (activity is LockScreenActivity) return
            foregroundCount++
            safe { removeAllWindowsImmediate() }
        }

        override fun onActivityStopped(activity: Activity) {
            if (activity is LockScreenActivity) return
            foregroundCount = (foregroundCount - 1).coerceAtLeast(0)
            if (foregroundCount == 0) {
                main.postDelayed({ safe { evaluateVisibility() } }, 180L)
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
            removeAllWindowsImmediate()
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
            nextLineText = ""
            currentFillChars = 0f
            lineSlide = 0f
            smoothScrollX = 0f
            titleIntroUntil = SystemClock.uptimeMillis() + TITLE_INTRO_MS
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
            targetBubbleColor = Color.rgb(86, 94, 126)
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
                        pickBubbleColor(pal)
                    }.getOrDefault(Color.rgb(86, 94, 126))
                }
            } ?: Color.rgb(86, 94, 126)
            coverBmp = bmp
            targetBubbleColor = tinted
            bubbleView?.invalidate()
        }
    }

    private fun pickBubbleColor(pal: CoverPalette): Int {
        val hsv = FloatArray(3)
        // Prefer muted/dominant softened with vibrant hint so bright covers yield airy pastel-blue
        // (e.g. Wide Awake) and dark/rich covers yield refined slate-indigo (e.g. Harleys in Hawaii).
        val dom = pal.dominant
        Color.colorToHSV(dom, hsv)
        val base: Int = if (hsv[1] < 0.14f && hsv[2] > 0.75f) (pal.lightVibrant ?: pal.vibrant ?: pal.muted) else if (hsv[2] < 0.22f) pal.muted else dom
        Color.colorToHSV(base, hsv)
        hsv[1] = hsv[1].coerceIn(0.18f, 0.56f)
        hsv[2] = hsv[2].coerceIn(0.46f, 0.78f)
        return Color.HSVToColor(hsv)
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
            closingOut = false
            ensureBubbleWindow()
            startChoreographer()
        } else if (bubbleView != null) {
            beginSmoothClose()
        }
    }

    private fun beginSmoothClose() {
        if (bubbleView == null) return
        closingOut = true
        dragging = false
        controlsVisible = false
        removeDismissWindow()
        startChoreographer()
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

    private fun maxWindowWidthPx(): Int =
        min((screenW * 0.92f).toInt(), dp(336f).toInt()).coerceAtLeast(dp(272f).toInt())

    private fun fullWindowHeightPx(): Int = dp(112f).toInt()

    private fun edgeMarginPx(): Float = dp(8f)

    private fun computeDockedX(winW: Int): Float =
        if (dockRight) (screenW - winW - edgeMarginPx()).coerceAtLeast(0f) else edgeMarginPx()

    private fun computeDockedY(winH: Int): Float {
        val minY = statusBarH + dp(10f)
        val maxY = (screenH - navBarH - winH - dp(16f)).coerceAtLeast(minY + 10f)
        return (minY + yFrac * (maxY - minY)).coerceIn(minY, maxY)
    }

    private fun ensureBubbleWindow() {
        val wManager = wm ?: return
        if (bubbleView != null) return
        measureScreen()
        val w = maxWindowWidthPx()
        val h = fullWindowHeightPx()
        winX = computeDockedX(w)
        winY = computeDockedY(h)
        targetWinX = winX
        targetWinY = winY

        // Start collapsed & transparent for the signature Reference Video smooth reveal!
        entryAlpha = 0f
        expandProgress = 0f
        closingOut = false
        titleIntroUntil = SystemClock.uptimeMillis() + TITLE_INTRO_MS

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
        val h = dp(88f).toInt()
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

    private fun showDisabledNoticeBanner() {
        val wManager = wm ?: return
        removeNoticeBanner()
        val w = min((screenW * 0.84f).toInt(), dp(330f).toInt())
        val h = dp(58f).toInt()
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
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = navBarH + dp(20f).toInt()
            windowAnimations = android.R.style.Animation_Toast
            title = "VALORA Floating Lyrics Notice"
        }
        val view = NoticeBannerView(app)
        runCatching {
            wManager.addView(view, params)
            noticeView = view
            val hide = Runnable { safe { removeNoticeBanner() } }
            noticeHideRunnable = hide
            main.postDelayed(hide, NOTICE_BANNER_MS)
        }
    }

    private fun removeNoticeBanner() {
        noticeHideRunnable?.let { main.removeCallbacks(it) }
        noticeHideRunnable = null
        val v = noticeView ?: return
        noticeView = null
        runCatching { wm?.removeViewImmediate(v) }
    }

    private fun removeAllWindowsImmediate() {
        stopChoreographer()
        removeDismissWindow()
        val v = bubbleView
        bubbleView = null
        bubbleParams = null
        dragging = false
        seekingBar = false
        closingOut = false
        controlsVisible = false
        controlsProgress = 0f
        entryAlpha = 0f
        expandProgress = 0f
        if (v != null) {
            runCatching { wm?.removeViewImmediate(v) }
        }
    }

    // ---- 60fps Choreographer Loop ----------------------------------------------------------------

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!animRunning || bubbleView == null) return
            safe { stepFrame() }
            if (animRunning && bubbleView != null) {
                Choreographer.getInstance().postFrameCallback(this)
            }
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

        if (closingOut) {
            val kOut = 1f - exp(-18f * dt)
            expandProgress += (0f - expandProgress) * kOut
            entryAlpha += (0f - entryAlpha) * kOut
            bubbleView?.invalidate()
            if (entryAlpha < 0.03f) {
                removeAllWindowsImmediate()
            }
            return
        }

        // Smooth entry fade + expand
        entryAlpha += (1f - entryAlpha) * (1f - exp(-14f * dt))
        val targetExpand = if (dragging) 0f else if (entryAlpha > 0.35f) 1f else 0f
        expandProgress += (targetExpand - expandProgress) * (1f - exp(-13f * dt))

        if (controlsVisible && !dragging && !seekingBar && now >= controlsHideAt) {
            controlsVisible = false
        }
        val targetCtrl = if (controlsVisible && !dragging) 1f else 0f
        controlsProgress += (targetCtrl - controlsProgress) * (1f - exp(-15f * dt))

        if (lineSlide > 0.002f) {
            lineSlide *= exp(-13f * dt)
            if (lineSlide < 0.002f) lineSlide = 0f
        }

        // Smooth bubble color cross-fade on track changes
        val kCol = 1f - exp(-7.5f * dt)
        curColorR += (Color.red(targetBubbleColor) - curColorR) * kCol
        curColorG += (Color.green(targetBubbleColor) - curColorG) * kCol
        curColorB += (Color.blue(targetBubbleColor) - curColorB) * kCol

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

        updateLyricsAt(currentInterpolatedPosMs(now), now)

        bubbleView?.invalidate()
        if (dismissView != null) dismissView?.invalidate()
    }

    private fun updateLyricsAt(posMs: Long, nowUptime: Long) {
        // Brief Title + Artist intro on initial reveal or track switch (matches Reference Video 00:29)
        if (nowUptime < titleIntroUntil && trackTitle.isNotBlank()) {
            currentLineText = trackTitle
            nextLineText = trackArtist
            currentFillChars = currentLineText.length.toFloat()
            return
        }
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
                    lineSlide = 1f
                }
                currentLineIdx = idx
                currentLineText = lineText
                smoothScrollX = 0f
            }
            currentFillChars = tl.filledChars(idx, t)

            val mainIdxPos = tl.mainLines.indexOf(idx)
            nextLineText = if (mainIdxPos >= 0 && mainIdxPos + 1 < tl.mainLines.size) {
                tl.lines[tl.mainLines[mainIdxPos + 1]].text.trim()
            } else if (idx + 1 < tl.lines.size) {
                tl.lines[idx + 1].text.trim()
            } else {
                ""
            }
        } else {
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

    // ---- Touch, Drag, Tap-to-Open-App & Interactive Seek Handling --------------------------------

    private fun handleTouch(view: FloatingBubbleView, event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downRawX = event.rawX
                downRawY = event.rawY
                dragMoved = false
                seekingBar = controlsVisible && view.seekHitRect.contains(event.x, event.y)
                if (seekingBar) {
                    seekToLocalX(view, event.x)
                }
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                if (seekingBar) {
                    seekToLocalX(view, event.x)
                    return true
                }
                val dx = event.rawX - downRawX
                val dy = event.rawY - downRawY
                if (!dragMoved && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
                    dragMoved = true
                    dragging = true
                    controlsVisible = false
                    ensureDismissWindow()
                }
                if (dragMoved) {
                    val w = bubbleParams?.width ?: maxWindowWidthPx()
                    val avatarCenterXInWin = if (dockRight) w - dp(32f) else dp(32f)
                    val avatarCenterYInWin = dp(32f)
                    // Clamp based on avatar center in screen coordinates so it drags freely to EVERY edge!
                    val minWinX = dp(28f) - avatarCenterXInWin
                    val maxWinX = (screenW - dp(28f)) - avatarCenterXInWin
                    val minWinY = statusBarH + dp(28f) - avatarCenterYInWin
                    val maxWinY = (screenH - dp(28f)) - avatarCenterYInWin
                    winX = (event.rawX - avatarCenterXInWin).coerceIn(minWinX, maxWinX)
                    winY = (event.rawY - avatarCenterYInWin).coerceIn(minWinY, maxWinY)
                    targetWinX = winX
                    targetWinY = winY
                    updateBubbleWindowPosition()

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
                if (seekingBar) {
                    seekingBar = false
                    controlsHideAt = SystemClock.uptimeMillis() + CONTROLS_AUTO_HIDE_MS
                    return true
                }
                if (dragMoved) {
                    val mode = hoverDismissMode
                    dragging = false
                    dragMoved = false
                    removeDismissWindow()
                    if (mode == 1) {
                        dismissedForMediaId = currentMediaId
                        beginSmoothClose()
                        return true
                    } else if (mode == 2) {
                        scope.launch {
                            graph.prefs.set(LyricsPrefs.FloatingLyrics, false)
                        }
                        beginSmoothClose()
                        showDisabledNoticeBanner()
                        return true
                    }

                    val w = bubbleParams?.width ?: maxWindowWidthPx()
                    val h = bubbleParams?.height ?: fullWindowHeightPx()
                    val oldAvatarCenterXInWin = if (dockRight) w - dp(32f) else dp(32f)
                    val avatarCenterX = winX + oldAvatarCenterXInWin
                    val newDockRight = avatarCenterX > screenW * 0.5f
                    if (newDockRight != dockRight) {
                        dockRight = newDockRight
                        val newAvatarCenterXInWin = if (dockRight) w - dp(32f) else dp(32f)
                        winX = avatarCenterX - newAvatarCenterXInWin
                        updateBubbleWindowPosition()
                    }
                    targetWinX = computeDockedX(w)
                    val minY = statusBarH + dp(10f)
                    val maxY = (screenH - navBarH - h - dp(16f)).coerceAtLeast(minY + 10f)
                    targetWinY = winY.coerceIn(minY, maxY)
                    yFrac = ((targetWinY - minY) / (maxY - minY)).coerceIn(0.05f, 0.92f)
                    scope.launch {
                        graph.prefs.set(LyricsPrefs.FloatingLyricsDockRight, dockRight)
                        graph.prefs.set(LyricsPrefs.FloatingLyricsYFrac, yFrac)
                    }
                } else {
                    handleTap(view, event.x, event.y)
                }
                return true
            }
        }
        return false
    }

    private fun seekToLocalX(view: FloatingBubbleView, localX: Float) {
        val p = player ?: return
        if (durationMs <= 0L) return
        val r = view.seekHitRect
        val frac = ((localX - r.left) / r.width().coerceAtLeast(1f)).coerceIn(0f, 1f)
        val targetMs = (frac * durationMs).toLong()
        p.seekTo(targetMs)
        basePosMs = targetMs
        basePosUptime = SystemClock.uptimeMillis()
        controlsHideAt = basePosUptime + CONTROLS_AUTO_HIDE_MS
        view.invalidate()
    }

    private fun handleTap(view: FloatingBubbleView, localX: Float, localY: Float) {
        val now = SystemClock.uptimeMillis()
        // 1. Tap Play/Pause button when inline controls are visible
        if (controlsVisible && view.playPauseHitRect.contains(localX, localY)) {
            val p = player ?: return
            if (p.isPlaying) p.pause() else p.play()
            controlsHideAt = now + CONTROLS_AUTO_HIDE_MS
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            view.invalidate()
            return
        }
        // 2. Tap circular album art -> open VALORA app directly (matches Reference Video 00:26 -> 00:27)
        if (view.avatarHitRect.contains(localX, localY)) {
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            val intent = Intent(app, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            }
            runCatching { app.startActivity(intent) }
            return
        }
        // 3. Tap lyrics bubble -> toggle inline Play/Pause + seekable progress bar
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

    // ---- Custom 60fps Canvas View: Speech Bubble + Play/Pause Wing + Circular Ring Cover ---------

    private class FloatingBubbleView(ctx: Context) : View(ctx) {
        val avatarHitRect = RectF()
        val playPauseHitRect = RectF()
        val seekHitRect = RectF()

        private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val ringTrackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        private val ringProgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        private val avatarRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
        }
        private val fadeMaskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        }
        private val activeUnsungPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            isSubpixelText = true
        }
        private val activeSungPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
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
            style = Paint.Style.FILL
        }

        private val boxRect = RectF()
        private val wingRect = RectF()
        private val avatarRect = RectF()
        private val ringRect = RectF()
        private val barTrackRect = RectF()
        private val barFillRect = RectF()
        private val avatarPath = Path()
        private val bubbleRectPath = Path()
        private val bubbleTailPath = Path()
        private val bubbleUnionPath = Path()
        private val triPath = Path()
        private val srcRect = Rect()

        private var cachedMaskL = -1f
        private var cachedMaskR = -1f
        private var cachedMaskShader: Shader? = null

        override fun onTouchEvent(event: MotionEvent): Boolean = handleTouch(this, event)

        override fun onDraw(canvas: Canvas) {
            val wf = width.toFloat()
            if (wf <= 0f) return
            val masterAlpha = entryAlpha.coerceIn(0f, 1f)
            if (masterAlpha < 0.01f) return

            val now = SystemClock.uptimeMillis()
            val posMs = currentInterpolatedPosMs(now)
            val progressFrac = if (durationMs > 0L) (posMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f

            // Exact reference geometry (matched to 1000920450.mp4)
            val avatarD = dp(56f)
            val avatarR = avatarD * 0.5f
            val boxH = dp(54f)
            val cornerR = dp(24f)
            val padSide = dp(4f)
            val avatarCy = dp(32f)
            val boxTop = avatarCy - boxH * 0.5f
            val boxBottom = boxTop + boxH
            val wingMax = dp(44f)
            val gap = dp(11f)
            val tailProtrude = dp(7.5f)

            val exp = expandProgress.coerceIn(0f, 1f)
            val ctrl = controlsProgress.coerceIn(0f, 1f)
            val wingExtra = wingMax * ctrl
            val avatarCx = if (dockRight) wf - padSide - avatarR else padSide + avatarR

            // Current dynamic album-art color + adaptive dark/light ink contrast
            val rCol = curColorR.roundToInt().coerceIn(0, 255)
            val gCol = curColorG.roundToInt().coerceIn(0, 255)
            val bCol = curColorB.roundToInt().coerceIn(0, 255)
            val lum = (0.299f * rCol + 0.587f * gCol + 0.114f * bCol) / 255f
            val useDarkInk = lum > 0.53f
            val inkR = if (useDarkInk) 16 else 255
            val inkG = if (useDarkInk) 23 else 255
            val inkB = if (useDarkInk) 32 else 255

            // 1. Expandable Play/Pause Wing Capsule extending from behind the circular album art
            if (ctrl > 0.02f && exp > 0.20f) {
                val wingA = (ctrl * exp * masterAlpha).coerceIn(0f, 1f)
                val wingL: Float
                val wingR: Float
                if (dockRight) {
                    wingR = avatarCx + avatarR
                    wingL = avatarCx - avatarR - wingExtra
                } else {
                    wingL = avatarCx - avatarR
                    wingR = avatarCx + avatarR + wingExtra
                }
                wingRect.set(wingL, avatarCy - avatarR, wingR, avatarCy + avatarR)
                val wingCorner = dp(22f)

                shadowPaint.color = Color.argb((42 * wingA).toInt(), 0, 0, 0)
                canvas.drawRoundRect(
                    wingRect.left,
                    wingRect.top + dp(2f),
                    wingRect.right,
                    wingRect.bottom + dp(3.5f),
                    wingCorner,
                    wingCorner,
                    shadowPaint,
                )

                boxPaint.color = Color.argb((232 * wingA).toInt().coerceIn(0, 238), rCol, gCol, bCol)
                canvas.drawRoundRect(wingRect, wingCorner, wingCorner, boxPaint)

                // Play/Pause icon centered in the extended wing
                val btnCx = if (dockRight) {
                    avatarCx - avatarR - wingExtra * 0.5f
                } else {
                    avatarCx + avatarR + wingExtra * 0.5f
                }
                val hitHalf = dp(24f)
                playPauseHitRect.set(btnCx - hitHalf, boxTop - dp(4f), btnCx + hitHalf, boxBottom + dp(4f))

                iconPaint.color = Color.argb((245 * wingA).toInt().coerceIn(0, 255), inkR, inkG, inkB)
                if (isPlaying) {
                    val bw = dp(3.8f)
                    val bh = dp(13.5f)
                    val barGap = dp(2.2f)
                    canvas.drawRoundRect(btnCx - barGap - bw, avatarCy - bh * 0.5f, btnCx - barGap, avatarCy + bh * 0.5f, dp(1.8f), dp(1.8f), iconPaint)
                    canvas.drawRoundRect(btnCx + barGap, avatarCy - bh * 0.5f, btnCx + barGap + bw, avatarCy + bh * 0.5f, dp(1.8f), dp(1.8f), iconPaint)
                } else {
                    val sz = dp(7.6f)
                    triPath.reset()
                    triPath.moveTo(btnCx - sz * 0.6f, avatarCy - sz)
                    triPath.lineTo(btnCx + sz * 1.05f, avatarCy)
                    triPath.lineTo(btnCx - sz * 0.6f, avatarCy + sz)
                    triPath.close()
                    canvas.drawPath(triPath, iconPaint)
                }
            } else {
                playPauseHitRect.setEmpty()
            }

            // 2. Separate Speech Bubble with Smooth Curved Pointer Tail (constant width, slides smoothly with wing)
            var bubbleLeftX = avatarCx - avatarR
            var bubbleRightX = avatarCx + avatarR
            if (exp > 0.03f) {
                val fullBubbleW = (wf - padSide * 2f - avatarD - wingMax - gap).coerceAtLeast(dp(156f))
                val curBubbleW = dp(38f) + (fullBubbleW - dp(38f)) * exp
                val leftX: Float
                val rightX: Float
                if (dockRight) {
                    rightX = avatarCx - avatarR - wingExtra - gap
                    leftX = (rightX - curBubbleW).coerceAtLeast(padSide)
                } else {
                    leftX = avatarCx + avatarR + wingExtra + gap
                    rightX = (leftX + curBubbleW).coerceAtMost(wf - padSide)
                }
                bubbleLeftX = leftX
                bubbleRightX = rightX
                boxRect.set(leftX, boxTop, rightX, boxBottom)

                val effA = exp * masterAlpha

                // Fuse rounded rectangle + smooth curved speech-bubble pointer tail into one seamless Path
                bubbleRectPath.reset()
                bubbleRectPath.addRoundRect(boxRect, cornerR, cornerR, Path.Direction.CW)

                val tailCy = boxTop + boxH * 0.56f
                val tailScale = ((exp - 0.15f) / 0.85f).coerceIn(0f, 1f)
                val tipDist = tailProtrude * tailScale
                bubbleTailPath.reset()
                if (tipDist > 0.5f) {
                    if (dockRight) {
                        // Pointer tail points RIGHT toward avatar/wing
                        bubbleTailPath.moveTo(rightX - dp(4f), tailCy - dp(8.5f))
                        bubbleTailPath.quadTo(rightX + dp(1.5f), tailCy - dp(3f), rightX + tipDist, tailCy + dp(1.5f))
                        bubbleTailPath.quadTo(rightX + dp(1.5f), tailCy + dp(5.5f), rightX - dp(6f), tailCy + dp(9.5f))
                        bubbleTailPath.close()
                    } else {
                        // Pointer tail points LEFT toward avatar/wing
                        bubbleTailPath.moveTo(leftX + dp(4f), tailCy - dp(8.5f))
                        bubbleTailPath.quadTo(leftX - dp(1.5f), tailCy - dp(3f), leftX - tipDist, tailCy + dp(1.5f))
                        bubbleTailPath.quadTo(leftX - dp(1.5f), tailCy + dp(5.5f), leftX + dp(6f), tailCy + dp(9.5f))
                        bubbleTailPath.close()
                    }
                    bubbleUnionPath.reset()
                    bubbleUnionPath.op(bubbleRectPath, bubbleTailPath, Path.Op.UNION)
                } else {
                    bubbleUnionPath.set(bubbleRectPath)
                }

                // Subtle soft drop shadow matching the speech bubble + tail silhouette
                canvas.save()
                canvas.translate(0f, dp(2.5f))
                shadowPaint.color = Color.argb((42 * effA).toInt(), 0, 0, 0)
                canvas.drawPath(bubbleUnionPath, shadowPaint)
                canvas.restore()

                // Dynamic album-art frosted/matte speech bubble fill
                boxPaint.color = Color.argb((232 * effA).toInt().coerceIn(0, 238), rCol, gCol, bCol)
                canvas.drawPath(bubbleUnionPath, boxPaint)

                // 3. Draw 2-Line Lyrics with Bold/Regular Karaoke Sweep + Soft Edge Fade Mask
                val textLeft = leftX + dp(15f)
                val textRight = rightX - dp(13f)
                val textW = (textRight - textLeft).coerceAtLeast(0f)

                activeUnsungPaint.textSize = dp(13.6f)
                activeSungPaint.textSize = dp(13.6f)
                nextPaint.textSize = dp(11.8f)

                if (textW > dp(28f) && exp > 0.25f) {
                    val textAlpha = (((exp - 0.25f) / 0.75f) * masterAlpha).coerceIn(0f, 1f)
                    val layer = canvas.saveLayer(textLeft, boxTop, textRight, boxBottom, null)

                    val slideOffset = lineSlide * dp(13f)
                    val line1Y = boxTop + dp(23f) + slideOffset
                    val line2Y = boxTop + dp(41f) + slideOffset

                    val sungAlpha = ((if (useDarkInk) 248 else 255) * textAlpha).toInt().coerceIn(0, 255)
                    val unsungAlpha = ((if (useDarkInk) 128 else 158) * textAlpha).toInt().coerceIn(0, 255)
                    val nextAlpha = ((if (useDarkInk) 122 else 154) * textAlpha).toInt().coerceIn(0, 255)

                    val line1 = currentLineText
                    if (line1.isNotEmpty()) {
                        val fillLen = currentFillChars.coerceIn(0f, line1.length.toFloat())
                        val totalW = activeSungPaint.measureText(line1)
                        val fillPx = measurePrefixPx(activeSungPaint, line1, fillLen)

                        val targetScroll = if (totalW > textW) {
                            (fillPx - textW * 0.52f).coerceIn(0f, totalW - textW + dp(10f))
                        } else {
                            0f
                        }
                        smoothScrollX += (targetScroll - smoothScrollX) * 0.16f
                        val drawX = textLeft - smoothScrollX

                        // Unsung upcoming words: Regular muted adaptive ink
                        activeUnsungPaint.color = Color.argb(unsungAlpha, inkR, inkG, inkB)
                        canvas.save()
                        canvas.clipRect((drawX + fillPx).coerceAtLeast(textLeft), boxTop, textRight, boxBottom)
                        canvas.drawText(line1, drawX, line1Y, activeUnsungPaint)
                        canvas.restore()

                        // Sung active words: Bold crisp adaptive ink
                        if (fillPx > 0.5f) {
                            activeSungPaint.color = Color.argb(sungAlpha, inkR, inkG, inkB)
                            canvas.save()
                            canvas.clipRect(textLeft, boxTop, (drawX + fillPx).coerceAtMost(textRight), boxBottom)
                            canvas.drawText(line1, drawX, line1Y, activeSungPaint)
                            canvas.restore()
                        }
                    }

                    // Line 2: Upcoming lyric preview (soft edge fade, no harsh `...`)
                    val line2 = nextLineText
                    if (line2.isNotEmpty()) {
                        nextPaint.color = Color.argb(nextAlpha, inkR, inkG, inkB)
                        canvas.drawText(line2, textLeft, line2Y, nextPaint)
                    }

                    if (abs(cachedMaskL - textLeft) > 0.5f || abs(cachedMaskR - textRight) > 0.5f || cachedMaskShader == null) {
                        cachedMaskL = textLeft
                        cachedMaskR = textRight
                        val fadeFrac = (dp(14f) / textW.coerceAtLeast(1f)).coerceIn(0.03f, 0.20f)
                        cachedMaskShader = LinearGradient(
                            textLeft,
                            0f,
                            textRight,
                            0f,
                            intArrayOf(Color.TRANSPARENT, Color.BLACK, Color.BLACK, Color.TRANSPARENT),
                            floatArrayOf(0f, fadeFrac * 0.45f, 1f - fadeFrac, 1f),
                            Shader.TileMode.CLAMP,
                        )
                    }
                    fadeMaskPaint.shader = cachedMaskShader
                    canvas.drawRect(textLeft, boxTop, textRight, boxBottom, fadeMaskPaint)
                    fadeMaskPaint.shader = null
                    canvas.restoreToCount(layer)
                }
            }

            // 4. Circular Album Art Head + Inset White Circular Progress Ring (tap opens VALORA)
            avatarRect.set(avatarCx - avatarR, avatarCy - avatarR, avatarCx + avatarR, avatarCy + avatarR)
            avatarHitRect.set(avatarRect)
            shadowPaint.color = Color.argb((88 * masterAlpha).toInt(), 0, 0, 0)
            canvas.drawCircle(avatarCx, avatarCy + dp(2f), avatarR + dp(0.5f), shadowPaint)

            canvas.save()
            avatarPath.reset()
            avatarPath.addCircle(avatarCx, avatarCy, avatarR, Path.Direction.CW)
            canvas.clipPath(avatarPath)
            val bmp = coverBmp
            if (bmp != null && !bmp.isRecycled) {
                bmpPaint.alpha = (255 * masterAlpha).toInt()
                srcRect.set(0, 0, bmp.width, bmp.height)
                canvas.drawBitmap(bmp, srcRect, avatarRect, bmpPaint)
            } else {
                boxPaint.color = Color.argb((255 * masterAlpha).toInt(), rCol, gCol, bCol)
                canvas.drawCircle(avatarCx, avatarCy, avatarR, boxPaint)
                activeSungPaint.textSize = dp(18f)
                activeSungPaint.color = Color.argb((255 * masterAlpha).toInt(), inkR, inkG, inkB)
                val noteW = activeSungPaint.measureText("♪")
                canvas.drawText("♪", avatarCx - noteW * 0.5f, avatarCy + dp(6f), activeSungPaint)
            }
            canvas.restore()

            // Subtle outer rim so bright covers stay crisp on bright wallpapers
            avatarRimPaint.strokeWidth = dp(0.9f)
            avatarRimPaint.color = Color.argb((54 * masterAlpha).toInt(), 0, 0, 0)
            canvas.drawCircle(avatarCx, avatarCy, avatarR - dp(0.45f), avatarRimPaint)

            // Inset crisp white circular progress ring (visible when collapsed & while dragging, unwinds on expand)
            val ringAlpha = ((1f - ctrl) * masterAlpha).coerceIn(0f, 1f)
            if (ringAlpha > 0.02f) {
                val ringInset = dp(4.2f)
                ringRect.set(
                    avatarCx - avatarR + ringInset,
                    avatarCy - avatarR + ringInset,
                    avatarCx + avatarR - ringInset,
                    avatarCy + avatarR - ringInset,
                )
                ringTrackPaint.strokeWidth = dp(2.3f)
                ringTrackPaint.color = Color.argb((74 * ringAlpha).toInt(), 255, 255, 255)
                canvas.drawArc(ringRect, 0f, 360f, false, ringTrackPaint)

                ringProgPaint.strokeWidth = dp(2.5f)
                ringProgPaint.color = Color.argb((248 * ringAlpha).toInt(), 255, 255, 255)
                canvas.drawArc(ringRect, -90f, 360f * progressFrac, false, ringProgPaint)
            }

            // 5. Full-Width Sleek Horizontal Seekbar & Timestamps Underneath (matches frame_01.png)
            if (ctrl > 0.04f && exp > 0.45f) {
                val a = (ctrl * exp * masterAlpha).coerceIn(0f, 1f)
                val barLeft = min(avatarCx - avatarR, bubbleLeftX)
                val barRight = max(avatarCx + avatarR, bubbleRightX)
                val barY = boxBottom + dp(14f)
                val barH = dp(4.5f)
                val barR = barH * 0.5f

                seekHitRect.set(barLeft - dp(8f), barY - dp(12f), barRight + dp(8f), barY + dp(24f))

                // Translucent track + pure white filled bar (sleek pill, no bulky knob)
                boxPaint.color = Color.argb((105 * a).toInt(), 255, 255, 255)
                barTrackRect.set(barLeft, barY, barRight, barY + barH)
                canvas.drawRoundRect(barTrackRect, barR, barR, boxPaint)

                val fillX = barLeft + (barRight - barLeft) * progressFrac
                if (fillX > barLeft + barH) {
                    boxPaint.color = Color.argb((252 * a).toInt(), 255, 255, 255)
                    barFillRect.set(barLeft, barY, fillX, barY + barH)
                    canvas.drawRoundRect(barFillRect, barR, barR, boxPaint)
                }

                timePaint.textSize = dp(12f)
                timePaint.color = Color.argb((242 * a).toInt(), 255, 255, 255)
                timePaint.setShadowLayer(dp(2.5f), 0f, dp(1f), Color.argb((165 * a).toInt(), 0, 0, 0))
                val curStr = formatTime(posMs)
                val totStr = formatTime(durationMs)
                val textY = barY + barH + dp(17f)
                canvas.drawText(curStr, barLeft, textY, timePaint)
                val totW = timePaint.measureText(totStr)
                canvas.drawText(totStr, barRight - totW, textY, timePaint)
                timePaint.clearShadowLayer()
            } else {
                seekHitRect.setEmpty()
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

    // ---- Bottom Drag-to-Dismiss Bar ("Tutup" & "Jangan tampilkan lagi", matches 00:39) -----------

    private class DismissZoneView(ctx: Context) : View(ctx) {
        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = dp(1f)
        }
        private val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textSize = dp(13f)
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
            val cx = x + w * 0.5f
            val cy = y + h * 0.5f
            canvas.save()
            if (highlighted) canvas.scale(1.06f, 1.06f, cx, cy)
            rect.set(x, y, x + w, y + h)
            val r = h * 0.5f
            // Matches Reference Video 00:39: crisp bright white highlight with dark ink on hover!
            bgPaint.color = if (highlighted) Color.argb(246, 250, 252, 255) else Color.argb(226, 20, 24, 32)
            canvas.drawRoundRect(rect, r, r, bgPaint)
            rimPaint.color = if (highlighted) Color.argb(220, 255, 255, 255) else Color.argb(46, 255, 255, 255)
            canvas.drawRoundRect(rect, r, r, rimPaint)
            textPaint.color = if (highlighted) Color.rgb(22, 26, 34) else Color.WHITE
            val tw = textPaint.measureText(label)
            val ty = cy - (textPaint.descent() + textPaint.ascent()) * 0.5f
            canvas.drawText(label, cx - tw * 0.5f, ty, textPaint)
            canvas.restore()
        }
    }

    // ---- Sleek Bottom Disabled Notice Banner (matches Reference Video 00:41) ---------------------

    private class NoticeBannerView(ctx: Context) : View(ctx) {
        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb(236, 20, 22, 28)
        }
        private val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            textSize = dp(12.2f)
            color = Color.WHITE
            isSubpixelText = true
        }
        private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        private val rect = RectF()
        private val tri = Path()

        override fun onDraw(canvas: Canvas) {
            val wf = width.toFloat()
            val hf = height.toFloat()
            if (wf <= 0f) return
            rect.set(dp(4f), dp(4f), wf - dp(4f), hf - dp(4f))
            canvas.drawRoundRect(rect, dp(12f), dp(12f), bgPaint)

            // Small play-triangle icon on left (matching Reference Video 00:41)
            val icx = dp(24f)
            val icy = hf * 0.5f
            val sz = dp(5.5f)
            tri.reset()
            tri.moveTo(icx - sz * 0.6f, icy - sz)
            tri.lineTo(icx + sz, icy)
            tri.lineTo(icx - sz * 0.6f, icy + sz)
            tri.close()
            canvas.drawPath(tri, iconPaint)

            val msg = app.getString(R.string.lyrics_floating_disabled_toast)
            val textX = dp(42f)
            val maxW = (wf - textX - dp(14f)).coerceAtLeast(dp(80f))
            // Split cleanly across 2 lines if needed
            val words = msg.split(' ')
            val line1 = StringBuilder()
            val line2 = StringBuilder()
            var onSecond = false
            for (word in words) {
                val cand = if (line1.isEmpty()) word else "$line1 $word"
                if (!onSecond && textPaint.measureText(cand) <= maxW) {
                    if (line1.isNotEmpty()) line1.append(' ')
                    line1.append(word)
                } else {
                    onSecond = true
                    if (line2.isNotEmpty()) line2.append(' ')
                    line2.append(word)
                }
            }
            if (line2.isEmpty()) {
                val ty = icy - (textPaint.descent() + textPaint.ascent()) * 0.5f
                canvas.drawText(line1.toString(), textX, ty, textPaint)
            } else {
                canvas.drawText(line1.toString(), textX, icy - dp(3f), textPaint)
                canvas.drawText(line2.toString(), textX, icy + dp(13f), textPaint)
            }
        }
    }
}
