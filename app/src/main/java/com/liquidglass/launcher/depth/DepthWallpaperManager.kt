package com.liquidglass.launcher.depth

import android.content.Context
import android.graphics.*
import android.net.Uri
import com.liquidglass.launcher.R
import com.liquidglass.launcher.settings.LauncherPrefs
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min

data class WallpaperAssets(
    val background: Bitmap,
    val foregroundCutout: Bitmap?,
    val frostedBlur: Bitmap,
    val clockAnchorYFrac: Float, // Ideal vertical center of depth clock relative to screen height
    val accentColor: Int
)

/**
 * Manages the 5 built-in Liquid Glass depth wallpapers + foreground occlusion cutouts
 * AND supports importing any custom photo from the user's gallery safely.
 */
object DepthWallpaperManager {

    data class WallpaperMeta(
        val index: Int,
        val title: String,
        val subtitle: String,
        val bgRes: Int,
        val fgRes: Int,
        val clockAnchorY: Float,
        val accentColor: Int
    )

    val PRESETS = listOf(
        WallpaperMeta(0, "Liquid Sphere", "Crystal ocean glass sphere", R.drawable.wall_liquid_ocean, R.drawable.wall_liquid_ocean_fg, 0.30f, 0xFF5CE7FF.toInt()),
        WallpaperMeta(1, "Aurora Peaks", "Glassy alpine twilight peaks", R.drawable.wall_aurora_peaks, R.drawable.wall_aurora_peaks_fg, 0.25f, 0xFF7AF5D2.toInt()),
        WallpaperMeta(2, "Sunset Dunes", "Frosted amber crystal waves", R.drawable.wall_sunset_crystal, R.drawable.wall_sunset_crystal_fg, 0.26f, 0xFFFFB27D.toInt()),
        WallpaperMeta(3, "Emerald Drop", "Macro floating water droplets", R.drawable.wall_emerald_drop, R.drawable.wall_emerald_drop_fg, 0.26f, 0xFF42F5BD.toInt()),
        WallpaperMeta(4, "Prism Lotus", "Iridescent crystal glass bloom", R.drawable.wall_prism_bloom, R.drawable.wall_prism_bloom_fg, 0.26f, 0xFFC59BFF.toInt())
    )

    @Volatile
    private var cachedKey: String? = null
    @Volatile
    private var cachedAssets: WallpaperAssets? = null

    fun invalidate() {
        cachedKey = null
        cachedAssets = null
    }

    fun load(context: Context, prefs: LauncherPrefs): WallpaperAssets {
        val idx = prefs.wallpaperIndex
        val customPath = prefs.customWallpaperPath ?: ""
        val key = "$idx|$customPath"
        cachedAssets?.let { if (cachedKey == key) return it }

        val res = context.resources
        val assets = if (idx == 5 && customPath.isNotEmpty() && File(customPath).exists()) {
            val bg = decodeScaled(customPath, 1080, 1920) ?: decodeRes(res, PRESETS[1].bgRes)
            WallpaperAssets(bg, null, makeFastBlur(bg, 48, 84), 0.25f, 0xFF74DCFF.toInt())
        } else {
            val meta = PRESETS.getOrElse(idx) { PRESETS[1] }
            val bg = decodeRes(res, meta.bgRes)
            val fg = try { BitmapFactory.decodeResource(res, meta.fgRes) } catch (_: Throwable) { null }
            WallpaperAssets(bg, fg, makeFastBlur(bg, 48, 84), meta.clockAnchorY, meta.accentColor)
        }

        cachedKey = key
        cachedAssets = assets
        return assets
    }

    fun saveCustomWallpaper(context: Context, uri: Uri, prefs: LauncherPrefs): Boolean {
        return try {
            val outFile = File(context.filesDir, "custom_depth_wall.jpg")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(outFile).use { output ->
                    input.copyTo(output)
                }
            } ?: return false
            prefs.customWallpaperPath = outFile.absolutePath
            prefs.wallpaperIndex = 5
            prefs.bumpSettingsVersion()
            invalidate()
            true
        } catch (_: Throwable) {
            false
        }
    }

    private fun decodeRes(res: android.content.res.Resources, resId: Int): Bitmap {
        val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
        return BitmapFactory.decodeResource(res, resId, opts)
    }

    private fun decodeScaled(path: String, reqW: Int, reqH: Int): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= reqW && bounds.outHeight / (sample * 2) >= reqH) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeFile(path, opts)
        } catch (_: Throwable) { null }
    }

    /** Ultra-fast cross-API frosted blur (works identically on Android 7 through 16!). */
    private fun makeFastBlur(src: Bitmap, tw: Int, th: Int): Bitmap {
        val tiny = Bitmap.createScaledBitmap(src, tw, th, true)
        val w = tiny.width; val h = tiny.height
        val px = IntArray(w * h)
        tiny.getPixels(px, 0, w, 0, 0, w, h)
        val tmp = IntArray(w * h)
        // 3 passes of box blur ≈ smooth Gaussian blur
        repeat(3) {
            // Horizontal
            for (y in 0 until h) {
                val row = y * w
                for (x in 0 until w) {
                    var r = 0; var g = 0; var b = 0; var cnt = 0
                    for (dx in -2..2) {
                        val xx = (x + dx).coerceIn(0, w - 1)
                        val c = px[row + xx]
                        r += (c ushr 16) and 0xFF; g += (c ushr 8) and 0xFF; b += c and 0xFF; cnt++
                    }
                    tmp[row + x] = (0xFF shl 24) or ((r / cnt) shl 16) or ((g / cnt) shl 8) or (b / cnt)
                }
            }
            // Vertical
            for (y in 0 until h) {
                for (x in 0 until w) {
                    var r = 0; var g = 0; var b = 0; var cnt = 0
                    for (dy in -2..2) {
                        val yy = (y + dy).coerceIn(0, h - 1)
                        val c = tmp[yy * w + x]
                        r += (c ushr 16) and 0xFF; g += (c ushr 8) and 0xFF; b += c and 0xFF; cnt++
                    }
                    px[y * w + x] = (0xFF shl 24) or ((r / cnt) shl 16) or ((g / cnt) shl 8) or (b / cnt)
                }
            }
        }
        tiny.setPixels(px, 0, w, 0, 0, w, h)
        return tiny
    }

    /** Computes center-crop matrix mapping a bitmap to fill viewport (with extra margin for parallax!). */
    fun computeCoverRect(bmpW: Int, bmpH: Int, viewW: Float, viewH: Float, extraScale: Float, offX: Float, offY: Float): RectF {
        val sr = bmpW.toFloat() / max(1, bmpH)
        val vr = viewW / max(1f, viewH)
        var dw: Float; var dh: Float
        if (sr > vr) {
            dh = viewH * extraScale
            dw = dh * sr
        } else {
            dw = viewW * extraScale
            dh = dw / sr
        }
        val left = (viewW - dw) * 0.5f + offX
        val top = (viewH - dh) * 0.5f + offY
        return RectF(left, top, left + dw, top + dh)
    }
}
