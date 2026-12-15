package com.vardheon.gridglow.render

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

class Particle(
    var x: Float, var y: Float, var vx: Float, var vy: Float,
    var life: Float, val maxLife: Float, val size: Float, val color: Int,
    var rot: Float, val vrot: Float, val spark: Boolean,
)

class FloatText(val text: String, var x: Float, var y: Float, val color: Int, val big: Boolean, var t: Float = 0f, val dur: Float = 1.1f)

class Shockwave(val x: Float, val y: Float, val maxR: Float, val color: Int, var t: Float = 0f, val dur: Float = 0.55f)

/** Particle system plus floating text and shockwave rings. */
class Effects(private val density: Float) {
    val particles = ArrayList<Particle>(512)
    val texts = ArrayList<FloatText>()
    val waves = ArrayList<Shockwave>()

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }

    val active get() = particles.isNotEmpty() || texts.isNotEmpty() || waves.isNotEmpty()

    fun burst(x: Float, y: Float, color: Int, count: Int, speed: Float, cell: Float) {
        repeat(count) {
            val a = Random.nextFloat() * 2f * PI.toFloat()
            val v = speed * (0.35f + Random.nextFloat())
            val spark = Random.nextFloat() < 0.45f
            val life = 0.5f + Random.nextFloat() * 0.7f
            particles += Particle(
                x, y, cos(a) * v, sin(a) * v - speed * 0.4f, life, life,
                if (spark) cell * (0.06f + Random.nextFloat() * 0.06f) else cell * (0.12f + Random.nextFloat() * 0.16f),
                if (spark && Random.nextBoolean()) Color.WHITE else color,
                Random.nextFloat() * 360f, (Random.nextFloat() - 0.5f) * 720f, spark,
            )
        }
        if (particles.size > 900) particles.subList(0, particles.size - 900).clear()
    }

    fun text(s: String, x: Float, y: Float, color: Int, big: Boolean) { texts += FloatText(s, x, y, color, big, dur = if (big) 1.4f else 0.9f) }
    fun wave(x: Float, y: Float, r: Float, color: Int) { waves += Shockwave(x, y, r, color) }

    fun update(dt: Float) {
        val g = 1400f * density / 2.6f
        val it = particles.iterator()
        while (it.hasNext()) {
            val q = it.next()
            q.life -= dt
            if (q.life <= 0f) { it.remove(); continue }
            q.vy += g * dt * (if (q.spark) 0.5f else 1f)
            q.vx *= (1f - 1.2f * dt)
            q.x += q.vx * dt; q.y += q.vy * dt
            q.rot += q.vrot * dt
        }
        texts.removeAll { t -> t.t += dt; t.y -= (if (t.big) 18f else 60f) * density * dt; t.t >= t.dur }
        waves.removeAll { w -> w.t += dt; w.t >= w.dur }
    }

    fun draw(c: Canvas) {
        for (w in waves) {
            val k = w.t / w.dur
            val e = 1f - (1f - k) * (1f - k)
            p.style = Paint.Style.STROKE
            p.color = w.color
            p.strokeWidth = (1f - k) * 14f * density + 1f
            p.alpha = ((1f - k) * 200).toInt()
            c.drawCircle(w.x, w.y, w.maxR * e, p)
            p.strokeWidth *= 3f
            p.alpha = ((1f - k) * 50).toInt()
            c.drawCircle(w.x, w.y, w.maxR * e, p)
        }
        p.style = Paint.Style.FILL
        for (q in particles) {
            val a = (q.life / q.maxLife).coerceIn(0f, 1f)
            p.color = q.color
            p.alpha = (a * 255).toInt()
            if (q.spark) {
                c.drawCircle(q.x, q.y, q.size * (0.5f + a), p)
            } else {
                c.save()
                c.rotate(q.rot, q.x, q.y)
                val h = q.size * (0.4f + 0.6f * a)
                c.drawRoundRect(q.x - h, q.y - h, q.x + h, q.y + h, h * 0.3f, h * 0.3f, p)
                p.color = Color.WHITE; p.alpha = (a * 110).toInt()
                c.drawRect(q.x - h * 0.7f, q.y - h * 0.7f, q.x + h * 0.1f, q.y - h * 0.3f, p)
                c.restore()
            }
        }
        for (t in texts) {
            val k = t.t / t.dur
            val pop = if (k < 0.15f) 0.4f + (k / 0.15f) * 0.8f else if (k < 0.25f) 1.2f - (k - 0.15f) * 2f else 1f
            val alpha = if (k > 0.7f) (1f - (k - 0.7f) / 0.3f) else 1f
            textPaint.textSize = (if (t.big) 46f else 24f) * density * pop
            textPaint.color = t.color
            textPaint.alpha = (alpha * 255).toInt()
            textPaint.setShadowLayer(14f * density, 0f, 0f, t.color)
            c.drawText(t.text, t.x, t.y, textPaint)
            textPaint.clearShadowLayer()
            textPaint.color = Color.WHITE
            textPaint.alpha = (alpha * 235).toInt()
            textPaint.textSize *= 0.97f
            c.drawText(t.text, t.x, t.y - 1f * density, textPaint)
        }
    }
}
