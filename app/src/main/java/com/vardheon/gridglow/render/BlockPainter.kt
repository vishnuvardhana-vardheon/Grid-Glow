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

    /** Block style: gloss, jelly, neon or crystal (unlockable cosmetics). */
    var style: String = "gloss"
        set(v) { if (field != v) { field = v; clear() } }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    /** Padding around the block in the bitmap, as a fraction of size, used for the glow. */
    val padFrac = 0.28f

    fun clear() { cache.values.forEach { it.recycle() }; cache.clear() }

    fun bitmap(color: Int, size: Int, glow: Boolean = true): Bitmap {
        // Cache is cleared whenever the style changes, so style is not part of the key.
        val key = (color.toLong() shl 32) or (size.toLong() shl 1) or (if (glow) 1L else 0L)
        return cache.getOrPut(key) { render(color, size, glow) }
    }

    private fun render(color: Int, s: Int, glow: Boolean): Bitmap = when (style) {
        "jelly" -> renderJelly(color, s, glow)
        "neon" -> renderNeon(color, s, glow)
        "crystal" -> renderCrystal(color, s, glow)
        else -> renderGloss(color, s, glow)
    }

    private fun canvasFor(s: Int): Triple<Bitmap, Canvas, Float> {
        val pad = (s * padFrac).roundToInt()
        val bmp = Bitmap.createBitmap(s + pad * 2, s + pad * 2, Bitmap.Config.ARGB_8888)
        return Triple(bmp, Canvas(bmp), pad.toFloat())
    }

    private fun glowUnder(c: Canvas, rect: RectF, color: Int, s: Int, r: Float, strength: Int = 150) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = color; p.alpha = strength
        p.maskFilter = BlurMaskFilter(s * 0.22f, BlurMaskFilter.Blur.NORMAL)
        c.drawRoundRect(RectF(rect).apply { inset(s * 0.06f, s * 0.06f) }, r, r, p)
    }

    /** Soft, bouncy, translucent-looking candy jelly. */
    private fun renderJelly(color: Int, s: Int, glow: Boolean): Bitmap {
        val (bmp, c, pad) = canvasFor(s)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val r = s * 0.34f
        val outer = RectF(pad, pad, pad + s, pad + s)
        if (glow) glowUnder(c, outer, color, s, r, 120)
        p.shader = RadialGradient(outer.centerX(), outer.top + s * 0.35f, s * 0.8f, intArrayOf(tint(color, 0.45f), color, shade(color, 0.6f)), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        c.drawRoundRect(outer, r, r, p)
        // Inner rim makes it look thick and squishy
        p.shader = null; p.style = Paint.Style.STROKE; p.strokeWidth = s * 0.07f
        p.color = withAlpha(shade(color, 0.55f), 150)
        c.drawRoundRect(RectF(outer).apply { inset(s * 0.04f, s * 0.04f) }, r * 0.9f, r * 0.9f, p)
        p.style = Paint.Style.FILL
        // Big bubble highlight + small dot
        p.color = Color.argb(170, 255, 255, 255)
        c.drawOval(RectF(outer.left + s * 0.16f, outer.top + s * 0.12f, outer.left + s * 0.62f, outer.top + s * 0.34f), p)
        p.color = Color.argb(200, 255, 255, 255)
        c.drawCircle(outer.right - s * 0.24f, outer.bottom - s * 0.26f, s * 0.06f, p)
        return bmp
    }

    /** Dark glass core with a bright neon tube outline. */
    private fun renderNeon(color: Int, s: Int, glow: Boolean): Bitmap {
        val (bmp, c, pad) = canvasFor(s)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val r = s * 0.2f
        val outer = RectF(pad, pad, pad + s, pad + s)
        if (glow) glowUnder(c, outer, color, s, r, 200)
        p.shader = LinearGradient(0f, outer.top, 0f, outer.bottom, withAlpha(shade(color, 0.35f), 235), withAlpha(shade(color, 0.12f), 245), Shader.TileMode.CLAMP)
        c.drawRoundRect(outer, r, r, p)
        p.shader = RadialGradient(outer.centerX(), outer.centerY(), s * 0.6f, intArrayOf(withAlpha(color, 90), withAlpha(color, 0)), null, Shader.TileMode.CLAMP)
        c.drawRoundRect(outer, r, r, p)
        p.shader = null; p.style = Paint.Style.STROKE
        val inner = RectF(outer).apply { inset(s * 0.08f, s * 0.08f) }
        p.strokeWidth = s * 0.12f; p.color = withAlpha(color, 110)
        p.maskFilter = BlurMaskFilter(s * 0.06f, BlurMaskFilter.Blur.NORMAL)
        c.drawRoundRect(inner, r * 0.8f, r * 0.8f, p)
        p.maskFilter = null
        p.strokeWidth = s * 0.055f; p.color = tint(color, 0.35f)
        c.drawRoundRect(inner, r * 0.8f, r * 0.8f, p)
        p.strokeWidth = s * 0.02f; p.color = Color.argb(220, 255, 255, 255)
        c.drawRoundRect(inner, r * 0.8f, r * 0.8f, p)
        return bmp
    }

    /** Faceted gemstone block. */
    private fun renderCrystal(color: Int, s: Int, glow: Boolean): Bitmap {
        val (bmp, c, pad) = canvasFor(s)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val r = s * 0.12f
        val o = RectF(pad, pad, pad + s, pad + s)
        if (glow) glowUnder(c, o, color, s, r, 140)
        c.save()
        val clip = android.graphics.Path().apply { addRoundRect(o, r, r, android.graphics.Path.Direction.CW) }
        c.clipPath(clip)
        val cx = o.centerX(); val cy = o.centerY(); val k = s * 0.22f
        val ix = RectF(cx - k, cy - k, cx + k, cy + k)
        fun facet(col: Int, vararg pts: Float) {
            val path = android.graphics.Path()
            path.moveTo(pts[0], pts[1]); var i = 2
            while (i < pts.size) { path.lineTo(pts[i], pts[i + 1]); i += 2 }
            path.close(); p.color = col; c.drawPath(path, p)
        }
        facet(tint(color, 0.35f), o.left, o.top, o.right, o.top, ix.right, ix.top, ix.left, ix.top)       // top
        facet(shade(color, 0.55f), o.left, o.bottom, o.right, o.bottom, ix.right, ix.bottom, ix.left, ix.bottom) // bottom
        facet(tint(color, 0.12f), o.left, o.top, ix.left, ix.top, ix.left, ix.bottom, o.left, o.bottom)   // left
        facet(shade(color, 0.75f), o.right, o.top, ix.right, ix.top, ix.right, ix.bottom, o.right, o.bottom) // right
        p.shader = LinearGradient(ix.left, ix.top, ix.right, ix.bottom, tint(color, 0.55f), color, Shader.TileMode.CLAMP)
        c.drawRect(ix, p); p.shader = null
        p.color = Color.argb(200, 255, 255, 255)
        c.drawCircle(ix.left + k * 0.45f, ix.top + k * 0.45f, s * 0.05f, p)
        c.restore()
        p.style = Paint.Style.STROKE; p.strokeWidth = max(1f, s * 0.025f); p.color = Color.argb(120, 255, 255, 255)
        c.drawRoundRect(o, r, r, p)
        return bmp
    }

    /** Draws a faceted diamond gem with a rotating sparkle, centred on cx, cy. */
    fun drawGem(canvas: Canvas, cx: Float, cy: Float, size: Float, time: Float, alpha: Int = 255) {
        val h = size * 0.5f; val w = size * 0.42f
        gemPaint.alpha = alpha
        gemPath.reset(); gemPath.moveTo(cx, cy - h); gemPath.lineTo(cx + w, cy - h * 0.25f); gemPath.lineTo(cx, cy + h); gemPath.lineTo(cx - w, cy - h * 0.25f); gemPath.close()
        gemPaint.style = Paint.Style.FILL
        gemPaint.shader = LinearGradient(cx - w, cy - h, cx + w, cy + h, intArrayOf(0xFFFFFFFF.toInt(), 0xFF8FF3FF.toInt(), 0xFF2B8CFF.toInt()), floatArrayOf(0f, 0.4f, 1f), Shader.TileMode.CLAMP)
        canvas.drawPath(gemPath, gemPaint)
        gemPaint.shader = null
        // Facet lines
        gemPaint.style = Paint.Style.STROKE; gemPaint.strokeWidth = size * 0.04f; gemPaint.color = Color.WHITE; gemPaint.alpha = alpha * 180 / 255
        canvas.drawLine(cx - w, cy - h * 0.25f, cx + w, cy - h * 0.25f, gemPaint)
        canvas.drawLine(cx, cy - h, cx, cy + h, gemPaint)
        gemPaint.color = 0xFF0B3C8C.toInt(); gemPaint.alpha = alpha * 200 / 255; gemPaint.strokeWidth = size * 0.05f
        canvas.drawPath(gemPath, gemPaint)
        // Rotating 4-point sparkle
        val tw = 0.5f + 0.5f * kotlin.math.sin(time * 5f + cx * 0.01f)
        gemPaint.style = Paint.Style.FILL; gemPaint.color = Color.WHITE; gemPaint.alpha = (alpha * tw).toInt()
        canvas.save(); canvas.rotate(time * 90f, cx + w * 0.55f, cy - h * 0.55f)
        val sx = cx + w * 0.55f; val sy = cy - h * 0.55f; val ss = size * 0.22f * tw
        gemPath.reset(); gemPath.moveTo(sx, sy - ss); gemPath.lineTo(sx + ss * 0.22f, sy); gemPath.lineTo(sx, sy + ss); gemPath.lineTo(sx - ss * 0.22f, sy); gemPath.close()
        canvas.drawPath(gemPath, gemPaint)
        gemPath.reset(); gemPath.moveTo(sx - ss, sy); gemPath.lineTo(sx, sy + ss * 0.22f); gemPath.lineTo(sx + ss, sy); gemPath.lineTo(sx, sy - ss * 0.22f); gemPath.close()
        canvas.drawPath(gemPath, gemPaint)
        canvas.restore()
    }

    private val gemPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val gemPath = android.graphics.Path()

    private fun renderGloss(color: Int, s: Int, glow: Boolean): Bitmap {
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

        // Glass reflection: a diagonal streak and coloured bounce light at the bottom.
        c.save()
        c.clipRect(face)
        p.shader = LinearGradient(face.left, face.top, face.right, face.bottom,
            intArrayOf(Color.argb(0, 255, 255, 255), Color.argb(70, 255, 255, 255), Color.argb(0, 255, 255, 255)),
            floatArrayOf(0.42f, 0.5f, 0.58f), Shader.TileMode.CLAMP)
        c.drawRect(face, p)
        c.restore()
        p.shader = LinearGradient(0f, face.bottom - face.height() * 0.32f, 0f, face.bottom,
            withAlpha(tint(color, 0.6f), 0), withAlpha(tint(color, 0.6f), 120), Shader.TileMode.CLAMP)
        c.drawRoundRect(face, r * 0.8f, r * 0.8f, p)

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
