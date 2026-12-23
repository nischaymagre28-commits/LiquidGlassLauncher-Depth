package com.liquidglass.launcher.shader

import android.graphics.*
import android.os.Build
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Water-drop ripple & liquid refraction effects:
 * - On Android 13+ (Pixel 10a & modern Realme UI): uses real GPU AGSL RuntimeShader refraction!
 * - On Android 7-12: gracefully renders smooth Canvas concentric water-drop rings + droplets!
 */
class WaterDropRippleController {
    data class Ripple(
        val x: Float,
        val y: Float,
        val startMs: Long,
        val maxRadius: Float,
        val strength: Float,
        val durationMs: Long = 950L
    )

    data class Droplet(
        var x: Float,
        var y: Float,
        var vx: Float,
        var vy: Float,
        val radius: Float,
        val birthMs: Long,
        val lifeMs: Long
    )

    private val ripples = ArrayList<Ripple>(8)
    private val droplets = ArrayList<Droplet>(24)

    fun hasActiveEffects(nowMs: Long): Boolean {
        ripples.removeAll { nowMs - it.startMs > it.durationMs }
        droplets.removeAll { nowMs - it.birthMs > it.lifeMs }
        return ripples.isNotEmpty() || droplets.isNotEmpty()
    }

    fun spawnRipple(x: Float, y: Float, maxRadius: Float, strength: Float, nowMs: Long, spawnDrops: Boolean = true) {
        if (strength <= 0.02f) return
        if (ripples.size >= 6) ripples.removeAt(0)
        ripples.add(Ripple(x, y, nowMs, maxRadius, strength.coerceIn(0.2f, 1.6f), (760L + (strength * 190f)).toLong()))
        if (spawnDrops) {
            val count = (4 + (strength * 3f).toInt()).coerceIn(3, 8)
            for (i in 0 until count) {
                if (droplets.size >= 24) droplets.removeAt(0)
                val ang = (Math.PI * 2.0 * i / count + (Math.random() - 0.5) * 0.6).toFloat()
                val spd = (1.6f + Math.random().toFloat() * 3.8f) * strength
                droplets.add(
                    Droplet(
                        x + cos(ang) * 10f,
                        y + sin(ang) * 10f,
                        cos(ang) * spd,
                        sin(ang) * spd - 0.8f,
                        2.6f + Math.random().toFloat() * 5.2f,
                        nowMs,
                        (520L + (Math.random() * 480.0).toLong())
                    )
                )
            }
        }
    }

    fun getPrimaryRipple(nowMs: Long): Ripple? {
        for (i in ripples.size - 1 downTo 0) {
            val r = ripples[i]
            if (nowMs - r.startMs <= r.durationMs) return r
        }
        return null
    }

