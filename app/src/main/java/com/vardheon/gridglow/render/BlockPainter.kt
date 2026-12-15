package com.vardheon.gridglow.render

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Renders glossy, bevelled, glowing "3D" blocks into cached bitmaps so the
 * per-frame cost is a single drawBitmap per block.
 */
class BlockPainter {
    private val cache = HashMap<Long, Bitmap>()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    /** Padding around the block in the bitmap, as a fraction of size, used for the glow. */
    val padFrac = 0.28f

    fun clear() { cache.values.forEach { it.recycle() }; cache.clear() }

    fun bitmap(color: Int, size: Int, glow: Boolean = true): Bitmap {
        val key = (color.toLong() shl 32) or (size.toLong() shl 1) or (if (glow) 1L else 0L)
        return cache.getOrPut(key) { render(color, size, glow) }
    }

    private fun render(color: Int, s: Int, glow: Boolean): Bitmap {
        val pad = (s * padFrac).roundToInt()
        val full = s + pad * 2
        val bmp = Bitmap.createBitmap(full, full, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val r = s * 0.2f
        val outer = RectF(pad.toFloat(), pad.toFloat(), (pad + s).toFloat(), (pad + s).toFloat())

        if (glow) {
            p.color = color
            p.alpha = 150
            p.maskFilter = BlurMaskFilter(s * 0.22f, BlurMaskFilter.Blur.NORMAL)
            c.drawRoundRect(RectF(outer).apply { inset(s * 0.06f, s * 0.06f) }, r, r, p)
            p.maskFilter = null
        }

        // Side faces (dark) give depth.
        p.shader = LinearGradient(outer.left, outer.top, outer.right, outer.bottom,
            shade(color, 0.85f), shade(color, 0.38f), Shader.TileMode.CLAMP)
        p.alpha = 255
        c.drawRoundRect(outer, r, r, p)

        // Raised face, offset up-left, lit from the top-left.
        val bevel = s * 0.11f
        val face = RectF(outer.left + bevel * 0.6f, outer.top + bevel * 0.5f, outer.right - bevel, outer.bottom - bevel * 1.1f)
        p.shader = LinearGradient(face.left, face.top, face.right, face.bottom,
            tint(color, 0.35f), shade(color, 0.92f), Shader.TileMode.CLAMP)
        c.drawRoundRect(face, r * 0.8f, r * 0.8f, p)

        // Inner radial bloom for a gem-like core.
        p.shader = RadialGradient(face.centerX(), face.centerY(), face.width() * 0.7f,
            intArrayOf(withAlpha(tint(color, 0.5f), 90), withAlpha(color, 0)), null, Shader.TileMode.CLAMP)
        c.drawRoundRect(face, r * 0.8f, r * 0.8f, p)

        // Glossy top highlight.
        val gloss = RectF(face.left + s * 0.06f, face.top + s * 0.05f, face.right - s * 0.06f, face.top + face.height() * 0.46f)
        p.shader = LinearGradient(0f, gloss.top, 0f, gloss.bottom,
            Color.argb(150, 255, 255, 255), Color.argb(0, 255, 255, 255), Shader.TileMode.CLAMP)
        c.drawRoundRect(gloss, r * 0.6f, r * 0.6f, p)

        // Specular spark.
        p.shader = RadialGradient(face.left + s * 0.24f, face.top + s * 0.2f, s * 0.12f,
            intArrayOf(Color.argb(230, 255, 255, 255), Color.argb(0, 255, 255, 255)), null, Shader.TileMode.CLAMP)
        c.drawCircle(face.left + s * 0.24f, face.top + s * 0.2f, s * 0.12f, p)

        // Crisp rim.
        p.shader = null
        p.style = Paint.Style.STROKE
        p.strokeWidth = max(1f, s * 0.025f)
        p.color = Color.argb(90, 255, 255, 255)
        c.drawRoundRect(face, r * 0.8f, r * 0.8f, p)
        p.color = Color.argb(110, 0, 0, 0)
        c.drawRoundRect(outer, r, r, p)
        return bmp
    }

    /** Draws a block whose top-left is at x,y with edge [s], scaled about its centre. */
    fun draw(canvas: Canvas, color: Int, x: Float, y: Float, s: Float, scale: Float = 1f, alpha: Int = 255, glow: Boolean = true) {
        val size = max(4, s.roundToInt())
        val bmp = bitmap(color, size, glow)
        val pad = size * padFrac * scale * (s / size)
        val cx = x + s / 2f; val cy = y + s / 2f
        val half = s * scale / 2f
        paint.alpha = alpha
        dst.set(cx - half - pad, cy - half - pad, cx + half + pad, cy + half + pad)
        canvas.drawBitmap(bmp, null, dst, paint)
    }

    private val dst = RectF()

    companion object {
        fun shade(c: Int, f: Float) = Color.argb(Color.alpha(c), (Color.red(c) * f).toInt(), (Color.green(c) * f).toInt(), (Color.blue(c) * f).toInt())
        fun tint(c: Int, f: Float) = Color.argb(Color.alpha(c),
            (Color.red(c) + (255 - Color.red(c)) * f).toInt(),
            (Color.green(c) + (255 - Color.green(c)) * f).toInt(),
            (Color.blue(c) + (255 - Color.blue(c)) * f).toInt())
        fun withAlpha(c: Int, a: Int) = (c and 0x00FFFFFF) or (a.coerceIn(0, 255) shl 24)
        const val GRAY = 0xFF5B5F78.toInt()
    }
}
