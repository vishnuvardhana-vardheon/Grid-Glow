package com.vardheon.gridglow.render

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

enum class PKind { SPARK, SHARD, CONFETTI, FLAME, ORB, DUST }

class Particle(
    var x: Float, var y: Float, var vx: Float, var vy: Float,
    var life: Float, val maxLife: Float, val size: Float, val color: Int,
    var rot: Float, val vrot: Float, val kind: PKind,
    // ORB: target
    val tx: Float = 0f, val ty: Float = 0f, val sx: Float = 0f, val sy: Float = 0f,
)

class FloatText(val text: String, var x: Float, var y: Float, val color: Int, val big: Boolean, var t: Float = 0f, val dur: Float = 1.1f)
class Shockwave(val x: Float, val y: Float, val maxR: Float, val color: Int, var t: Float = 0f, val dur: Float = 0.55f, val thick: Float = 1f)
/** A bright beam sweeping along a cleared row or column. */
class Beam(val horizontal: Boolean, val pos: Float, val from: Float, val to: Float, val color: Int, var t: Float = 0f, val dur: Float = 0.45f)

/** Particle system plus floating text, shockwaves and light beams. */
class Effects(private val density: Float) {
    val particles = ArrayList<Particle>(1024)
    val texts = ArrayList<FloatText>()
    val waves = ArrayList<Shockwave>()
    val beams = ArrayList<Beam>()
    var typeface: Typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
        set(v) { field = v; textPaint.typeface = v }

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = this@Effects.typeface
        textAlign = Paint.Align.CENTER
    }
    private val strokeText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER; style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND
    }

    fun clear() { particles.clear(); texts.clear(); waves.clear(); beams.clear() }

    private fun add(q: Particle) {
        particles += q
        if (particles.size > 1400) particles.subList(0, particles.size - 1400).clear()
    }

    fun burst(x: Float, y: Float, color: Int, count: Int, speed: Float, cell: Float) {
        repeat(count) {
            val a = Random.nextFloat() * 2f * PI.toFloat()
            val v = speed * (0.3f + Random.nextFloat())
            val life = 0.45f + Random.nextFloat() * 0.6f
            add(Particle(x, y, cos(a) * v, sin(a) * v - speed * 0.35f, life, life,
                cell * (0.05f + Random.nextFloat() * 0.06f), if (Random.nextBoolean()) Color.WHITE else color,
                0f, 0f, PKind.SPARK))
        }
    }

    /** Block breaks into 4 spinning glossy shards. */
    fun shatter(x: Float, y: Float, s: Float, color: Int, power: Float) {
        for (i in 0 until 4) {
            val ox = if (i % 2 == 0) -s / 4 else s / 4
            val oy = if (i < 2) -s / 4 else s / 4
            val life = 0.7f + Random.nextFloat() * 0.5f
            add(Particle(x + ox, y + oy,
                ox / s * 900f * density * power * (0.6f + Random.nextFloat()) + (Random.nextFloat() - 0.5f) * 200f * density,
                oy / s * 700f * density * power - (300f + Random.nextFloat() * 400f) * density * power,
                life, life, s * 0.46f, color, Random.nextFloat() * 360f, (Random.nextFloat() - 0.5f) * 900f, PKind.SHARD))
        }
    }

    fun confetti(w: Float, top: Float, colors: IntArray, count: Int) {
        repeat(count) {
            val life = 2.2f + Random.nextFloat() * 1.4f
            add(Particle(Random.nextFloat() * w, top - Random.nextFloat() * 200f * density,
                (Random.nextFloat() - 0.5f) * 220f * density, (80f + Random.nextFloat() * 260f) * density,
                life, life, (5f + Random.nextFloat() * 5f) * density, colors[Random.nextInt(colors.size)],
                Random.nextFloat() * 360f, (Random.nextFloat() - 0.5f) * 600f, PKind.CONFETTI))
        }
    }

    fun flame(x: Float, y: Float, color: Int, size: Float) {
        val life = 0.5f + Random.nextFloat() * 0.5f
        add(Particle(x, y, (Random.nextFloat() - 0.5f) * 30f * density, -(60f + Random.nextFloat() * 90f) * density,
            life, life, size * (0.6f + Random.nextFloat() * 0.8f), color, 0f, 0f, PKind.FLAME))
    }

    /** Glowing orb that arcs to (tx, ty), e.g. score flying into the HUD. */
    fun orb(x: Float, y: Float, tx: Float, ty: Float, color: Int, delay: Float) {
        val life = 0.75f + delay
        add(Particle(x, y, 0f, 0f, life, life, 5f * density, color, 0f, 0f, PKind.ORB, tx, ty, x, y))
    }

    fun dust(x: Float, y: Float, color: Int, cell: Float) {
        repeat(5) {
            val dir = if (Random.nextBoolean()) 1f else -1f
            val life = 0.35f + Random.nextFloat() * 0.25f
            add(Particle(x, y, dir * (60f + Random.nextFloat() * 120f) * density, -(20f + Random.nextFloat() * 60f) * density,
                life, life, cell * 0.06f, color, 0f, 0f, PKind.DUST))
        }
    }

    fun text(s: String, x: Float, y: Float, color: Int, big: Boolean) { texts += FloatText(s, x, y, color, big, dur = if (big) 1.5f else 0.95f) }
    fun wave(x: Float, y: Float, r: Float, color: Int, thick: Float = 1f) { waves += Shockwave(x, y, r, color, thick = thick) }
    fun beam(horizontal: Boolean, pos: Float, from: Float, to: Float, color: Int) { beams += Beam(horizontal, pos, from, to, color) }

    fun update(dt: Float) {
        val g = 1500f * density / 2.6f
        val it = particles.iterator()
        while (it.hasNext()) {
            val q = it.next()
            q.life -= dt
            if (q.life <= 0f) { it.remove(); continue }
            when (q.kind) {
                PKind.ORB -> {
                    val k = (1f - q.life / q.maxLife).coerceIn(0f, 1f)
                    val e = k * k * (3 - 2 * k)
                    // Quadratic bezier with an outward bulge.
                    val cx = (q.sx + q.tx) / 2 + (q.sx - q.tx) * 0.4f
                    val cy = q.sy - 120f * density
                    q.x = (1 - e) * (1 - e) * q.sx + 2 * (1 - e) * e * cx + e * e * q.tx
                    q.y = (1 - e) * (1 - e) * q.sy + 2 * (1 - e) * e * cy + e * e * q.ty
                }
                PKind.CONFETTI -> {
                    q.vy += g * 0.08f * dt; q.vy = q.vy.coerceAtMost(240f * density)
                    q.vx += sin(q.life * 4f + q.rot) * 40f * density * dt
                    q.x += q.vx * dt; q.y += q.vy * dt; q.rot += q.vrot * dt
                }
                PKind.FLAME -> { q.vy -= 40f * density * dt; q.x += q.vx * dt; q.y += q.vy * dt }
                else -> {
                    q.vy += g * dt * (if (q.kind == PKind.SPARK) 0.45f else if (q.kind == PKind.DUST) 0.3f else 1.15f)
                    q.vx *= (1f - 1.1f * dt)
                    q.x += q.vx * dt; q.y += q.vy * dt
                    q.rot += q.vrot * dt
                }
            }
        }
        texts.removeAll { t -> t.t += dt; t.y -= (if (t.big) 14f else 70f) * density * dt; t.t >= t.dur }
        waves.removeAll { w -> w.t += dt; w.t >= w.dur }
        beams.removeAll { b -> b.t += dt; b.t >= b.dur }
    }

    fun drawUnder(c: Canvas) {
        // Beams sit under particles.
        for (b in beams) {
            val k = b.t / b.dur
            val head = b.from + (b.to - b.from) * (k * 1.6f).coerceAtMost(1f)
            val alpha = (1f - k).coerceIn(0f, 1f)
            val w = 16f * density * (1f - k * 0.5f)
            p.style = Paint.Style.FILL
            p.color = b.color
            for (layer in 0 until 3) {
                p.alpha = (alpha * (if (layer == 0) 70 else if (layer == 1) 120 else 255)).toInt()
                val ww = w * (if (layer == 0) 2.2f else if (layer == 1) 1.2f else 0.35f)
                if (layer == 2) p.color = Color.WHITE
                if (b.horizontal) c.drawRoundRect(b.from, b.pos - ww, head, b.pos + ww, ww, ww, p)
                else c.drawRoundRect(b.pos - ww, b.from, b.pos + ww, head, ww, ww, p)
                p.color = b.color
            }
        }
    }

    fun draw(c: Canvas) {
        for (w in waves) {
            val k = w.t / w.dur
            val e = 1f - (1f - k) * (1f - k) * (1f - k)
            p.style = Paint.Style.STROKE
            p.color = w.color
            p.strokeWidth = ((1f - k) * 12f * density + 1f) * w.thick
            p.alpha = ((1f - k) * 220).toInt()
            c.drawCircle(w.x, w.y, w.maxR * e, p)
            p.strokeWidth *= 3.5f
            p.alpha = ((1f - k) * 45).toInt()
            c.drawCircle(w.x, w.y, w.maxR * e * 0.96f, p)
        }
        p.style = Paint.Style.FILL
        for (q in particles) {
            val a = (q.life / q.maxLife).coerceIn(0f, 1f)
            when (q.kind) {
                PKind.SPARK -> {
                    p.color = q.color; p.alpha = (a * 255).toInt()
                    c.drawCircle(q.x, q.y, q.size * (0.4f + a), p)
                    p.alpha = (a * 60).toInt()
                    c.drawCircle(q.x, q.y, q.size * (1.6f + 2f * a), p)
                }
                PKind.SHARD -> {
                    c.save()
                    c.translate(q.x, q.y)
                    c.rotate(q.rot * 0.35f)
                    // Fake 3D tumble: squash on one axis.
                    c.scale(cos(Math.toRadians(q.rot.toDouble())).toFloat().let { if (abs(it) < 0.15f) 0.15f else it }, 1f)
                    val h = q.size / 2 * (0.5f + 0.5f * a)
                    p.color = q.color; p.alpha = (a * 255).toInt()
                    c.drawRoundRect(-h, -h, h, h, h * 0.35f, h * 0.35f, p)
                    p.color = Color.WHITE; p.alpha = (a * 150).toInt()
                    c.drawRoundRect(-h * 0.75f, -h * 0.8f, h * 0.6f, -h * 0.35f, h * 0.2f, h * 0.2f, p)
                    c.restore()
                }
                PKind.CONFETTI -> {
                    c.save(); c.translate(q.x, q.y); c.rotate(q.rot)
                    c.scale(sin(q.life * 9f + q.rot).let { if (abs(it) < 0.1f) 0.1f else it }, 1f)
                    p.color = q.color; p.alpha = (minOf(1f, a * 3f) * 255).toInt()
                    c.drawRect(-q.size, -q.size * 0.5f, q.size, q.size * 0.5f, p)
                    c.restore()
                }
                PKind.FLAME -> {
                    p.color = q.color
                    p.alpha = (a * a * 120).toInt()
                    c.drawCircle(q.x, q.y, q.size * (0.5f + a), p)
                    p.color = Color.WHITE; p.alpha = (a * a * 90).toInt()
                    c.drawCircle(q.x, q.y, q.size * 0.3f * a, p)
                }
                PKind.ORB -> {
                    val k = 1f - q.life / q.maxLife
                    p.color = q.color; p.alpha = 90
                    c.drawCircle(q.x, q.y, q.size * 2.4f, p)
                    p.color = Color.WHITE; p.alpha = 255
                    c.drawCircle(q.x, q.y, q.size * (1f - k * 0.4f), p)
                }
                PKind.DUST -> {
                    p.color = q.color; p.alpha = (a * 140).toInt()
                    c.drawCircle(q.x, q.y, q.size * (1f + (1f - a) * 1.5f), p)
                }
            }
        }
        for (t in texts) {
            val k = t.t / t.dur
            val pop = when {
                k < 0.12f -> 0.3f + (k / 0.12f) * 0.95f
                k < 0.22f -> 1.25f - (k - 0.12f) * 2.5f
                else -> 1f
            }
            val alpha = if (k > 0.72f) (1f - (k - 0.72f) / 0.28f) else 1f
            val size = (if (t.big) 48f else 26f) * density * pop
            strokeText.typeface = textPaint.typeface
            strokeText.textSize = size
            strokeText.strokeWidth = size * 0.16f
            strokeText.color = Color.argb((alpha * 200).toInt(), 10, 6, 30)
            c.drawText(t.text, t.x, t.y, strokeText)
            textPaint.textSize = size
            textPaint.color = t.color
            textPaint.alpha = (alpha * 255).toInt()
            textPaint.setShadowLayer(18f * density, 0f, 0f, t.color)
            c.drawText(t.text, t.x, t.y, textPaint)
            textPaint.clearShadowLayer()
            textPaint.color = Color.WHITE
            textPaint.alpha = (alpha * 200).toInt()
            c.save(); c.clipRect(t.x - 2000f, t.y - size, t.x + 2000f, t.y - size * 0.45f)
            c.drawText(t.text, t.x, t.y, textPaint)
            c.restore()
        }
    }
}
