package com.liquidglass.launcher.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.*
import android.os.Build
import android.os.SystemClock
import android.view.*
import android.widget.OverScroller
import com.liquidglass.launcher.depth.DepthWallpaperManager
import com.liquidglass.launcher.depth.WallpaperAssets
import com.liquidglass.launcher.icon.LiquidGlassIconEngine
import com.liquidglass.launcher.model.AppEntry
import com.liquidglass.launcher.settings.LauncherPrefs
import com.liquidglass.launcher.shader.WaterDropRippleController
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.*

/**
 * Hardware-accelerated Liquid Glass Home Screen View.
 * - NO app drawer: ALL system + downloaded apps live across paginated home screens.
 * - Zero background box/card behind or beside app icons.
 * - Multi-layer Depth Wallpaper + Giant Glass Depth Clock occluded behind foreground cutouts.
 * - Live per-icon animations (floating, breathing, specular shimmer, jelly touch bounce).
 * - Water-drop ripple scroll transitions + droplet particles + Android 13+ AGSL GPU refraction.
 */
@SuppressLint("ViewConstructor")
class LiquidGlassHomeView(
    context: Context,
    private val prefs: LauncherPrefs,
    private val iconEngine: LiquidGlassIconEngine,
    private val callbacks: Callbacks
) : View(context) {

    interface Callbacks {
        fun onAppClick(entry: AppEntry, launchX: Float, launchY: Float)
        fun onAppLongPress(entry: AppEntry, screenX: Float, screenY: Float)
        fun onEmptyLongPress(screenX: Float, screenY: Float)
        fun onOpenSearch()
        fun onOpenSettings()
        fun onOpenWallpaper()
        fun onHapticTick(strong: Boolean)
    }

    private val density = context.resources.displayMetrics.density
    private val scaledDensity = context.resources.displayMetrics.scaledDensity
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val scroller = OverScroller(context)
    private val rippleCtrl = WaterDropRippleController()
    private val gestureHelper = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onLongPress(e: MotionEvent) {
            if (isDragging || abs(e.x - downX) > touchSlop || abs(e.y - downY) > touchSlop) return
            val hit = hitTestIcon(e.x, e.y)
            callbacks.onHapticTick(true)
            if (prefs.touchRipples) {
                rippleCtrl.spawnRipple(e.x, e.y, width * 0.42f, 1.0f * (prefs.waterDropIntensityPct / 100f), SystemClock.uptimeMillis())
            }
            if (hit != null) {
                callbacks.onAppLongPress(hit.entry, e.x, e.y)
            } else {
                callbacks.onEmptyLongPress(e.x, e.y)
            }
        }
    })

    // Insets (Pixel 10a punch hole / gesture bar & Realme C83 notch / 3-button nav)
    private var topInset = (28 * density).toInt()
    private var bottomInset = (24 * density).toInt()

    // App pages & dock
    private var allApps: List<AppEntry> = emptyList()
    private var dockApps: List<AppEntry> = emptyList()
    private var pages: List<List<AppEntry>> = emptyList()
    private val iconBitmaps = HashMap<String, Bitmap>()

    // Scroll & page state
    private var scrollPos = 0f // In page units (0.0 .. pages.size - 1)
    private var currentPage = 0
    private var isDragging = false
    private var isVerticalSwipe = false
    private var downX = 0f
    private var downY = 0f
    private var lastX = 0f
    private var velocityTracker: VelocityTracker? = null
    private var lastDropSpawnX = 0f

    // Depth parallax state
    private var tiltX = 0f
    private var tiltY = 0f
    private var wallpaperAssets: WallpaperAssets? = null
    private var lastSettingsVersion = -1

    // Pressed icon jelly bounce state
    private var pressedKey: String? = null
    private var pressStartMs = 0L
    private var lastReleaseKey: String? = null
    private var lastReleaseMs = 0L

    // Hit-test cache updated each frame
    private data class IconHit(val entry: AppEntry, val rect: RectF, val isDock: Boolean)
    private val visibleHits = ArrayList<IconHit>(40)
    private val searchBtnRect = RectF()
    private val settingsBtnRect = RectF()

    // Paints (reused for zero GC churn at 120fps)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val clockPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val clockStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val datePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tempRect = RectF()
    private val dockRect = RectF()
    private val path = Path()

    // Time formatter
    private val fmt12 = SimpleDateFormat("h:mm", Locale.getDefault())
    private val fmt24 = SimpleDateFormat("HH:mm", Locale.getDefault())
    private val fmtDate = SimpleDateFormat("EEE, d MMMM", Locale.getDefault())
    private var lastClockText = ""
    private var lastDateText = ""
    private var lastClockCheckMs = 0L

    // Dedicated GPU RenderNode / wallpaper image cache for optional API 33+ AGSL refraction
    private var agslActive = false
    private var activeResumed = true

    // Cached layout metrics
    private var lastLayoutW = 0
    private var lastLayoutH = 0

    init {
        isFocusable = true
        isClickable = true
        setLayerType(LAYER_TYPE_HARDWARE, null)
        clockPaint.typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        clockPaint.textAlign = Paint.Align.CENTER
        clockStrokePaint.typeface = clockPaint.typeface
        clockStrokePaint.textAlign = Paint.Align.CENTER
        clockStrokePaint.style = Paint.Style.STROKE
        datePaint.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        datePaint.textAlign = Paint.Align.CENTER
        labelPaint.typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        labelPaint.textAlign = Paint.Align.CENTER
    }

    fun setSystemInsets(top: Int, bottom: Int) {
        topInset = top.coerceAtLeast((18 * density).toInt())
        bottomInset = bottom.coerceAtLeast((12 * density).toInt())
        invalidate()
    }

    fun setTilt(tx: Float, ty: Float) {
        if (!prefs.depthEnabled) {
            tiltX = 0f; tiltY = 0f
            return
        }
        tiltX = tx
        tiltY = ty
    }

    fun setActive(active: Boolean) {
        activeResumed = active
        if (active) {
            checkRefreshFromPrefs()
            postInvalidateOnAnimation()
        }
    }

    fun setApps(all: List<AppEntry>, dock: List<AppEntry>) {
        allApps = all
        dockApps = dock
        rebuildPages()
        // Trigger async liquid glass icon synthesis for every app
        for (entry in all) {
            val cached = iconEngine.getCached(entry)
            if (cached != null) {
                iconBitmaps[entry.key] = cached
            } else {
                iconEngine.loadIconAsync(entry) { bmp ->
                    post {
                        iconBitmaps[entry.key] = bmp
                        invalidate()
                    }
                }
            }
        }
        invalidate()
    }

    fun checkRefreshFromPrefs() {
        val ver = prefs.settingsVersion
        if (ver != lastSettingsVersion || wallpaperAssets == null) {
            lastSettingsVersion = ver
            wallpaperAssets = DepthWallpaperManager.load(context, prefs)
            rebuildPages()
            // Reload any newly invalidated glass icons
            iconBitmaps.clear()
            for (entry in allApps) {
                val cached = iconEngine.getCached(entry)
                if (cached != null) iconBitmaps[entry.key] = cached
                else iconEngine.loadIconAsync(entry) { bmp ->
                    post {
                        iconBitmaps[entry.key] = bmp
                        invalidate()
                    }
                }
            }
            invalidate()
        }
    }

    private fun rebuildPages() {
        val cols = prefs.gridColumns
        val rows = prefs.gridRows
        val showDock = prefs.showDock
        val dockKeySet = if (showDock) dockApps.map { it.key }.toSet() else emptySet()
        // Show ALL apps across home screen pages (exclude only those pinned inside visible dock to avoid dupes)
        val homeList = allApps.filter { it.key !in dockKeySet }

        val result = ArrayList<List<AppEntry>>()
        // Page 1 reserves breathing room at top for the giant Depth Clock when enabled!
        val page1Rows = if (prefs.showDepthClock) max(2, rows - 2) else rows
        val page1Cap = cols * page1Rows
        val fullCap = cols * rows

        var idx = 0
        if (homeList.isNotEmpty()) {
            val end = min(homeList.size, page1Cap)
            result.add(homeList.subList(0, end))
            idx = end
        }
        while (idx < homeList.size) {
            val end = min(homeList.size, idx + fullCap)
            result.add(homeList.subList(idx, end))
            idx = end
        }
        if (result.isEmpty()) result.add(emptyList())
        pages = result
        currentPage = currentPage.coerceIn(0, pages.lastIndex)
        scrollPos = scrollPos.coerceIn(0f, pages.lastIndex.toFloat())
    }

    fun goToFirstPage() {
        if (pages.isEmpty()) return
        currentPage = 0
        smoothScrollToPage(0)
        if (prefs.touchRipples) {
            rippleCtrl.spawnRipple(width * 0.5f, height * 0.48f, width * 0.55f, 0.9f * (prefs.waterDropIntensityPct / 100f), SystemClock.uptimeMillis())
        }
    }

    fun triggerRefreshIcons() {
        iconEngine.clearMemoryAndDisk()
        iconBitmaps.clear()
        prefs.bumpIconCacheVersion()
        checkRefreshFromPrefs()
        if (prefs.touchRipples) {
            rippleCtrl.spawnRipple(width * 0.5f, height * 0.5f, width * 0.65f, 1.2f, SystemClock.uptimeMillis())
        }
    }

    private fun smoothScrollToPage(target: Int) {
        val clamped = target.coerceIn(0, pages.lastIndex.coerceAtLeast(0))
        currentPage = clamped
        val startX = (scrollPos * 1000f).toInt()
        val endX = clamped * 1000
        scroller.abortAnimation()
        scroller.startScroll(startX, 0, endX - startX, 0, 440)
        invalidate()
    }

    private fun hitTestIcon(x: Float, y: Float): IconHit? {
        for (i in visibleHits.lastIndex downTo 0) {
            val h = visibleHits[i]
            if (h.rect.contains(x, y)) return h
        }
        return null
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val now = SystemClock.uptimeMillis()
        gestureHelper.onTouchEvent(event)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                scroller.abortAnimation()
                downX = event.x
                downY = event.y
                lastX = event.x
                lastDropSpawnX = event.x
                isDragging = false
                isVerticalSwipe = false
                velocityTracker?.recycle()
                velocityTracker = VelocityTracker.obtain().apply { addMovement(event) }

                val hit = hitTestIcon(event.x, event.y)
                if (hit != null) {
                    pressedKey = hit.entry.key
                    pressStartMs = now
                } else {
                    pressedKey = null
                }
                if (prefs.touchRipples && prefs.waterDropIntensityPct > 0) {
                    rippleCtrl.spawnRipple(
                        event.x, event.y,
                        width * 0.30f,
                        0.68f * (prefs.waterDropIntensityPct / 100f),
                        now,
                        spawnDrops = false
                    )
                }
                invalidate()
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                velocityTracker?.addMovement(event)
                val dx = event.x - downX
                val dy = event.y - downY

                if (!isDragging && !isVerticalSwipe) {
                    if (abs(dy) > touchSlop * 1.4f && abs(dy) > abs(dx) * 1.4f) {
                        isVerticalSwipe = true
                        pressedKey = null
                    } else if (abs(dx) > touchSlop && abs(dx) > abs(dy)) {
                        isDragging = true
                        pressedKey = null
                    }
                }

                if (isDragging && width > 0) {
                    val delta = lastX - event.x
                    val pageDelta = delta / width.toFloat()
                    var next = scrollPos + pageDelta
                    // Soft rubber-band resistance at edges
                    val maxP = pages.lastIndex.toFloat().coerceAtLeast(0f)
                    if (next < 0f) next = scrollPos + pageDelta * 0.28f
                    if (next > maxP) next = scrollPos + pageDelta * 0.28f
                    scrollPos = next.coerceIn(-0.35f, maxP + 0.35f)
                    lastX = event.x

                    // Spawn trailing water-drop ripple while swiping between pages!
                    if (prefs.touchRipples && prefs.waterDropIntensityPct > 0 && abs(event.x - lastDropSpawnX) > 78 * density) {
                        lastDropSpawnX = event.x
                        rippleCtrl.spawnRipple(
                            event.x, event.y,
                            width * 0.26f,
                            0.55f * (prefs.waterDropIntensityPct / 100f),
                            now,
                            spawnDrops = true
                        )
                    }
                    invalidate()
                }
                return true
            }

            MotionEvent.ACTION_UP -> {
                velocityTracker?.computeCurrentVelocity(1000)
                val vx = velocityTracker?.xVelocity ?: 0f
                val vy = velocityTracker?.yVelocity ?: 0f
                velocityTracker?.recycle()
                velocityTracker = null

                val totalDy = event.y - downY

                if (isVerticalSwipe) {
                    if (totalDy < -75 * density || vy < -900f) {
                        callbacks.onHapticTick(false)
                        callbacks.onOpenSearch()
                    } else if (totalDy > 95 * density || vy > 1100f) {
                        callbacks.onHapticTick(false)
                        callbacks.onOpenSearch()
                    }
                } else if (isDragging) {
                    val target = when {
                        vx < -650f -> floor(scrollPos + 1f).toInt()
                        vx > 650f -> ceil(scrollPos - 1f).toInt()
                        else -> scrollPos.roundToInt()
                    }
                    if (target != currentPage && prefs.waterDropIntensityPct > 0) {
                        callbacks.onHapticTick(false)
                        rippleCtrl.spawnRipple(
                            if (target > currentPage) width * 0.78f else width * 0.22f,
                            event.y,
                            width * 0.44f,
                            0.85f * (prefs.waterDropIntensityPct / 100f),
                            now,
                            spawnDrops = true
                        )
                    }
                    smoothScrollToPage(target)
                } else {
                    // Check quick top glass buttons first
                    if (searchBtnRect.contains(event.x, event.y)) {
                        callbacks.onHapticTick(false)
                        callbacks.onOpenSearch()
                    } else if (settingsBtnRect.contains(event.x, event.y)) {
                        callbacks.onHapticTick(false)
                        callbacks.onOpenSettings()
                    } else {
                        val hit = hitTestIcon(event.x, event.y)
                        if (hit != null) {
                            lastReleaseKey = hit.entry.key
                            lastReleaseMs = now
                            callbacks.onHapticTick(false)
                            if (prefs.touchRipples && prefs.waterDropIntensityPct > 0) {
                                rippleCtrl.spawnRipple(
                                    hit.rect.centerX(), hit.rect.centerY(),
                                    width * 0.36f,
                                    0.95f * (prefs.waterDropIntensityPct / 100f),
                                    now,
                                    spawnDrops = true
                                )
                            }
                            callbacks.onAppClick(hit.entry, hit.rect.centerX(), hit.rect.centerY())
                        }
                    }
                }
                pressedKey = null
                isDragging = false
                isVerticalSwipe = false
                invalidate()
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                velocityTracker?.recycle()
                velocityTracker = null
                pressedKey = null
                isDragging = false
                isVerticalSwipe = false
                smoothScrollToPage(scrollPos.roundToInt())
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        lastLayoutW = width; lastLayoutH = height

        val now = SystemClock.uptimeMillis()
        if (scroller.computeScrollOffset()) {
            scrollPos = scroller.currX / 1000f
        }

        val assets = wallpaperAssets ?: DepthWallpaperManager.load(context, prefs).also { wallpaperAssets = it }
        val depthMult = if (prefs.depthEnabled) (prefs.depthStrengthPct / 100f) else 0f
        val maxPage = pages.lastIndex.coerceAtLeast(1).toFloat()
        val normScroll = (scrollPos / maxPage).coerceIn(0f, 1f)

        // Parallax offsets per depth plane
        val bgOffX = -tiltX * 18f * density * depthMult + (0.5f - normScroll) * 26f * density * depthMult
        val bgOffY = -tiltY * 14f * density * depthMult
        val clockOffX = -tiltX * 26f * density * depthMult
        val clockOffY = -tiltY * 20f * density * depthMult
        val fgOffX = tiltX * 12f * density * depthMult + (0.5f - normScroll) * 14f * density * depthMult
        val fgOffY = tiltY * 10f * density * depthMult
        val iconParX = tiltX * 18f * density * depthMult
        val iconParY = tiltY * 13f * density * depthMult

        // 1. LAYER 1: Deep Background Wallpaper
        val bgRect = DepthWallpaperManager.computeCoverRect(assets.background.width, assets.background.height, w, h, 1.12f, bgOffX, bgOffY)
        bmpPaint.alpha = 255
        canvas.drawBitmap(assets.background, null, bgRect, bmpPaint)

        // Subtle atmospheric readability scrim only very softly at bottom behind dock
        paint.reset()
        paint.shader = LinearGradient(
            0f, h * 0.62f, 0f, h,
            Color.TRANSPARENT, Color.argb(92, 4, 10, 22), Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, h * 0.62f, w, h, paint)
        paint.shader = null

        // Subtle page-transition liquid background wave sheen
        val scrollFrac = abs(scrollPos - scrollPos.roundToInt())
        if (scrollFrac > 0.01f && prefs.waterDropIntensityPct > 0) {
            val waveAlpha = (sin(scrollFrac * Math.PI) * 34f * (prefs.waterDropIntensityPct / 100f)).toInt().coerceIn(0, 68)
            paint.color = Color.argb(waveAlpha, 140, 232, 255)
            paint.shader = RadialGradient(
                w * (0.5f + (scrollPos - currentPage) * -0.45f), h * 0.5f, w * 0.8f,
                Color.argb(waveAlpha, 190, 245, 255), Color.TRANSPARENT, Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, w, h, paint)
            paint.shader = null
        }

        // 2. LAYER 2: Giant Liquid Glass Depth Clock (sits BEHIND the mountain peak / sphere / lotus cutout!)
        if (prefs.showDepthClock) {
            val clockAlpha = if (prefs.clockOnPageOneOnly) {
                (1f - scrollPos.coerceIn(0f, 1f)).pow(1.4f)
            } else 1f
            if (clockAlpha > 0.02f) {
                val slideX = if (prefs.clockOnPageOneOnly) -scrollPos * w * 0.42f else 0f
                drawDepthClock(canvas, w, h, now, assets.clockAnchorYFrac, clockOffX + slideX, clockOffY, clockAlpha, assets.accentColor)
            }
        }

        // 3. LAYER 3: Foreground Depth Cutout (genuinely occludes the lower edge of the Depth Clock!)
        val fgBmp = assets.foregroundCutout
        if (fgBmp != null && prefs.depthEnabled) {
            val fgRect = DepthWallpaperManager.computeCoverRect(fgBmp.width, fgBmp.height, w, h, 1.12f, fgOffX, fgOffY)
            // Keep cutout strongest on page 1 where clock peeks behind, softly visible on all pages for depth!
            val fgVis = if (prefs.clockOnPageOneOnly) (0.55f + 0.45f * (1f - scrollPos.coerceIn(0f, 1f))) else 1f
            bmpPaint.alpha = (255 * fgVis).toInt()
            canvas.drawBitmap(fgBmp, null, fgRect, bmpPaint)
            bmpPaint.alpha = 255
        }

        // Optional subtle floating water dust particles drifting softly for living depth
        if (prefs.iconAnimMode > 0) {
            drawAmbientLiquidBokeh(canvas, w, h, now, iconParX * 0.4f, iconParY * 0.4f)
        }

        // 4. LAYER 4: Paginated Borderless Liquid Glass App Icons (NO APP DRAWER!)
        visibleHits.clear()
        val dockHeight = if (prefs.showDock) (82 * density) else 0f
        val dockBottom = h - bottomInset - (10 * density)
        val dockTop = dockBottom - dockHeight
        val indicatorY = if (prefs.showDock) dockTop - (22 * density) else h - bottomInset - (26 * density)
        val topHeaderBottom = topInset + (44 * density)

        drawTopGlassBar(canvas, w, topInset.toFloat())

        val speedMult = prefs.iconAnimSpeedPct / 100f
        val timeSec = now / 1000f * speedMult
        val waterStrength = prefs.waterDropIntensityPct / 100f
        val scrollMode = prefs.scrollEffectMode

        for (pIdx in pages.indices) {
            val rel = pIdx - scrollPos
            if (rel < -1.25f || rel > 1.25f) continue
            val pageApps = pages[pIdx]
            drawHomePage(canvas, pIdx, pageApps, rel, w, h, topHeaderBottom, indicatorY - 14 * density, timeSec, now, iconParX, iconParY, waterStrength, scrollMode)
        }

        // 5. LAYER 5: Water-Drop Merging Page Indicators
        if (pages.size > 1) {
            drawWaterDropPageDots(canvas, w * 0.5f, indicatorY, assets.accentColor)
        }

        // 6. LAYER 6: Floating Transparent Liquid Glass Dock (Zero opaque bar!)
        if (prefs.showDock && dockApps.isNotEmpty()) {
            drawLiquidGlassDock(canvas, w, dockTop, dockBottom, assets, timeSec, now, iconParX * 0.55f, iconParY * 0.55f)
        }

        // 7. LAYER 7: Water-Drop Touch Ripples & Caustic Droplets
        rippleCtrl.drawOverlays(canvas, now, paint)

        // Optional Android 13+ GPU AGSL refraction shimmer when a water-drop ripple is active!
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && prefs.highQualityShader && prefs.waterDropIntensityPct > 0) {
            val primary = rippleCtrl.getPrimaryRipple(now)
            if (primary != null) {
                val t = ((now - primary.startMs).toFloat() / primary.durationMs).coerceIn(0f, 1f)
                val eff = WaterDropRippleController.AgslShaderFactory.createRippleEffect(
                    w, h, primary.x, primary.y, t, primary.strength * 0.55f
                )
                if (eff != null) {
                    setRenderEffect(eff)
                    agslActive = true
                }
            } else if (agslActive) {
                setRenderEffect(null)
                agslActive = false
            }
        } else if (agslActive && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            setRenderEffect(null)
            agslActive = false
        }

        // Schedule next frame smoothly (runs 60-120Hz while animating / resumed)
        if (activeResumed && (scroller.computeScrollOffset() || rippleCtrl.hasActiveEffects(now) || prefs.iconAnimMode > 0 || prefs.iconShimmer || prefs.depthEnabled || lastReleaseKey != null && now - lastReleaseMs < 600L)) {
            postInvalidateOnAnimation()
        }
    }

    private fun drawDepthClock(
        canvas: Canvas,
        w: Float,
        h: Float,
        nowMs: Long,
        anchorYFrac: Float,
        offX: Float,
        offY: Float,
        alphaFrac: Float,
        accentColor: Int
    ) {
        if (nowMs - lastClockCheckMs > 1000L || lastClockText.isEmpty()) {
            lastClockCheckMs = nowMs
            val d = Date()
            lastClockText = if (prefs.use24Hour) fmt24.format(d) else fmt12.format(d)
            lastDateText = fmtDate.format(d).uppercase(Locale.getDefault())
        }

        val cx = w * 0.5f + offX
        val baseSize = (104f * (prefs.clockSizePct / 100f)) * density
        clockPaint.textSize = baseSize.coerceAtMost(w * 0.34f)
        clockStrokePaint.textSize = clockPaint.textSize
        val fm = clockPaint.fontMetrics
        val userOffY = (prefs.clockOffsetYPct / 100f) * h * 0.25f
        val cy = h * anchorYFrac + offY + userOffY + (fm.descent - fm.ascent) * 0.32f
        val aInt = (alphaFrac * 255f).toInt().coerceIn(0, 255)

        // Subtle date line above clock in floating glass text
        if (prefs.showDateLine) {
            datePaint.textSize = (13.5f * scaledDensity).coerceIn(24f, 44f)
            datePaint.letterSpacing = 0.22f
            datePaint.color = Color.argb((aInt * 0.86f).toInt(), 238, 248, 255)
            datePaint.setShadowLayer(8f * density, 0f, 2f * density, Color.argb((aInt * 0.45f).toInt(), 0, 8, 22))
            canvas.drawText(lastDateText, cx, cy + fm.ascent + (8 * density), datePaint)
            datePaint.clearShadowLayer()
        }

        // Soft floating atmospheric shadow behind giant glass clock
        clockPaint.style = Paint.Style.FILL
        clockPaint.shader = null
        clockPaint.color = Color.argb((aInt * 0.26f).toInt(), 0, 10, 28)
        canvas.drawText(lastClockText, cx + 2f * density, cy + 7f * density, clockPaint)

        val topY = cy + fm.ascent
        val botY = cy + fm.descent
        when (prefs.clockStyleMode) {
            1 -> {
                // Outlined Crystal Glass
                clockPaint.shader = LinearGradient(
                    0f, topY, 0f, botY,
                    Color.argb((aInt * 0.22f).toInt(), 255, 255, 255),
                    Color.argb((aInt * 0.06f).toInt(), 180, 232, 255),
                    Shader.TileMode.CLAMP
                )
                canvas.drawText(lastClockText, cx, cy, clockPaint)
                clockStrokePaint.strokeWidth = 2.8f * density
                clockStrokePaint.shader = LinearGradient(
                    0f, topY, w * 0.4f, botY,
                    intArrayOf(
                        Color.argb((aInt * 0.96f).toInt(), 255, 255, 255),
                        Color.argb((aInt * 0.55f).toInt(), Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)),
                        Color.argb((aInt * 0.85f).toInt(), 220, 245, 255)
                    ), null, Shader.TileMode.CLAMP
                )
                canvas.drawText(lastClockText, cx, cy, clockStrokePaint)
            }
            2 -> {
                // Frosted Pearl
                clockPaint.shader = LinearGradient(
                    0f, topY, 0f, botY,
                    Color.argb((aInt * 0.92f).toInt(), 255, 255, 255),
                    Color.argb((aInt * 0.52f).toInt(), 205, 228, 255),
                    Shader.TileMode.CLAMP
                )
                canvas.drawText(lastClockText, cx, cy, clockPaint)
            }
            3 -> {
                // Iridescent Prism Glass
                val shift = sin(nowMs / 2400.0).toFloat() * w * 0.25f
                clockPaint.shader = LinearGradient(
                    cx - w * 0.35f + shift, topY, cx + w * 0.35f + shift, botY,
                    intArrayOf(
                        Color.argb((aInt * 0.86f).toInt(), 255, 168, 238),
                        Color.argb((aInt * 0.78f).toInt(), 132, 236, 255),
                        Color.argb((aInt * 0.82f).toInt(), 165, 255, 204),
                        Color.argb((aInt * 0.86f).toInt(), 255, 228, 152)
                    ), null, Shader.TileMode.CLAMP
                )
                canvas.drawText(lastClockText, cx, cy, clockPaint)
                clockStrokePaint.strokeWidth = 1.6f * density
                clockStrokePaint.shader = null
                clockStrokePaint.color = Color.argb((aInt * 0.72f).toInt(), 255, 255, 255)
                canvas.drawText(lastClockText, cx, cy, clockStrokePaint)
            }
            else -> {
                // Default: Translucent Liquid Glass (exact iOS 26 depth clock feel!)
                clockPaint.shader = LinearGradient(
                    0f, topY, 0f, botY,
                    intArrayOf(
                        Color.argb((aInt * 0.82f).toInt(), 255, 255, 255),
                        Color.argb((aInt * 0.42f).toInt(), 216, 240, 255),
                        Color.argb((aInt * 0.62f).toInt(), Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor))
                    ), null, Shader.TileMode.CLAMP
                )
                canvas.drawText(lastClockText, cx, cy, clockPaint)
                // Crisp outer specular glass rim highlight
                clockStrokePaint.strokeWidth = 1.5f * density
                clockStrokePaint.shader = LinearGradient(
                    0f, topY, 0f, botY,
                    Color.argb((aInt * 0.88f).toInt(), 255, 255, 255),
                    Color.argb((aInt * 0.28f).toInt(), 255, 255, 255),
                    Shader.TileMode.CLAMP
                )
                canvas.drawText(lastClockText, cx, cy, clockStrokePaint)
            }
        }
        clockPaint.shader = null
        clockStrokePaint.shader = null
    }

    private fun drawAmbientLiquidBokeh(canvas: Canvas, w: Float, h: Float, nowMs: Long, parX: Float, parY: Float) {
        val t = nowMs / 1000f
        paint.reset()
        paint.isAntiAlias = true
        for (i in 0 until 7) {
            val seed = i * 1.73f
            val bx = ((sin(t * 0.24f + seed) * 0.45f + 0.5f) * w) + parX * (0.5f + i * 0.14f)
            val by = (((i * 0.16f + t * 0.015f) % 1.1f) - 0.05f) * h + parY
            val rad = (4f + (i % 3) * 3.5f) * density
            val alpha = (18 + (sin(t * 0.9f + seed) * 14f)).toInt().coerceIn(8, 38)
            paint.style = Paint.Style.FILL
            paint.color = Color.argb(alpha, 205, 244, 255)
            canvas.drawCircle(bx, by, rad, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1f * density
            paint.color = Color.argb(alpha + 16, 255, 255, 255)
            canvas.drawCircle(bx, by, rad, paint)
        }
    }

    private fun drawTopGlassBar(canvas: Canvas, w: Float, top: Float) {
        val btnSize = 36 * density
        val y = top + 6 * density
        val r = btnSize * 0.5f

        // Settings liquid glass droplet button (top-right)
        settingsBtnRect.set(w - 16 * density - btnSize, y, w - 16 * density, y + btnSize)
        drawGlassPill(canvas, settingsBtnRect, r, 46, 132)
        // Minimal crisp gear icon glyph
        paint.reset()
        paint.isAntiAlias = true
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2.0f * density
        paint.color = Color.argb(235, 245, 252, 255)
        val scx = settingsBtnRect.centerX()
        val scy = settingsBtnRect.centerY()
        canvas.drawCircle(scx, scy, 5.2f * density, paint)
        for (k in 0 until 6) {
            val ang = Math.toRadians(k * 60.0).toFloat()
            canvas.drawLine(
                scx + cos(ang) * 7.2f * density, scy + sin(ang) * 7.2f * density,
                scx + cos(ang) * 9.8f * density, scy + sin(ang) * 9.8f * density, paint
            )
        }

        // Search glass droplet button (next to settings)
        searchBtnRect.set(settingsBtnRect.left - 10 * density - btnSize, y, settingsBtnRect.left - 10 * density, y + btnSize)
        drawGlassPill(canvas, searchBtnRect, r, 46, 132)
        val qcx = searchBtnRect.centerX() - 1.5f * density
        val qcy = searchBtnRect.centerY() - 1.5f * density
        canvas.drawCircle(qcx, qcy, 6.2f * density, paint)
        canvas.drawLine(qcx + 4.4f * density, qcy + 4.4f * density, qcx + 8.6f * density, qcy + 8.6f * density, paint)
    }

    private fun drawHomePage(
        canvas: Canvas,
        pageIndex: Int,
        pageApps: List<AppEntry>,
        rel: Float,
        w: Float,
        h: Float,
        topBound: Float,
        botBound: Float,
        timeSec: Float,
        nowMs: Long,
        parX: Float,
        parY: Float,
        waterStrength: Float,
        scrollMode: Int
    ) {
        val cols = prefs.gridColumns
        val rows = prefs.gridRows
        val page1Rows = if (prefs.showDepthClock && pageIndex == 0) max(2, rows - 2) else rows
        val hPad = 16 * density
        val usableW = w - hPad * 2

        val areaTop = if (prefs.showDepthClock && pageIndex == 0) {
            // Leave majestic open sky + depth peak zone above the icons on page 1!
            max(topBound, h * 0.44f)
        } else {
            topBound + 12 * density
        }
        val usableH = (botBound - areaTop).coerceAtLeast(100 * density)
        val cellW = usableW / cols
        val cellH = usableH / page1Rows
        val baseIconSize = min(cellW * 0.72f, cellH * 0.66f) * (prefs.iconSizePct / 100f)
        val iconSize = baseIconSize.coerceIn(42 * density, 96 * density)

        val absRel = abs(rel).coerceIn(0f, 1.4f)

        for (i in pageApps.indices) {
            val entry = pageApps[i]
            val col = i % cols
            val row = i / cols
            if (row >= page1Rows) break

            var cx = hPad + col * cellW + cellW * 0.5f + rel * w
            var cy = areaTop + row * cellH + cellH * 0.43f

            // Water-Drop Transition & Scroll Effects!
            var trScale = 1f
            var trAlpha = 1f
            var trRot = 0f
            if (absRel > 0.004f && waterStrength > 0.01f) {
                when (scrollMode) {
                    1 -> {
                        // Liquid Bubble
                        val distCenter = abs(cx - w * 0.5f) / (w * 0.5f)
                        val bubble = sin(absRel * Math.PI).toFloat() * waterStrength
                        trScale = (1f - absRel * 0.28f * waterStrength + (1f - distCenter) * 0.14f * bubble).coerceIn(0.45f, 1.24f)
                        cy += sin(rel * 4.0f + col * 0.8f + row * 0.5f) * 26f * density * bubble
                        trAlpha = (1f - absRel * 0.55f).coerceIn(0f, 1f)
                    }
                    2 -> {
                        // Hydro Wave
                        val wave = sin((rel * 3.14f) + col * 0.62f + row * 0.35f)
                        cy += wave * 34f * density * absRel * waterStrength
                        trScale = (1f - absRel * 0.18f * waterStrength).coerceIn(0.58f, 1.15f)
                        trRot = wave * 7f * absRel * waterStrength
                        trAlpha = (1f - absRel * 0.45f).coerceIn(0f, 1f)
                    }
                    3 -> {
                        // Water Lens (magnifies smoothly at center!)
                        val normX = ((cx - w * 0.5f) / (w * 0.52f)).coerceIn(-1.5f, 1.5f)
                        val bulge = exp(-normX * normX * 2.2f) * sin(absRel * Math.PI).toFloat() * waterStrength
                        trScale = (0.86f + bulge * 0.36f).coerceIn(0.60f, 1.28f)
                        cx += normX * bulge * 18f * density
                        trAlpha = (1f - absRel * 0.38f).coerceIn(0f, 1f)
                    }
                    else -> {
                        // Water Drop Ripple (default signature effect!)
                        val normX = (cx - w * 0.5f) / (w * 0.5f)
                        val normY = (cy - h * 0.5f) / (h * 0.5f)
                        val radDist = sqrt(normX * normX + normY * normY)
                        val dropWave = sin((radDist * 3.4f - absRel * 5.2f)) * absRel * waterStrength
                        trScale = (1f - absRel * 0.22f * waterStrength + dropWave * 0.10f).coerceIn(0.50f, 1.20f)
                        cy += (normY * 22f * density * absRel + dropWave * 14f * density) * waterStrength
                        trAlpha = (1f - absRel * 0.50f).coerceIn(0f, 1f)
                    }
                }
            }

            // Record hit-box for visible current page
            if (absRel < 0.35f) {
                val hRect = RectF(cx - cellW * 0.46f, cy - iconSize * 0.62f, cx + cellW * 0.46f, cy + iconSize * 0.72f)
                visibleHits.add(IconHit(entry, hRect, false))
            }

            drawAnimatedGlassIcon(
                canvas, entry, cx + parX, cy + parY, iconSize,
                timeSec, nowMs, i + pageIndex * 17, trScale, trAlpha, trRot, prefs.showLabels
            )
        }
    }

    private fun drawLiquidGlassDock(
        canvas: Canvas,
        w: Float,
        dockTop: Float,
        dockBottom: Float,
        assets: WallpaperAssets,
        timeSec: Float,
        nowMs: Long,
        parX: Float,
        parY: Float
    ) {
        val hMargin = 18 * density
        dockRect.set(hMargin, dockTop, w - hMargin, dockBottom)
        val radius = dockRect.height() * 0.44f

        // Real frosted blurred wallpaper peek INSIDE the transparent dock pill!
        canvas.save()
        path.reset()
        path.addRoundRect(dockRect, radius, radius, Path.Direction.CW)
        canvas.clipPath(path)
        val blurRect = DepthWallpaperManager.computeCoverRect(assets.frostedBlur.width, assets.frostedBlur.height, w, height.toFloat(), 1.08f, 0f, 0f)
        bmpPaint.alpha = (180 + prefs.glassPanelAlphaPct * 1.4f).toInt().coerceIn(130, 235)
        canvas.drawBitmap(assets.frostedBlur, null, blurRect, bmpPaint)
        bmpPaint.alpha = 255
        canvas.restore()

        val fillAlpha = (prefs.glassPanelAlphaPct * 2.1f).toInt().coerceIn(16, 120)
        drawGlassPill(canvas, dockRect, radius, fillAlpha, 148)

        // Draw borderless floating liquid glass icons inside the dock (NO card behind each icon!)
        val count = dockApps.size
        val slotW = dockRect.width() / count
        val iconSize = (dockRect.height() * 0.74f * (prefs.iconSizePct / 100f)).coerceIn(44 * density, 68 * density)
        for (i in 0 until count) {
            val entry = dockApps[i]
            val cx = dockRect.left + slotW * i + slotW * 0.5f
            val cy = dockRect.centerY()
            val hRect = RectF(cx - slotW * 0.45f, dockRect.top, cx + slotW * 0.45f, dockRect.bottom)
            visibleHits.add(IconHit(entry, hRect, true))
            drawAnimatedGlassIcon(canvas, entry, cx + parX * 0.6f, cy + parY * 0.5f, iconSize, timeSec, nowMs, 90 + i, 1f, 1f, 0f, false)
        }
    }

    private fun drawAnimatedGlassIcon(
        canvas: Canvas,
        entry: AppEntry,
        cx: Float,
        cy: Float,
        iconSize: Float,
        timeSec: Float,
        nowMs: Long,
        seedIndex: Int,
        trScale: Float,
        trAlpha: Float,
        trRot: Float,
        drawLabel: Boolean
    ) {
        if (trAlpha <= 0.02f) return
        val phase = seedIndex * 0.78f

        // Per-icon living ambient animation (ZERO background behind icon!)
        var bobY = 0f
        var bobScale = 1f
        var animRot = 0f
        when (prefs.iconAnimMode) {
            1 -> {
                // Subtle Float
                bobY = sin(timeSec * 1.4f + phase) * 2.6f * density
                bobScale = 1f + sin(timeSec * 1.1f + phase * 1.3f) * 0.018f
            }
            2 -> {
                // Liquid Alive (signature breathing + gentle sway!)
                bobY = sin(timeSec * 2.0f + phase) * 4.2f * density
                bobScale = 1f + sin(timeSec * 1.6f + phase * 1.4f) * 0.032f
                animRot = sin(timeSec * 1.2f + phase * 0.9f) * 2.0f
            }
            3 -> {
                // Wave Dance
                bobY = sin(timeSec * 2.5f + phase) * 6.0f * density
                bobScale = 1f + sin(timeSec * 2.2f + phase) * 0.048f
                animRot = sin(timeSec * 1.8f + phase) * 3.8f
            }
        }

        // Jelly spring squash-and-stretch on press/release!
        var pressScaleX = 1f
        var pressScaleY = 1f
        if (pressedKey == entry.key) {
            val pt = ((nowMs - pressStartMs) / 140f).coerceIn(0f, 1f)
            pressScaleX = 1f + 0.06f * pt
            pressScaleY = 1f - 0.10f * pt
        } else if (lastReleaseKey == entry.key) {
            val rt = (nowMs - lastReleaseMs) / 520f
            if (rt < 1f) {
                val spring = sin(rt * Math.PI * 3.0).toFloat() * exp(-rt * 4.2f)
                pressScaleX = 1f + spring * 0.18f
                pressScaleY = 1f - spring * 0.14f
            }
        }

        val fx = cx
        val fy = cy + bobY
        val scX = trScale * bobScale * pressScaleX
        val scY = trScale * bobScale * pressScaleY
        val half = iconSize * 0.5f

        val bmp = iconBitmaps[entry.key]
        canvas.save()
        canvas.translate(fx, fy)
        canvas.rotate(trRot + animRot)
        canvas.scale(scX, scY)

        if (bmp != null) {
            // Soft floating glass drop shadow strictly shaped by the translucent glyph itself!
            tempRect.set(-half + 1.5f * density, -half + 5.5f * density, half + 1.5f * density, half + 5.5f * density)
            bmpPaint.alpha = (trAlpha * 68f).toInt().coerceIn(0, 80)
            bmpPaint.colorFilter = PorterDuffColorFilter(Color.argb(140, 0, 12, 32), PorterDuff.Mode.SRC_IN)
            canvas.drawBitmap(bmp, null, tempRect, bmpPaint)
            bmpPaint.colorFilter = null

            // Main PURE BORDERLESS translucent liquid glass icon (zero card/box!)
            tempRect.set(-half, -half, half, half)
            bmpPaint.alpha = (trAlpha * 255f).toInt().coerceIn(0, 255)
            canvas.drawBitmap(bmp, null, tempRect, bmpPaint)

            // Moving diagonal specular shimmer glint across glass icon surface!
            if (prefs.iconShimmer) {
                val sweepPos = ((timeSec * 0.36f + seedIndex * 0.19f) % 3.8f) - 1.2f
                if (sweepPos in -0.8f..1.0f) {
                    val sx = sweepPos * iconSize
                    paint.reset()
                    paint.isAntiAlias = true
                    paint.shader = LinearGradient(
                        sx - 12 * density, -half, sx + 12 * density, half,
                        intArrayOf(Color.TRANSPARENT, Color.argb((trAlpha * 95f).toInt(), 255, 255, 255), Color.TRANSPARENT),
                        null, Shader.TileMode.CLAMP
                    )
                    // Draw subtle soft glint streak clipped neatly inside icon bounds via oval/circle mask feel
                    val saveC = canvas.saveLayer(tempRect, null)
                    canvas.drawBitmap(bmp, null, tempRect, null)
                    paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
                    canvas.drawRect(tempRect, paint)
                    paint.xfermode = null
                    canvas.restoreToCount(saveC)
                }
            }
        } else {
            // Ultra-minimal translucent droplet placeholder while icon finishes generating (<20ms)
            paint.reset()
            paint.isAntiAlias = true
            paint.style = Paint.Style.FILL
            paint.color = Color.argb((trAlpha * 70f).toInt(), 180, 235, 255)
            canvas.drawCircle(0f, 0f, half * 0.72f, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1.6f * density
            paint.color = Color.argb((trAlpha * 165f).toInt(), 255, 255, 255)
            canvas.drawCircle(0f, 0f, half * 0.72f, paint)
        }
        canvas.restore()

        // Crisp floating app label below icon
        if (drawLabel) {
            val maxChars = if (prefs.gridColumns >= 5) 9 else 12
            val txt = if (entry.label.length > maxChars) entry.label.take(maxChars - 1) + "…" else entry.label
            labelPaint.textSize = (if (prefs.gridColumns >= 5) 10.5f else 11.8f) * scaledDensity
            labelPaint.color = Color.argb((trAlpha * 242f).toInt(), 246, 251, 255)
            if (prefs.labelShadow) {
                labelPaint.setShadowLayer(5f * density, 0f, 1.5f * density, Color.argb((trAlpha * 180f).toInt(), 0, 8, 24))
            } else {
                labelPaint.clearShadowLayer()
            }
            canvas.drawText(txt, fx, cy + half + 15.5f * density, labelPaint)
        }
    }

    private fun drawWaterDropPageDots(canvas: Canvas, cx: Float, cy: Float, accent: Int) {
        val count = pages.size
        val spacing = 14f * density
        val totalW = (count - 1) * spacing
        val startX = cx - totalW * 0.5f
        paint.reset()
        paint.isAntiAlias = true
        for (i in 0 until count) {
            val active = (1f - abs(scrollPos - i)).coerceIn(0f, 1f)
            val wPill = (6f + active * 16f) * density
            val hPill = 6f * density
            val px = startX + i * spacing
            tempRect.set(px - wPill * 0.5f, cy - hPill * 0.5f, px + wPill * 0.5f, cy + hPill * 0.5f)
            paint.style = Paint.Style.FILL
            paint.color = if (active > 0.25f) {
                Color.argb((120 + active * 135f).toInt(), 245, 252, 255)
            } else {
                Color.argb(92, 220, 238, 255)
            }
            canvas.drawRoundRect(tempRect, hPill, hPill, paint)
            if (active > 0.3f) {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 1.2f * density
                paint.color = Color.argb((active * 190f).toInt(), Color.red(accent), Color.green(accent), Color.blue(accent))
                canvas.drawRoundRect(tempRect, hPill, hPill, paint)
            }
        }
    }

    private fun drawGlassPill(canvas: Canvas, rect: RectF, radius: Float, fillAlpha: Int, borderAlpha: Int) {
        paint.reset()
        paint.isAntiAlias = true
        paint.style = Paint.Style.FILL
        paint.shader = LinearGradient(
            rect.left, rect.top, rect.right, rect.bottom,
            intArrayOf(
                Color.argb((fillAlpha * 1.25f).toInt().coerceIn(0, 170), 255, 255, 255),
                Color.argb((fillAlpha * 0.58f).toInt().coerceIn(0, 120), 220, 240, 255),
                Color.argb((fillAlpha * 0.90f).toInt().coerceIn(0, 150), 195, 232, 255)
            ), null, Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(rect, radius, radius, paint)
        paint.shader = null

        // Crisp bevel highlight rim
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.5f * density
        paint.shader = LinearGradient(
            rect.left, rect.top, rect.right, rect.bottom,
            intArrayOf(
                Color.argb((borderAlpha * 1.15f).toInt().coerceIn(0, 235), 255, 255, 255),
                Color.argb((borderAlpha * 0.25f).toInt().coerceIn(0, 100), 220, 240, 255),
                Color.argb((borderAlpha * 0.72f).toInt().coerceIn(0, 190), 145, 232, 255)
            ), null, Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(rect, radius, radius, paint)
        paint.shader = null
    }
}
