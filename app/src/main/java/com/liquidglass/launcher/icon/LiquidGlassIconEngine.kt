package com.liquidglass.launcher.icon

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.*
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.LruCache
import com.liquidglass.launcher.model.AppEntry
import com.liquidglass.launcher.settings.LauncherPrefs
import java.io.File
import java.io.FileOutputStream
import java.util.ArrayDeque
import java.util.concurrent.Executors
import kotlin.math.*

/**
 * Universal Borderless Liquid Glass Icon Engine.
 * Transforms EVERY app on Android (system apps, WhatsApp, Facebook, games, music players, etc.)
 * into a floating translucent colored acrylic/glass glyph with ZERO background box!
 *
 * Pipeline:
 * 1) Curated high-craft 256x256 translucent overlapping glass icons for popular apps
 *    (Photos uses the user's exact reference flower icon!)
 * 2) For ALL other apps: AdaptiveIconDrawable foreground extraction (never draws background!)
 *    + smart 4-corner flood-fill background stripping for legacy opaque square icons
 *    + fast distance-field inner bevel + normal lighting + translucent tinted body +
 *    3D thickness extrusion + diagonal glossy acrylic sheen + crisp colored glass rim!
 */
class LiquidGlassIconEngine(
    private val context: Context,
    private val prefs: LauncherPrefs
) {
    private val pm: PackageManager = context.packageManager
    private val cacheSizeKb = (Runtime.getRuntime().maxMemory() / 1024L / 8L).toInt().coerceIn(8192, 32768)
    private val memoryCache = object : LruCache<String, Bitmap>(cacheSizeKb) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }
    private val executor = Executors.newFixedThreadPool(
        Runtime.getRuntime().availableProcessors().coerceIn(2, 4)
    )
    private val diskCacheDir = File(context.cacheDir, "glass_icons").apply { mkdirs() }
    private val ICON_PX = 180

    private fun cacheKey(entry: AppEntry): String {
        val ver = prefs.iconCacheVersion
        val curated = if (prefs.useCuratedIcons) 1 else 0
        val style = prefs.iconStyleMode
        val alpha = prefs.glassOpacityPct
        val vib = prefs.glassVibrancyPct
        val rim = prefs.glassRimPct
        return "${entry.key}_v${ver}_c${curated}_s${style}_a${alpha}_vb${vib}_r${rim}".hashCode().toString()
    }

    fun clearMemoryAndDisk() {
        memoryCache.evictAll()
        executor.execute {
            try {
                diskCacheDir.listFiles()?.forEach { it.delete() }
            } catch (_: Throwable) {}
        }
    }

    fun getCached(entry: AppEntry): Bitmap? = memoryCache.get(cacheKey(entry))

    fun loadIconAsync(entry: AppEntry, onLoaded: (Bitmap) -> Unit) {
        val key = cacheKey(entry)
        memoryCache.get(key)?.let {
            onLoaded(it)
            return
        }
        executor.execute {
            val bmp = loadOrGenerate(entry, key)
            memoryCache.put(key, bmp)
            onLoaded(bmp)
        }
    }

    private fun loadOrGenerate(entry: AppEntry, key: String): Bitmap {
        val file = File(diskCacheDir, "$key.png")
        if (file.exists() && file.length() > 200) {
            try {
                BitmapFactory.decodeFile(file.absolutePath)?.let { return it }
            } catch (_: Throwable) {}
        }

        val generated = try {
            val curatedRes = if (prefs.useCuratedIcons || entry.isLauncherAction) {
                CuratedGlassMatcher.matchDrawableRes(entry.packageName, entry.label, entry.actionType)
            } else null

            if (curatedRes != null) {
                val raw = BitmapFactory.decodeResource(context.resources, curatedRes)
                if (raw != null) refineCuratedIcon(raw) else createFallbackOrb(entry.label)
            } else {
                val rawDrawable = entry.componentName?.let {
                    try { pm.getActivityIcon(it) } catch (_: Throwable) {
                        try { pm.getApplicationIcon(entry.packageName) } catch (_: Throwable) { null }
                    }
                }
                if (rawDrawable != null) {
                    synthesizeUniversalGlassIcon(rawDrawable, entry.label)
                } else {
                    createFallbackOrb(entry.label)
                }
            }
        } catch (_: Throwable) {
            createFallbackOrb(entry.label)
        }

        try {
            FileOutputStream(file).use { out ->
                generated.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
        } catch (_: Throwable) {}

        return generated
    }

    /** Applies user transparency / vibrancy / prism tint cleanly to curated transparent glass PNGs. */
    private fun refineCuratedIcon(src: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(ICON_PX, ICON_PX, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        // Subtle global translucency modulation (keeps crisp rim pop)
        val alphaFactor = (0.58f + (prefs.glassOpacityPct / 100f) * 0.42f).coerceIn(0.45f, 1.0f)
        paint.alpha = (alphaFactor * 255f).toInt().coerceIn(110, 255)

        val sat = (prefs.glassVibrancyPct / 100f).coerceIn(0.55f, 1.75f)
        val cm = ColorMatrix().apply { setSaturation(sat) }
        if (prefs.iconStyleMode == 1) {
            // Frosted crystal sheen
            val frost = ColorMatrix(floatArrayOf(
                0.86f, 0f, 0f, 0f, 26f,
                0f, 0.90f, 0f, 0f, 32f,
                0f, 0f, 0.98f, 0f, 44f,
                0f, 0f, 0f, 1f, 0f
            ))
            cm.postConcat(frost)
        }
        paint.colorFilter = ColorMatrixColorFilter(cm)

        // Soft floating drop pad so animated shadow/rim never clips
        val pad = 8f
        val dst = RectF(pad, pad, ICON_PX - pad, ICON_PX - pad)
        val sr = src.width.toFloat() / max(1, src.height)
        if (sr > 1f) {
            val h = dst.width() / sr
            val cy = dst.centerY()
            dst.top = cy - h / 2f; dst.bottom = cy + h / 2f
        } else {
            val w = dst.height() * sr
            val cx = dst.centerX()
            dst.left = cx - w / 2f; dst.right = cx + w / 2f
        }
        c.drawBitmap(src, null, dst, paint)

        // Iridescent prism sweep overlay for mode 2 (strictly clipped to icon alpha!)
        if (prefs.iconStyleMode == 2) {
            val p2 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, ICON_PX.toFloat(), ICON_PX.toFloat(),
                    intArrayOf(0x42FF6BD6, 0x265CE7FF, 0x246BFFB8, 0x40FFD85C),
                    null, Shader.TileMode.CLAMP
                )
                xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
            }
            c.drawRect(0f, 0f, ICON_PX.toFloat(), ICON_PX.toFloat(), p2)
            p2.xfermode = null
        }

        return out
    }

    /**
     * Converts ANY Android app icon into a borderless floating translucent liquid-glass glyph:
     * ZERO background box, card, squircle, or outer frame!
     */
    private fun synthesizeUniversalGlassIcon(drawable: Drawable, label: String): Bitmap {
        val raw = extractPureForeground(drawable)
        val stripped = stripOuterSolidBackground(raw)
        if (stripped !== raw) raw.recycle()
        val cropped = cropAndCenter(stripped, ICON_PX, 18)
        if (cropped !== stripped) stripped.recycle()

        // Ensure we didn't end up with an almost-blank bitmap
        if (countOpaquePixels(cropped) < 80) {
            cropped.recycle()
            return createFallbackOrb(label)
        }

        return applyLiquidGlassShader(cropped)
    }

    /**
     * Extracts ONLY the foreground symbol from AdaptiveIconDrawable (eliminates the box completely!).
     * Falls back safely to monochrome or full drawable if foreground is empty.
     */
    private fun extractPureForeground(drawable: Drawable): Bitmap {
        val size = 192
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && drawable is AdaptiveIconDrawable) {
            val fg = drawable.foreground
            if (fg != null) {
                // Draw foreground expanded beyond AdaptiveIcon's 108dp safe zone so glyph fills cleanly!
                val inset = (-size * 0.22f).toInt()
                fg.setBounds(inset, inset, size - inset, size - inset)
                fg.draw(canvas)
                if (countOpaquePixels(bmp) > 220) {
                    return bmp
                }
            }
            // Try monochrome layer on Android 13+
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val mono = drawable.monochrome
                if (mono != null) {
                    bmp.eraseColor(Color.TRANSPARENT)
                    val inset = (-size * 0.20f).toInt()
                    mono.setBounds(inset, inset, size - inset, size - inset)
                    mono.draw(canvas)
                    if (countOpaquePixels(bmp) > 220) {
                        return bmp
                    }
                }
            }
        }

        // Legacy icon or fallback: draw directly
        bmp.eraseColor(Color.TRANSPARENT)
        drawable.setBounds(6, 6, size - 6, size - 6)
        drawable.draw(canvas)
        return bmp
    }

    /**
     * Smart 4-corner BFS flood-fill removes baked-in white / dark / solid square/circle backgrounds
     * so NO box remains beside the icon! Safety guard protects full-bleed artwork emblems.
     */
    private fun stripOuterSolidBackground(src: Bitmap): Bitmap {
        val w = src.width
        val h = src.height
        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)

        var totalOpaque = 0
        for (p in pixels) if ((p ushr 24) > 30) totalOpaque++
        if (totalOpaque == 0) return src

        // Sample border/inset corner candidates (some icons have transparent corners outside a rounded box)
        val seedPoints = mutableListOf<Pair<Int, Int>>()
        val offsets = intArrayOf(2, w / 8, w / 5)
        for (off in offsets) {
            seedPoints.add(off to off)
            seedPoints.add((w - 1 - off) to off)
            seedPoints.add(off to (h - 1 - off))
            seedPoints.add((w - 1 - off) to (h - 1 - off))
        }
        // Check if corners already mostly transparent with small bounding region (already a clean floating shape!)
        var borderOpaque = 0
        var borderTotal = 0
        for (x in 0 until w step 4) {
            borderTotal += 2
            if ((pixels[x] ushr 24) > 30) borderOpaque++
            if ((pixels[(h - 1) * w + x] ushr 24) > 30) borderOpaque++
        }
        val fillRatio = totalOpaque.toFloat() / (w * h)
        // If already a clean borderless shape (not a filled rounded box), leave it untouched!
        if (fillRatio < 0.44f && borderOpaque < borderTotal * 0.25f) {
            return src
        }

        // Pick dominant opaque corner color near outer box
        var seedR = -1; var seedG = -1; var seedB = -1
        for ((sx, sy) in seedPoints) {
            val c = pixels[sy * w + sx]
            if ((c ushr 24) > 200) {
                seedR = (c ushr 16) and 0xFF
                seedG = (c ushr 8) and 0xFF
                seedB = c and 0xFF
                break
            }
        }
        if (seedR < 0) return src

        // Determine if corner color looks like a neutral white/light/dark background plate
        val maxC = max(seedR, max(seedG, seedB))
        val minC = min(seedR, min(seedG, seedB))
        val sat = if (maxC == 0) 0f else (maxC - minC).toFloat() / maxC
        val tol = if (sat < 0.22f) 46f else 36f

        val visited = BooleanArray(w * h)
        val kill = BooleanArray(w * h)
        val q = ArrayDeque<Int>(w * 4)

        // Seed from all opaque pixels matching the detected background color around the perimeter & inset box edge
        fun trySeed(x: Int, y: Int) {
            if (x !in 0 until w || y !in 0 until h) return
            val idx = y * w + x
            if (visited[idx]) return
            val c = pixels[idx]
            val a = c ushr 24
            if (a < 20) {
                visited[idx] = true
                q.add(idx)
                return
            }
            val d = colorDist(c, seedR, seedG, seedB)
            if (d <= tol) {
                visited[idx] = true
                kill[idx] = true
                q.add(idx)
            }
        }

        for (x in 0 until w step 2) {
            trySeed(x, 0); trySeed(x, h - 1)
        }
        for (y in 0 until h step 2) {
            trySeed(0, y); trySeed(w - 1, y)
        }
        for ((sx, sy) in seedPoints) trySeed(sx, sy)

        var removed = 0
        val dx = intArrayOf(1, -1, 0, 0)
        val dy = intArrayOf(0, 0, 1, -1)
        while (!q.isEmpty()) {
            val idx = q.removeFirst()
            val x = idx % w
            val y = idx / w
            for (k in 0 until 4) {
                val nx = x + dx[k]
                val ny = y + dy[k]
                if (nx !in 0 until w || ny !in 0 until h) continue
                val ni = ny * w + nx
                if (visited[ni]) continue
                val c = pixels[ni]
                val a = c ushr 24
                if (a < 20) {
                    visited[ni] = true
                    q.add(ni)
                } else if (colorDist(c, seedR, seedG, seedB) <= tol) {
                    visited[ni] = true
                    kill[ni] = true
                    removed++
                    q.add(ni)
                }
            }
        }

        // Only apply removal if we cleanly carved out a background leaving a recognizable inner glyph!
        val remainRatio = (totalOpaque - removed).toFloat() / totalOpaque
        if (removed < totalOpaque * 0.08f || remainRatio < 0.09f) {
            return src
        }

        // Apply soft anti-aliased edge feathering on pixels adjacent to removed background
        val out = pixels.copyOf()
        for (y in 0 until h) {
            for (x in 0 until w) {
                val i = y * w + x
                if (kill[i]) {
                    out[i] = 0
                } else if ((out[i] ushr 24) > 20) {
                    var nearKill = false
                    for (k in 0 until 4) {
                        val nx = x + dx[k]; val ny = y + dy[k]
                        if (nx in 0 until w && ny in 0 until h && kill[ny * w + nx]) {
                            nearKill = true; break
                        }
                    }
                    if (nearKill) {
                        val d = colorDist(out[i], seedR, seedG, seedB)
                        if (d < tol * 1.4f) {
                            val na = ((out[i] ushr 24) * 0.52f).toInt()
                            out[i] = (na shl 24) or (out[i] and 0x00FFFFFF)
                        }
                    }
                }
            }
        }

        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun colorDist(c: Int, r2: Int, g2: Int, b2: Int): Float {
        val dr = ((c ushr 16) and 0xFF) - r2
        val dg = ((c ushr 8) and 0xFF) - g2
        val db = (c and 0xFF) - b2
        return sqrt((dr * dr + dg * dg + db * db).toFloat())
    }

    private fun cropAndCenter(src: Bitmap, size: Int, padding: Int): Bitmap {
        val w = src.width
        val h = src.height
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)
        var minX = w; var minY = h; var maxX = 0; var maxY = 0
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                if ((px[row + x] ushr 24) > 18) {
                    if (x < minX) minX = x
                    if (y < minY) minY = y
                    if (x > maxX) maxX = x
                    if (y > maxY) maxY = y
                }
            }
        }
        if (maxX <= minX || maxY <= minY) return Bitmap.createScaledBitmap(src, size, size, true)

        val cw = maxX - minX + 1
        val ch = maxY - minY + 1
        val cropped = Bitmap.createBitmap(src, minX, minY, cw, ch)
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val avail = (size - padding * 2).toFloat()
        val sc = min(avail / cw, avail / ch)
        val dw = cw * sc
        val dh = ch * sc
        val dst = RectF((size - dw) / 2f, (size - dh) / 2f, (size + dw) / 2f, (size + dh) / 2f)
        canvas.drawBitmap(cropped, null, dst, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        if (cropped !== src) cropped.recycle()
        return out
    }

    /**
     * Real-time Liquid Acrylic Glass Pixel Shader (pure Kotlin IntArray math):
     * - Distance-field bevel + smooth lighting normals
     * - Translucent colored glass interior (wallpaper peeks right through!)
     * - Thick colored edge refraction wall
     * - 3D offset acrylic slab thickness
     * - Crisp bright top-left specular bevel rim + bottom-right caustic glow
     * - Diagonal glossy curved reflection band strictly clipped to the glyph silhouette!
     */
    private fun applyLiquidGlassShader(src: Bitmap): Bitmap {
        val w = src.width
        val h = src.height
        val n = w * h
        val px = IntArray(n)
        src.getPixels(px, 0, w, 0, 0, w, h)

        // 1. Extract alpha + estimate dominant vibrant tint color
        val alpha = FloatArray(n)
        var sumR = 0f; var sumG = 0f; var sumB = 0f; var sumW = 0f
        val hsv = FloatArray(3)
        for (i in 0 until n) {
            val a = (px[i] ushr 24) / 255f
            alpha[i] = a
            if (a > 0.3f) {
                Color.colorToHSV(px[i], hsv)
                val wt = a * (0.25f + hsv[1] * 1.6f)
                sumR += ((px[i] ushr 16) and 0xFF) * wt
                sumG += ((px[i] ushr 8) and 0xFF) * wt
                sumB += (px[i] and 0xFF) * wt
                sumW += wt
            }
        }
        val domR = if (sumW > 0f) (sumR / sumW).coerceIn(0f, 255f) else 92f
        val domG = if (sumW > 0f) (sumG / sumW).coerceIn(0f, 255f) else 210f
        val domB = if (sumW > 0f) (sumB / sumW).coerceIn(0f, 255f) else 255f

        // 2. Fast two-pass inner distance transform (gives exact glass bevel wall depth!)
        val maxD = 18f
        val dist = FloatArray(n)
        for (i in 0 until n) dist[i] = if (alpha[i] > 0.28f) maxD else 0f
        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val i = row + x
                if (dist[i] > 0f) {
                    var m = dist[i]
                    val d1 = dist[i - 1] + 1f; if (d1 < m) m = d1
                    val d2 = dist[i - w] + 1f; if (d2 < m) m = d2
                    val d3 = dist[i - w - 1] + 1.4f; if (d3 < m) m = d3
                    val d4 = dist[i - w + 1] + 1.4f; if (d4 < m) m = d4
                    dist[i] = m
                }
            }
        }
        for (y in h - 2 downTo 1) {
            val row = y * w
            for (x in w - 2 downTo 1) {
                val i = row + x
                if (dist[i] > 0f) {
                    var m = dist[i]
                    val d1 = dist[i + 1] + 1f; if (d1 < m) m = d1
                    val d2 = dist[i + w] + 1f; if (d2 < m) m = d2
                    val d3 = dist[i + w + 1] + 1.4f; if (d3 < m) m = d3
                    val d4 = dist[i + w - 1] + 1.4f; if (d4 < m) m = d4
                    dist[i] = m
                }
            }
        }

        val glassAlpha = (0.46f + (prefs.glassOpacityPct / 100f) * 0.44f).coerceIn(0.38f, 0.94f)
        val vib = (prefs.glassVibrancyPct / 100f).coerceIn(0.6f, 1.75f)
        val rimStrength = (prefs.glassRimPct / 100f).coerceIn(0f, 1.5f)
        val styleMode = prefs.iconStyleMode

        val out = IntArray(n)
        val thicknessOffX = 3
        val thicknessOffY = 4

        // 3. First draw subtle 3D translucent acrylic thickness extrusion shifted down-right
        for (y in 0 until h) {
            val sy = y - thicknessOffY
            if (sy < 0) continue
            for (x in 0 until w) {
                val sx = x - thicknessOffX
                if (sx < 0) continue
                val sa = alpha[sy * w + sx]
                if (sa > 0.12f) {
                    val c = px[sy * w + sx]
                    val er = (((c ushr 16) and 0xFF) * 0.42f + domR * 0.18f).toInt().coerceIn(0, 255)
                    val eg = (((c ushr 8) and 0xFF) * 0.42f + domG * 0.18f).toInt().coerceIn(0, 255)
                    val eb = ((c and 0xFF) * 0.42f + domB * 0.18f).toInt().coerceIn(0, 255)
                    val ea = (sa * 0.46f * 255f).toInt().coerceIn(0, 140)
                    out[y * w + x] = (ea shl 24) or (er shl 16) or (eg shl 8) or eb
                }
            }
        }

        // 4. Composite main translucent liquid glass glyph over thickness slab
        val cx = w * 0.5f
        val cy = h * 0.5f
        for (y in 1 until h - 1) {
            val row = y * w
            val vFrac = y.toFloat() / h
            for (x in 1 until w - 1) {
                val i = row + x
                val a = alpha[i]
                if (a < 0.03f) continue

                val orig = px[i]
                var r = ((orig ushr 16) and 0xFF).toFloat()
                var g = ((orig ushr 8) and 0xFF).toFloat()
                var b = (orig and 0xFF).toFloat()

                // Boost color saturation so glass looks vibrant & juicy like the Photos flower!
                val lum = 0.299f * r + 0.587f * g + 0.114f * b
                r = (lum + (r - lum) * vib).coerceIn(0f, 255f)
                g = (lum + (g - lum) * vib).coerceIn(0f, 255f)
                b = (lum + (b - lum) * vib).coerceIn(0f, 255f)

                // If neutral gray/dark, lend it a luminous crystal blue-white glass tint
                if (lum < 38f) {
                    r = r * 0.5f + 98f * 0.5f
                    g = g * 0.5f + 132f * 0.5f
                    b = b * 0.5f + 205f * 0.5f
                }

                // Style variations
                if (styleMode == 1) {
                    // Frosted pearl crystal
                    r = r * 0.72f + 225f * 0.28f
                    g = g * 0.72f + 240f * 0.28f
                    b = b * 0.72f + 255f * 0.28f
                } else if (styleMode == 2) {
                    // Iridescent rainbow refraction across icon diagonal
                    val phase = (x + y) / (w * 1.4f) * Math.PI.toFloat() * 2f
                    val irR = (sin(phase) * 0.5f + 0.5f) * 255f
                    val irG = (sin(phase + 2.1f) * 0.5f + 0.5f) * 255f
                    val irB = (sin(phase + 4.2f) * 0.5f + 0.5f) * 255f
                    r = r * 0.68f + irR * 0.32f
                    g = g * 0.68f + irG * 0.32f
                    b = b * 0.68f + irB * 0.32f
                }

                // Top-to-bottom internal light transmission gradient
                val topLift = (1f - vFrac) * 0.16f - vFrac * 0.10f
                r = (r + topLift * 255f).coerceIn(0f, 255f)
                g = (g + topLift * 255f).coerceIn(0f, 255f)
                b = (b + topLift * 255f).coerceIn(0f, 255f)

                // Bevel distance & surface normal for crisp specular acrylic edge!
                val d = dist[i]
                val nx = (dist[i + 1] - dist[i - 1])
                val ny = (dist[i + w] - dist[i - w])
                val nLen = sqrt(nx * nx + ny * ny) + 0.0001f
                val unx = nx / nLen
                val uny = ny / nLen
                // Light from upper-left (-0.707, -0.707)
                val lit = (unx * 0.707f + uny * 0.707f)

                // Thick inner glass refraction wall darkening (2..8px inside edge)
                if (d in 1.2f..8.5f) {
                    val wall = (1f - abs(d - 4.2f) / 4.4f).coerceIn(0f, 1f) * 0.24f * rimStrength
                    r *= (1f - wall)
                    g *= (1f - wall)
                    b *= (1f - wall)
                }

                // Crisp white/tinted bevel specular rim on upper-left outer & inner edge
                if (d <= 4.5f) {
                    val rimMask = (1f - d / 4.5f).coerceIn(0f, 1f)
                    val specTop = rimMask * (0.36f + max(0f, lit) * 0.64f) * 0.86f * rimStrength
                    r = r + (255f - r) * specTop.coerceIn(0f, 0.92f)
                    g = g + (255f - g) * specTop.coerceIn(0f, 0.92f)
                    b = b + (255f - b) * specTop.coerceIn(0f, 0.92f)

                    // Lower-right caustic colored glow bounce
                    val botGlow = rimMask * max(0f, -lit) * 0.34f * rimStrength
                    r = (r + botGlow * 145f).coerceIn(0f, 255f)
                    g = (g + botGlow * 175f).coerceIn(0f, 255f)
                    b = (b + botGlow * 215f).coerceIn(0f, 255f)
                }

                // Diagonal glossy acrylic reflection band across upper face
                val diag = (x - cx) * 0.42f + (y - cy) * 0.91f
                if (diag < -10f && diag > -58f) {
                    val sheen = (1f - abs(diag + 34f) / 24f).coerceIn(0f, 1f) * 0.28f
                    r += (255f - r) * sheen
                    g += (255f - g) * sheen
                    b += (255f - b) * sheen
                }

                // Keep rim crisply solid, interior deliciously translucent!
                val edgeBoost = if (d < 3.6f) 0.22f * (1f - d / 3.6f) else 0f
                val outAf = (a * (glassAlpha + edgeBoost)).coerceIn(0f, 0.98f)

                // Alpha-over onto the 3D thickness extrusion underneath
                val dstP = out[i]
                val da = (dstP ushr 24) / 255f
                if (da < 0.01f) {
                    val ai = (outAf * 255f).toInt().coerceIn(0, 255)
                    out[i] = (ai shl 24) or (r.toInt() shl 16) or (g.toInt() shl 8) or b.toInt()
                } else {
                    val dr = ((dstP ushr 16) and 0xFF).toFloat()
                    val dg = ((dstP ushr 8) and 0xFF).toFloat()
                    val db = (dstP and 0xFF).toFloat()
                    val combA = outAf + da * (1f - outAf)
                    val cr = ((r * outAf + dr * da * (1f - outAf)) / combA).toInt().coerceIn(0, 255)
                    val cg = ((g * outAf + dg * da * (1f - outAf)) / combA).toInt().coerceIn(0, 255)
                    val cb = ((b * outAf + db * da * (1f - outAf)) / combA).toInt().coerceIn(0, 255)
                    val ca = (combA * 255f).toInt().coerceIn(0, 255)
                    out[i] = (ca shl 24) or (cr shl 16) or (cg shl 8) or cb
                }
            }
        }

        src.recycle()
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

    /** Creates a clean borderless translucent jewel monogram orb as a last-resort fallback. */
    private fun createFallbackOrb(label: String): Bitmap {
        val bmp = Bitmap.createBitmap(ICON_PX, ICON_PX, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val hue = abs(label.hashCode() % 360).toFloat()
        val c1 = Color.HSVToColor(195, floatArrayOf(hue, 0.72f, 1f))
        val c2 = Color.HSVToColor(215, floatArrayOf((hue + 48f) % 360f, 0.85f, 0.88f))
        p.shader = LinearGradient(24f, 24f, ICON_PX - 24f, ICON_PX - 24f, c1, c2, Shader.TileMode.CLAMP)
        c.drawCircle(ICON_PX / 2f, ICON_PX / 2f, ICON_PX * 0.38f, p)
        // Glossy rim
        p.shader = null
        p.style = Paint.Style.STROKE
        p.strokeWidth = 5f
        p.color = 0xCCFFFFFF.toInt()
        c.drawCircle(ICON_PX / 2f, ICON_PX / 2f, ICON_PX * 0.37f, p)
        // Initial letter
        p.style = Paint.Style.FILL
        p.color = Color.WHITE
        p.textSize = ICON_PX * 0.34f
        p.textAlign = Paint.Align.CENTER
        p.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        val letter = label.firstOrNull()?.uppercaseChar()?.toString() ?: "A"
        val fm = p.fontMetrics
        c.drawText(letter, ICON_PX / 2f, ICON_PX / 2f - (fm.ascent + fm.descent) / 2f, p)
        return bmp
    }

    private fun countOpaquePixels(bmp: Bitmap): Int {
        val w = bmp.width; val h = bmp.height
        val px = IntArray(w * h)
        bmp.getPixels(px, 0, w, 0, 0, w, h)
        var cnt = 0
        for (i in px.indices step 2) if ((px[i] ushr 24) > 26) cnt++
        return cnt * 2
    }
}