    /** Draws luminous translucent concentric water-drop waves & glossy micro-droplets on Canvas. */
    fun drawOverlays(canvas: Canvas, nowMs: Long, paint: Paint) {
        // Ripples
        var i = 0
        while (i < ripples.size) {
            val r = ripples[i]
            val t = ((nowMs - r.startMs).toFloat() / r.durationMs).coerceIn(0f, 1f)
            if (t >= 1f) {
                ripples.removeAt(i)
                continue
            }
            val ease = 1f - (1f - t) * (1f - t) * (1f - t)
            val rad = r.maxRadius * (0.08f + ease * 0.92f)
            val alpha = ((1f - t) * (1f - t) * 185f * r.strength.coerceAtMost(1.3f)).toInt().coerceIn(0, 220)

            // Main outer liquid ring
            paint.reset()
            paint.isAntiAlias = true
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = (5.5f * (1f - t * 0.65f)).coerceAtLeast(1.2f)
            paint.color = Color.argb((alpha * 0.82f).toInt(), 210, 246, 255)
            canvas.drawCircle(r.x, r.y, rad, paint)

            // Inner refracted chromatic ring
            if (rad > 18f) {
                paint.strokeWidth = (2.6f * (1f - t * 0.5f)).coerceAtLeast(1.0f)
                paint.color = Color.argb((alpha * 0.55f).toInt(), 110, 226, 255)
                canvas.drawCircle(r.x, r.y, rad * 0.84f, paint)
            }
            // Third subtle trailing caustic ring
            if (t > 0.14f && rad > 36f) {
                paint.strokeWidth = 1.6f
                paint.color = Color.argb((alpha * 0.36f).toInt(), 205, 175, 255)
                canvas.drawCircle(r.x, r.y, rad * 0.66f, paint)
            }

            // Soft specular arc at upper-left crest of water ripple
            paint.strokeWidth = (6.5f * (1f - t * 0.5f)).coerceAtLeast(1.5f)
            paint.strokeCap = Paint.Cap.ROUND
            paint.color = Color.argb((alpha * 0.92f).toInt(), 255, 255, 255)
            val rect = RectF(r.x - rad, r.y - rad, r.x + rad, r.y + rad)
            canvas.drawArc(rect, 200f, 52f, false, paint)

            i++
        }

        // Floating glossy water droplets
        var j = 0
        while (j < droplets.size) {
            val d = droplets[j]
            val t = ((nowMs - d.birthMs).toFloat() / d.lifeMs).coerceIn(0f, 1f)
            if (t >= 1f) {
                droplets.removeAt(j)
                continue
            }
            d.x += d.vx
            d.y += d.vy
            d.vx *= 0.96f
            d.vy = d.vy * 0.96f + 0.14f // gentle water gravity

            val a = ((1f - t) * 205f).toInt().coerceIn(0, 220)
            val rr = d.radius * (1f - t * 0.35f)
            paint.reset()
            paint.isAntiAlias = true
            paint.style = Paint.Style.FILL
            paint.color = Color.argb((a * 0.42f).toInt(), 180, 238, 255)
            canvas.drawCircle(d.x, d.y, rr, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1.2f
            paint.color = Color.argb((a * 0.9f).toInt(), 255, 255, 255)
            canvas.drawCircle(d.x, d.y, rr, paint)
            // Specular sparkle dot inside droplet
            paint.style = Paint.Style.FILL
            paint.color = Color.argb(a, 255, 255, 255)
            canvas.drawCircle(d.x - rr * 0.32f, d.y - rr * 0.32f, rr * 0.28f, paint)
            j++
        }
    }

    /**
     * Real GPU AGSL RuntimeShader (Android 13+ / API 33+) that bends the wallpaper pixels
     * like real refracting water ripples! Safely returns null on older Android or low-power mode.
     */
    object AgslShaderFactory {
        private const val WATER_DROP_AGSL = """
            uniform shader content;
            uniform float2 resolution;
            uniform float2 center;
            uniform float progress;
            uniform float strength;
            half4 main(float2 fragCoord) {
                float2 delta = fragCoord - center;
                float dist = length(delta);
                float maxR = max(resolution.x, resolution.y) * 0.52;
                float waveR = maxR * (0.04 + progress * 0.96);
                float band = 56.0 + progress * 48.0;
                float x = (dist - waveR) / band;
                float env = exp(-x * x * 3.8) * (1.0 - progress);
                float ring = sin((dist - waveR) * 0.16) * env * 14.0 * strength;
                float2 dir = dist > 0.001 ? delta / dist : float2(0.0, 0.0);
                float2 uv = clamp(fragCoord + dir * ring, float2(0.0, 0.0), resolution - 1.0);
                half4 col = content.eval(uv);
                float caust = max(0.0, -sin((dist - waveR) * 0.16)) * env * 0.18 * strength;
                col.rgb += half3(caust * 0.65, caust * 0.92, caust * 1.15);
                return col;
            }
        """

        fun createRippleEffect(
            width: Float,
            height: Float,
            cx: Float,
            cy: Float,
            progress: Float,
            strength: Float
        ): RenderEffect? {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
            return try {
                val shader = RuntimeShader(WATER_DROP_AGSL)
                shader.setFloatUniform("resolution", width, height)
                shader.setFloatUniform("center", cx, cy)
                shader.setFloatUniform("progress", progress.coerceIn(0f, 1f))
                shader.setFloatUniform("strength", strength.coerceIn(0f, 1.6f))
                RenderEffect.createRuntimeShaderEffect(shader, "content")
            } catch (_: Throwable) {
                null
            }
        }
    }
}
