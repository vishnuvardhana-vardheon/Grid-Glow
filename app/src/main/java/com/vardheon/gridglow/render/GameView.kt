package com.vardheon.gridglow.render

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Camera
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import com.vardheon.gridglow.game.GameEngine
import com.vardheon.gridglow.game.GameMode
import com.vardheon.gridglow.game.Hint
import com.vardheon.gridglow.game.PlaceResult
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * The game surface: board, tray, drag-and-drop and all motion: 3D tilt, intro flip,
 * shimmer sweeps, near-complete line glow, shard explosions with light beams,
 * slow-motion on big clears, combo fire, score orbs, hints and a crumbling game over.
 */
@SuppressLint("ViewConstructor")
class GameView(context: Context) : View(context), SensorEventListener {

    interface Listener {
        fun onPickup()
        fun onPlaced(result: PlaceResult, panOf: (Int) -> Float)
        fun onInvalidDrop()
        fun onBomb(cleared: Int)
        fun onRotated()
        fun onStateChanged()
        fun onGameOver()
        fun onTick() {}
        fun onInteraction() {}
    }

    enum class Armed { NONE, BOMB, ROTATE }

    var listener: Listener? = null
    var engine: GameEngine? = null
        set(value) { field = value; resetVisuals(); invalidate() }
    var theme: GameTheme = Themes.NEON
        set(value) { field = value; painter.clear(); rebuildShaders(); boardCache = null; invalidate() }
    var tiltEnabled = true
    var hapticsEnabled = true
    var paused = false
    var armed = Armed.NONE
        set(value) { field = value; invalidate() }
    var typeface: Typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
        set(v) { field = v; fx.typeface = v; hudText.typeface = v }
    /** Where score orbs fly to (view coordinates). */
    var scoreTarget = floatArrayOf(-1f, -1f)
    /** Where collected gems fly to. */
    var gemTarget = floatArrayOf(-1f, -1f)
    var blockStyle: String
        get() = painter.style
        set(v) { painter.style = v; invalidate() }

    // Guided tutorial: an animated hand shows how to drag a piece.
    private var guide: Hint? = null
    private var guideT = 0f
    fun startGuide(h: Hint?) { guide = h; guideT = 0f; invalidate() }
    val guiding get() = guide != null

    private val d = resources.displayMetrics.density
    private val painter = BlockPainter()
    private val fx = Effects(d)
    private val camera = Camera()
    private val matrix3d = Matrix()

    // Layout
    private val boardRect = RectF()
    private var cell = 0f
    private var trayCell = 0f
    private var inset = 0f
    private val slotRects = Array(GameEngine.TRAY) { RectF() }

    // Drag
    private var dragIndex = -1
    private var dragX = 0f
    private var dragY = 0f
    private var snapR = -1
    private var snapC = -1
    private var previewRows: List<Int> = emptyList()
    private var previewCols: List<Int> = emptyList()
    private var dragScale = 0f
    private val returnAnim = FloatArray(GameEngine.TRAY)
    private val returnFrom = Array(GameEngine.TRAY) { floatArrayOf(0f, 0f) }
    private val spawnAnim = FloatArray(GameEngine.TRAY) { 1f }
    private val lastTray = arrayOfNulls<Any>(GameEngine.TRAY)

    // Board animation state
    private class Clearing(val r: Int, val c: Int, val color: Int, var t: Float, val delay: Float, var burst: Boolean = false)
    private val clearing = ArrayList<Clearing>()
    private val dropT = FloatArray(GameEngine.SIZE * GameEngine.SIZE) { 1f }
    private class Debris(var x: Float, var y: Float, var vx: Float, var vy: Float, var rot: Float, val vr: Float, val color: Int, val delay: Float)
    private val debris = ArrayList<Debris>()
    private var hint: Hint? = null
    private var hintT = 0f
    private var shake = 0f
    private var punch = 0f
    private var flash = 0f
    private var flashColor = Color.WHITE
    private var slowmo = 0f
    private var intro = 0f
    private var overT = -1f
    private var overNotified = false
    private var time = 0f
    private var shimmerT = -1f
    private var nextShimmer = 2.5f
    private var lastNanos = 0L

    // Tilt
    private var sensorTiltX = 0f
    private var sensorTiltY = 0f
    private var tiltX = 0f
    private var tiltY = 0f
    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager

    // Background
    private class Star(val x: Float, val y: Float, val z: Float, val phase: Float)
    private val stars = List(110) { Star(Random.nextFloat(), Random.nextFloat(), 0.25f + Random.nextFloat() * 0.75f, Random.nextFloat() * 6.28f) }
    private val ribbon = Path()

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val dashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val hudText = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; color = Color.WHITE }
    private var bgShader: Shader? = null
    private var vignette: Shader? = null

    fun resetVisuals() {
        clearing.clear(); fx.clear(); debris.clear()
        dropT.fill(1f); overT = -1f; overNotified = false; intro = 0f
        dragIndex = -1; armed = Armed.NONE; hint = null
        spawnAnim.fill(0f); returnAnim.fill(0f); lastTray.fill(null)
    }

    /** Called after a revive, undo or shuffle. */
    fun refresh(burst: Boolean = true) {
        overT = -1f; overNotified = false; debris.clear(); hint = null
        val e = engine ?: return
        for (i in 0 until GameEngine.TRAY) if (e.tray[i] !== lastTray[i]) { spawnAnim[i] = 0f; lastTray[i] = e.tray[i] }
        if (burst) {
            flash = 0.5f; flashColor = theme.accent
            fx.wave(boardRect.centerX(), boardRect.centerY(), boardRect.width() * 0.8f, theme.accent, 1.5f)
        }
        invalidate()
    }

    fun showHint(h: Hint?) { hint = h; hintT = 0f; invalidate() }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        val sm = sensorManager
        if (sm != null) {
            (sm.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER))?.let {
                sm.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
            }
        }
        lastNanos = 0L
    }

    override fun onDetachedFromWindow() {
        sensorManager?.unregisterListener(this)
        painter.clear()
        super.onDetachedFromWindow()
    }

    override fun onSensorChanged(e: SensorEvent) {
        sensorTiltY = (-e.values[0] / 9.81f * 10f).coerceIn(-8f, 8f)
        sensorTiltX = ((e.values[1] - 6.5f) / 9.81f * 10f).coerceIn(-8f, 8f)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        val margin = 12f * d
        val trayH = h * 0.23f
        val boardSize = min(w - margin * 2, h - trayH - margin * 2)
        val left = (w - boardSize) / 2f
        val top = ((h - trayH) - boardSize) / 2f + 4f * d
        boardRect.set(left, top, left + boardSize, top + boardSize)
        inset = 9f * d
        cell = (boardSize - 2 * inset) / GameEngine.SIZE
        trayCell = min(cell * 0.6f, trayH / 5.4f)
        val slotW = w / 3f
        for (i in 0 until GameEngine.TRAY) slotRects[i].set(slotW * i, h - trayH, slotW * (i + 1), h.toFloat() - 4f * d)
        painter.clear()
        rebuildShaders()
        boardCache = null
    }

    private fun rebuildShaders() {
        if (height == 0) return
        bgShader = LinearGradient(0f, 0f, 0f, height.toFloat(), theme.bgTop, theme.bgBottom, Shader.TileMode.CLAMP)
        vignette = RadialGradient(width / 2f, height * 0.45f, height * 0.75f, intArrayOf(0x00000000, 0x00000000, 0x99000000.toInt()), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP)
    }

    private fun cellLeft(c: Int) = boardRect.left + inset + c * cell
    private fun cellTop(r: Int) = boardRect.top + inset + r * cell
    fun panOf(col: Int): Float = ((col - 3.5f) / 3.5f).coerceIn(-1f, 1f)

    // ---------------------------------------------------------------- loop

    override fun onDraw(canvas: Canvas) {
        val now = System.nanoTime()
        val real = if (lastNanos == 0L) 0.016f else ((now - lastNanos) / 1e9f).coerceIn(0f, 0.05f)
        lastNanos = now
        val scale = if (slowmo > 0f) 0.35f else 1f
        slowmo = (slowmo - real).coerceAtLeast(0f)
        update(real * scale, real)
        render(canvas)
        postInvalidateOnAnimation()
    }

    private fun update(dt: Float, real: Float) {
        time += dt
        intro = (intro + real / 1.0f).coerceAtMost(1f)
        val e = engine
        val wantTilt = tiltEnabled && dragIndex < 0
        tiltX += ((if (wantTilt) sensorTiltX else 0f) - tiltX) * min(1f, real * 5f)
        tiltY += ((if (wantTilt) sensorTiltY else 0f) - tiltY) * min(1f, real * 5f)
        shake = (shake - real * 2.4f).coerceAtLeast(0f)
        punch = (punch - real * 3f).coerceAtLeast(0f)
        flash = (flash - real * 2.2f).coerceAtLeast(0f)
        hintT += real
        guideT += real
        if (rippleT >= 0f) rippleT += real
        for (i in dropT.indices) if (dropT[i] < 1f) dropT[i] = (dropT[i] + dt / 0.32f).coerceAtMost(1f)
        // Clearing blocks shatter once their stagger delay passes.
        for (b in clearing) {
            b.t += dt
            if (!b.burst && b.t >= b.delay) {
                b.burst = true
                fx.shatter(cellLeft(b.c) + cell / 2, cellTop(b.r) + cell / 2, cell, blockColor(b.color), 1f)
                fx.burst(cellLeft(b.c) + cell / 2, cellTop(b.r) + cell / 2, blockColor(b.color), 5, 380f * d, cell)
            }
        }
        clearing.removeAll { it.t > it.delay + 0.18f }
        for (i in 0 until GameEngine.TRAY) {
            if (returnAnim[i] > 0f) returnAnim[i] = (returnAnim[i] - real / 0.24f).coerceAtLeast(0f)
            if (spawnAnim[i] < 1f) spawnAnim[i] = (spawnAnim[i] + real / 0.5f).coerceAtMost(1f)
        }
        dragScale += ((if (dragIndex >= 0) 1f else 0f) - dragScale) * min(1f, real * 18f)
        // Shimmer sweep every few seconds.
        if (shimmerT < 0f) { nextShimmer -= real; if (nextShimmer <= 0f) { shimmerT = 0f; nextShimmer = 4f + Random.nextFloat() * 3f } }
        else { shimmerT += real; if (shimmerT > 1.2f) shimmerT = -1f }
        // Combo fire along the board edge.
        if (e != null && e.combo >= 2 && overT < 0f && !paused) {
            val rate = (e.combo * 6).coerceAtMost(60)
            repeat((rate * real * 10).toInt().coerceAtLeast(if (Random.nextFloat() < rate * real) 1 else 0)) {
                val side = Random.nextInt(4)
                val k = Random.nextFloat()
                val (x, y) = when (side) {
                    0 -> boardRect.left + k * boardRect.width() to boardRect.top
                    1 -> boardRect.right to boardRect.top + k * boardRect.height()
                    2 -> boardRect.left + k * boardRect.width() to boardRect.bottom
                    else -> boardRect.left to boardRect.top + k * boardRect.height()
                }
                val col = if (e.combo >= 5) (if (Random.nextBoolean()) 0xFFFF7A2E.toInt() else 0xFFFFD23D.toInt()) else theme.accent2
                fx.flame(x, y, col, cell * 0.22f)
            }
        }
        fx.update(dt)
        // Debris (game over crumble)
        if (overT >= 0f) for (b in debris) {
            if (overT < b.delay) continue
            b.vy += 2600f * d / 2.6f * dt
            b.x += b.vx * dt; b.y += b.vy * dt; b.rot += b.vr * dt
        }

        if (e != null) {
            for (i in 0 until GameEngine.TRAY) {
                if (e.tray[i] !== lastTray[i]) { if (e.tray[i] != null && lastTray[i] == null) spawnAnim[i] = 0f; lastTray[i] = e.tray[i] }
            }
            if (!paused && overT < 0f && e.mode == GameMode.BLITZ && intro >= 1f) {
                val before = e.timeLeft.toInt()
                e.timeLeft -= dt
                if (e.timeLeft.toInt() != before) listener?.onTick()
                if (e.timeLeft <= 0f) { e.timeLeft = 0f; startGameOver() }
            }
            if (overT >= 0f) {
                overT += real
                if (overT > 1.6f && !overNotified) { overNotified = true; listener?.onGameOver() }
            }
        }
    }

    fun checkGameOver() {
        val e = engine ?: return
        if (overT < 0f && !e.hasAnyMove()) startGameOver()
    }

    private fun startGameOver() {
        if (overT >= 0f) return
        val e = engine ?: return
        overT = 0f; overNotified = false
        shake = 0.35f
        dragIndex = -1
        debris.clear()
        // Crumble from the bottom row upward.
        for (r in GameEngine.SIZE - 1 downTo 0) for (c in 0 until GameEngine.SIZE) {
            val v = e.cell(r, c); if (v == 0) continue
            debris += Debris(cellLeft(c), cellTop(r), (Random.nextFloat() - 0.5f) * 260f * d, -(Random.nextFloat() * 260f) * d,
                0f, (Random.nextFloat() - 0.5f) * 400f, v - 1, 0.35f + (GameEngine.SIZE - 1 - r) * 0.07f + Random.nextFloat() * 0.05f)
        }
    }

    private fun render(c: Canvas) {
        val e = engine
        c.drawColor(theme.bgBottom)
        paint.shader = bgShader
        c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        paint.shader = null
        drawAurora(c)
        drawStars(c)

        c.save()
        if (shake > 0f) {
            val s = shake * shake * 24f * d
            c.translate((Random.nextFloat() - 0.5f) * s, (Random.nextFloat() - 0.5f) * s)
        }

        // 3D board transform: tilt + intro flip + zoom punch
        c.save()
        val introEase = 1f - (1f - intro).let { it * it * it }
        camera.save()
        camera.setLocation(0f, 0f, -16f)
        camera.rotateX(tiltX + (1f - introEase) * 75f)
        camera.rotateY(tiltY)
        camera.getMatrix(matrix3d)
        camera.restore()
        val z = 1f + punch * punch * 0.05f
        matrix3d.preScale(z, z)
        matrix3d.preTranslate(-boardRect.centerX(), -boardRect.centerY())
        matrix3d.postTranslate(boardRect.centerX(), boardRect.centerY())
        c.concat(matrix3d)
        drawBoard(c, (introEase * 255).toInt(), e)
        if (e != null) {
            drawNearComplete(c, e)
            drawBlocks(c, e)
            drawShimmer(c, e)
            drawGems(c, e)
            drawFever(c, e)
            drawPreview(c, e)
            drawHint(c, e)
            drawClearing(c)
            fx.drawUnder(c)
        }
        c.restore()

        if (e != null) drawTray(c, e)
        if (e != null) drawGuide(c, e)
        drawDebris(c)
        fx.draw(c)
        c.restore()

        paint.shader = vignette
        c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        paint.shader = null
        if (flash > 0f) {
            paint.color = flashColor
            paint.alpha = (flash * flash * 110).toInt()
            c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        }
        if (armed == Armed.BOMB) {
            strokePaint.color = 0xFFFF5A5A.toInt(); strokePaint.strokeWidth = 4 * d
            strokePaint.alpha = (110 + 110 * sin(time * 7f)).toInt().coerceIn(0, 255)
            c.drawRoundRect(boardRect, 22 * d, 22 * d, strokePaint)
        }
    }

    private fun drawAurora(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        val px = tiltY * 4f * d; val py = tiltX * 4f * d
        fun blob(cx: Float, cy: Float, r: Float, color: Int, a: Int) {
            paint.shader = RadialGradient(cx, cy, r, BlockPainter.withAlpha(color, a), BlockPainter.withAlpha(color, 0), Shader.TileMode.CLAMP)
            c.drawCircle(cx, cy, r, paint)
        }
        blob(w * (0.15f + 0.1f * sin(time * 0.11f)) + px, h * (0.18f + 0.05f * sin(time * 0.07f)) + py, w * 0.85f, theme.accent, 60)
        blob(w * (0.9f + 0.07f * sin(time * 0.13f + 2f)) - px, h * 0.72f - py, w * 0.95f, theme.accent2, 55)
        // Flowing ribbons
        for (k in 0 until 2) {
            ribbon.reset()
            val baseY = h * (0.12f + k * 0.62f)
            val amp = h * 0.05f
            val steps = 24
            for (i in 0..steps) {
                val x = w * i / steps
                val y = baseY + sin(i * 0.45f + time * (0.5f + k * 0.2f)) * amp + sin(i * 0.17f - time * 0.3f) * amp * 0.6f
                if (i == 0) ribbon.moveTo(x, y) else ribbon.lineTo(x, y)
            }
            for (i in steps downTo 0) {
                val x = w * i / steps
                val y = baseY + 40f * d + sin(i * 0.4f + time * (0.45f + k * 0.2f) + 1f) * amp * 0.8f
                ribbon.lineTo(x, y)
            }
            ribbon.close()
            val col = if (k == 0) theme.accent else theme.accent2
            paint.shader = LinearGradient(0f, baseY - amp, w, baseY + amp, BlockPainter.withAlpha(col, 0), BlockPainter.withAlpha(col, 38), Shader.TileMode.MIRROR)
            c.drawPath(ribbon, paint)
        }
        paint.shader = null
    }

    private fun drawStars(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        paint.color = Color.WHITE
        for (s in stars) {
            val tw = 0.4f + 0.6f * sin(time * (1.1f + s.z) + s.phase).let { it * it }
            paint.alpha = (tw * 210 * s.z).toInt()
            val x = ((s.x * w + tiltY * 7f * d * s.z + time * 5f * d * s.z) % w + w) % w
            val y = s.y * h + tiltX * 7f * d * s.z
            c.drawCircle(x, y, (0.5f + 1.5f * s.z) * d, paint)
        }
    }

    // ---------------------------------------------------------- glass board

    private var boardCache: android.graphics.Bitmap? = null
    private var haloCache: android.graphics.Bitmap? = null
    private val boardPath = Path()
    private var rippleX = 0f
    private var rippleY = 0f
    private var rippleT = -1f

    private fun blend(a: Int, b: Int, t: Float): Int = Color.rgb(
        (Color.red(a) + (Color.red(b) - Color.red(a)) * t).toInt(),
        (Color.green(a) + (Color.green(b) - Color.green(a)) * t).toInt(),
        (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t).toInt())

    private fun hsv(h: Float, s: Float = 0.75f, v: Float = 1f): Int = Color.HSVToColor(floatArrayOf(((h % 360f) + 360f) % 360f, s, v))

    /** Static glass layers (body, bevel, wells) rendered once per size/theme. */
    private fun buildBoardCache() {
        val w = width; val h = height
        if (w == 0 || h == 0 || boardRect.isEmpty) return
        boardCache?.recycle()
        val bmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val r = 26f * d
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        // Deep soft shadow
        p.color = Color.BLACK; p.alpha = 120
        p.maskFilter = android.graphics.BlurMaskFilter(22f * d, android.graphics.BlurMaskFilter.Blur.NORMAL)
        c.drawRoundRect(boardRect.left + 4 * d, boardRect.top + 16 * d, boardRect.right - 4 * d, boardRect.bottom + 22 * d, r, r, p)
        p.maskFilter = null
        // Glass body: tinted, translucent, darker toward the bottom
        p.shader = LinearGradient(boardRect.left, boardRect.top, boardRect.right, boardRect.bottom,
            intArrayOf(BlockPainter.withAlpha(BlockPainter.tint(theme.board, 0.25f), 200), BlockPainter.withAlpha(theme.board, 185), BlockPainter.withAlpha(BlockPainter.shade(theme.board, 0.5f), 215)),
            floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        c.drawRoundRect(boardRect, r, r, p)
        // Stained-glass tint: accent top-left blending to accent2 bottom-right
        p.shader = LinearGradient(boardRect.left, boardRect.top, boardRect.right, boardRect.bottom,
            BlockPainter.withAlpha(theme.accent, 70), BlockPainter.withAlpha(theme.accent2, 70), Shader.TileMode.CLAMP)
        c.drawRoundRect(boardRect, r, r, p)
        // Frosted inner light from the top
        p.shader = RadialGradient(boardRect.centerX(), boardRect.top, boardRect.width() * 0.9f, 0x33FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
        c.drawRoundRect(boardRect, r, r, p)
        // Glass thickness: bright top bevel, dark bottom bevel
        p.shader = null; p.style = Paint.Style.STROKE
        p.strokeWidth = 3f * d
        p.shader = LinearGradient(0f, boardRect.top, 0f, boardRect.bottom, intArrayOf(0x99FFFFFF.toInt(), 0x22FFFFFF, 0x55000000), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        c.drawRoundRect(RectF(boardRect).apply { inset(1.5f * d, 1.5f * d) }, r, r, p)
        p.shader = null; p.style = Paint.Style.FILL
        // Diagonal specular streak across the glass
        c.save()
        boardPath.reset(); boardPath.addRoundRect(boardRect, r, r, Path.Direction.CW); c.clipPath(boardPath)
        p.shader = LinearGradient(boardRect.left, boardRect.top, boardRect.left + boardRect.width() * 0.5f, boardRect.top + boardRect.height() * 0.5f,
            intArrayOf(0x00FFFFFF, 0x26FFFFFF, 0x00FFFFFF), floatArrayOf(0.35f, 0.5f, 0.65f), Shader.TileMode.CLAMP)
        c.drawRect(boardRect, p)
        p.shader = null
        c.restore()
        // Wells: recessed glass cells with inner shadow and a bottom rim light
        val gap = cell * 0.07f
        for (rr in 0 until GameEngine.SIZE) for (cc in 0 until GameEngine.SIZE) {
            val x = cellLeft(cc) + gap; val y = cellTop(rr) + gap
            val s = cell - gap * 2
            val rad = s * 0.24f
            val checker = (rr + cc) % 2 == 0
            val mixA = blend(theme.slot, theme.accent, 0.18f + 0.12f * cc / GameEngine.SIZE)
            val mixB = blend(theme.slot, theme.accent2, 0.18f + 0.12f * rr / GameEngine.SIZE)
            p.shader = LinearGradient(0f, y, 0f, y + s,
                BlockPainter.withAlpha(BlockPainter.shade(mixA, 0.6f), 170),
                BlockPainter.withAlpha(BlockPainter.tint(mixB, if (checker) 0.14f else 0.06f), 150), Shader.TileMode.CLAMP)
            c.drawRoundRect(x, y, x + s, y + s, rad, rad, p)
            p.shader = null
            p.style = Paint.Style.STROKE; p.strokeWidth = 1.2f * d
            p.shader = LinearGradient(0f, y, 0f, y + s, 0x55000000, 0x30FFFFFF, Shader.TileMode.CLAMP)
            c.drawRoundRect(x + 0.6f * d, y + 0.6f * d, x + s - 0.6f * d, y + s - 0.6f * d, rad, rad, p)
            p.shader = null; p.style = Paint.Style.FILL
        }
        boardCache = bmp

        // Halo: a blurred rounded ring, tinted per frame with shifting colours.
        haloCache?.recycle()
        val hb = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ALPHA_8)
        val hc = Canvas(hb)
        val hp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = 18f * d; color = Color.WHITE
            maskFilter = android.graphics.BlurMaskFilter(24f * d, android.graphics.BlurMaskFilter.Blur.NORMAL)
        }
        hc.drawRoundRect(boardRect, r, r, hp)
        haloCache = hb
    }

    private fun drawBoard(c: Canvas, alpha: Int, e: GameEngine?) {
        if (boardCache == null || boardCache!!.width != width) buildBoardCache()
        val r = 26f * d
        val combo = e?.combo ?: 0
        val heat = (combo / 6f).coerceIn(0f, 1f)
        val hue = time * (18f + 60f * heat)

        // 1) Colour-shifting halo behind the glass: wide soft strokes, fading outward
        val haloSweep = SweepGradient(boardRect.centerX(), boardRect.centerY(),
            intArrayOf(hsv(hue), hsv(hue + 90), hsv(hue + 180), hsv(hue + 270), hsv(hue)), null)
        val hm = Matrix(); hm.setRotate(time * 30f, boardRect.centerX(), boardRect.centerY()); haloSweep.setLocalMatrix(hm)
        strokePaint.shader = haloSweep
        val glowBoost = 0.8f + 0.4f * heat + 0.15f * sin(time * 2f)
        for (i in 16 downTo 1) {
            val grow = i * 2.2f * d
            strokePaint.strokeWidth = 4.5f * d
            val f = 1f - i / 17f
            strokePaint.alpha = (alpha * 0.26f * f * f * glowBoost).toInt().coerceIn(0, 255)
            c.drawRoundRect(boardRect.left - grow, boardRect.top - grow, boardRect.right + grow, boardRect.bottom + grow, r + grow, r + grow, strokePaint)
        }
        strokePaint.shader = null

        // 2) Static glass body + wells
        paint.alpha = alpha
        boardCache?.let { c.drawBitmap(it, 0f, 0f, paint) }
        paint.alpha = 255

        // 3) Living light inside the glass: drifting colour caustics + placement ripple
        c.save()
        boardPath.reset(); boardPath.addRoundRect(boardRect, r, r, Path.Direction.CW); c.clipPath(boardPath)
        val bw = boardRect.width()
        fun caustic(fx: Float, fy: Float, rad: Float, col: Int, a: Int) {
            val x = boardRect.left + bw * fx; val y = boardRect.top + bw * fy
            paint.shader = RadialGradient(x, y, rad, BlockPainter.withAlpha(col, a * alpha / 255), BlockPainter.withAlpha(col, 0), Shader.TileMode.CLAMP)
            c.drawCircle(x, y, rad, paint)
        }
        caustic(0.25f + 0.18f * sin(time * 0.37f), 0.3f + 0.15f * sin(time * 0.29f + 1f), bw * 0.55f, theme.accent, 85)
        caustic(0.75f + 0.15f * sin(time * 0.31f + 2f), 0.7f + 0.15f * sin(time * 0.41f), bw * 0.6f, theme.accent2, 80)
        caustic(0.5f + 0.3f * sin(time * 0.23f + 4f), 0.5f + 0.3f * sin(time * 0.19f + 3f), bw * 0.4f, theme.blocks[2], 55)
        paint.shader = null
        if (rippleT >= 0f) {
            val k = rippleT / 0.9f
            if (k >= 1f) rippleT = -1f else {
                strokePaint.shader = null
                strokePaint.color = Color.WHITE
                strokePaint.strokeWidth = cell * (0.9f - 0.6f * k)
                strokePaint.alpha = ((1f - k) * 70).toInt()
                c.drawCircle(rippleX, rippleY, bw * 1.1f * (1f - (1f - k) * (1f - k)), strokePaint)
            }
        }
        c.restore()

        // 4) Glowing rim: a bright core line plus soft coloured passes
        val a1 = if (heat > 0.5f) 0xFFFF8A3D.toInt() else theme.accent
        val sweep = SweepGradient(boardRect.centerX(), boardRect.centerY(),
            intArrayOf(a1, hsv(hue + 120, 0.6f), theme.accent2, hsv(hue + 300, 0.6f), a1), null)
        val m = Matrix(); m.setRotate(time * (35f + 140f * heat), boardRect.centerX(), boardRect.centerY()); sweep.setLocalMatrix(m)
        strokePaint.shader = sweep
        for (i in 3 downTo 0) {
            strokePaint.strokeWidth = (2f + i * (4.5f + 3f * heat)) * d
            strokePaint.alpha = if (i == 0) alpha else alpha * (int(42 + 34 * heat) - i * 9).coerceAtLeast(4) / 255
            c.drawRoundRect(boardRect, r, r, strokePaint)
        }
        strokePaint.shader = null
        // Moving glint travelling around the rim
        val per = 2 * (boardRect.width() + boardRect.height())
        val pos = (time * 0.18f % 1f) * per
        val (gx, gy) = when {
            pos < boardRect.width() -> boardRect.left + pos to boardRect.top
            pos < boardRect.width() + boardRect.height() -> boardRect.right to boardRect.top + (pos - boardRect.width())
            pos < 2 * boardRect.width() + boardRect.height() -> boardRect.right - (pos - boardRect.width() - boardRect.height()) to boardRect.bottom
            else -> boardRect.left to boardRect.bottom - (pos - 2 * boardRect.width() - boardRect.height())
        }
        paint.shader = RadialGradient(gx, gy, 26f * d, intArrayOf(BlockPainter.withAlpha(Color.WHITE, alpha * 230 / 255), 0x00FFFFFF), null, Shader.TileMode.CLAMP)
        c.drawCircle(gx, gy, 26f * d, paint)
        paint.shader = null
    }

    /** Light ripple through the glass from a placement. */
    private fun ripple(x: Float, y: Float) { rippleX = x; rippleY = y; rippleT = 0f }

    private fun int(f: Float) = f.toInt()

    private fun blockColor(idx: Int) = theme.blocks[idx.mod(theme.blocks.size)]

    /** Rows/cols one block short glow, nudging players toward clears. */
    private fun drawNearComplete(c: Canvas, e: GameEngine) {
        if (overT >= 0f) return
        val pulse = 0.5f + 0.5f * sin(time * 4f)
        paint.color = theme.accent
        for (row in 0 until GameEngine.SIZE) {
            val empty = (0 until GameEngine.SIZE).filter { e.cell(row, it) == 0 }
            if (empty.size == 1) {
                val cc = empty[0]
                paint.alpha = (30 + 50 * pulse).toInt()
                c.drawRoundRect(cellLeft(cc) + 3 * d, cellTop(row) + 3 * d, cellLeft(cc) + cell - 3 * d, cellTop(row) + cell - 3 * d, cell * 0.2f, cell * 0.2f, paint)
            }
        }
        for (col in 0 until GameEngine.SIZE) {
            val empty = (0 until GameEngine.SIZE).filter { e.cell(it, col) == 0 }
            if (empty.size == 1) {
                val rr = empty[0]
                paint.alpha = (30 + 50 * pulse).toInt()
                c.drawRoundRect(cellLeft(col) + 3 * d, cellTop(rr) + 3 * d, cellLeft(col) + cell - 3 * d, cellTop(rr) + cell - 3 * d, cell * 0.2f, cell * 0.2f, paint)
            }
        }
    }

    private fun drawBlocks(c: Canvas, e: GameEngine) {
        if (overT >= 0f && debris.isNotEmpty()) {
            // Blocks not yet crumbled stay in place, desaturating.
            for (b in debris) if (overT < b.delay) painter.draw(c, BlockPainter.GRAY, b.x, b.y, cell)
            return
        }
        val pulse = 0.5f + 0.5f * sin(time * 10f)
        val idle = sin(time * 1.6f)
        for (r in 0 until GameEngine.SIZE) for (col in 0 until GameEngine.SIZE) {
            val v = e.cell(r, col)
            if (v == 0) continue
            val color = blockColor(v - 1)
            val t = dropT[r * GameEngine.SIZE + col]
            val scale = if (t < 1f) 1f + 0.28f * (1f - t) * cos(t * 10.5f) else 1f + 0.012f * sin(time * 1.6f + r * 0.6f + col * 0.4f) * idle
            painter.draw(c, color, cellLeft(col), cellTop(r) - (if (t < 1f) (1f - t) * (1f - t) * cell * 0.5f else 0f), cell, scale.coerceIn(0.7f, 1.3f))
            if (r in previewRows || col in previewCols) {
                paint.color = Color.WHITE; paint.alpha = (70 + 100 * pulse).toInt()
                val g = cell * 0.1f
                c.drawRoundRect(cellLeft(col) + g, cellTop(r) + g, cellLeft(col) + cell - g, cellTop(r) + cell - g, cell * 0.16f, cell * 0.16f, paint)
            }
        }
    }

    private fun drawGems(c: Canvas, e: GameEngine) {
        if (overT >= 0f) return
        for (i in e.gems.indices) if (e.gems[i] && e.board[i] != 0) {
            val r = i / GameEngine.SIZE; val col = i % GameEngine.SIZE
            painter.drawGem(c, cellLeft(col) + cell / 2, cellTop(r) + cell / 2, cell * 0.62f, time)
        }
    }

    /** Fever: golden pulsing wash over the board and a rainbow-gold frame. */
    private fun drawFever(c: Canvas, e: GameEngine) {
        if (!e.inFever || overT >= 0f) return
        val pulse = 0.5f + 0.5f * sin(time * 6f)
        paint.shader = RadialGradient(boardRect.centerX(), boardRect.centerY(), boardRect.width() * 0.7f,
            intArrayOf(0x00FFD23D, (0x30 + (pulse * 0x30).toInt() shl 24) or 0xFFB13D), null, Shader.TileMode.CLAMP)
        c.drawRoundRect(boardRect, 22 * d, 22 * d, paint)
        paint.shader = null
        val sweep = SweepGradient(boardRect.centerX(), boardRect.centerY(),
            intArrayOf(0xFFFFD23D.toInt(), 0xFFFF5A2E.toInt(), 0xFFFF4FD8.toInt(), 0xFF2BD9FE.toInt(), 0xFF7CFF6B.toInt(), 0xFFFFD23D.toInt()), null)
        val m = Matrix(); m.setRotate(time * 220f, boardRect.centerX(), boardRect.centerY()); sweep.setLocalMatrix(m)
        strokePaint.shader = sweep
        strokePaint.strokeWidth = (5f + 3f * pulse) * d; strokePaint.alpha = 255
        c.drawRoundRect(boardRect, 22 * d, 22 * d, strokePaint)
        strokePaint.shader = null
        if (Random.nextFloat() < 0.5f) fx.flame(boardRect.left + Random.nextFloat() * boardRect.width(), boardRect.bottom, 0xFFFFC93C.toInt(), cell * 0.3f)
    }

    private fun drawGuide(c: Canvas, e: GameEngine) {
        val h = guide ?: return
        val p = e.tray[h.trayIndex] ?: return
        if (dragIndex >= 0) return
        // 2.2 s loop: press on tray piece, drag along a curve, release over target.
        val cycle = 2.2f
        val k = (guideT % cycle) / cycle
        val (bx, by) = trayPieceOrigin(h.trayIndex, p.rows, p.cols, trayCell)
        val sx = bx + p.cols * trayCell / 2; val sy = by + p.rows * trayCell / 2
        val tx = cellLeft(h.c) + p.cols * cell / 2; val ty = cellTop(h.r) + p.rows * cell / 2 + cell * 1.6f + p.rows * cell / 2f
        val m = ((k - 0.15f) / 0.6f).coerceIn(0f, 1f)
        val e2 = m * m * (3 - 2 * m)
        val hx = sx + (tx - sx) * e2
        val hy = sy + (ty - sy) * e2 - sin(e2 * Math.PI.toFloat()) * cell * 1.2f
        // Target ghost
        val ga = (if (k > 0.7f) 1f - (k - 0.7f) / 0.3f else e2).coerceIn(0f, 1f)
        for (cl in p.cells) painter.draw(c, blockColor(p.color), cellLeft(h.c + cl.c), cellTop(h.r + cl.r), cell, 0.9f, (ga * 120).toInt(), false)
        // Hand
        val press = if (k < 0.15f || k > 0.75f) 0.88f else 1f
        hudText.textSize = 44f * d * press
        hudText.alpha = if (k > 0.85f) ((1f - (k - 0.85f) / 0.15f) * 255).toInt() else 255
        hudText.setShadowLayer(10f * d, 0f, 4f * d, 0x99000000.toInt())
        c.drawText("👆", hx + 10f * d, hy + 40f * d, hudText)
        hudText.clearShadowLayer(); hudText.alpha = 255
        // Ripple on press
        if (k < 0.15f) { strokePaint.color = Color.WHITE; strokePaint.strokeWidth = 3 * d; strokePaint.alpha = ((1f - k / 0.15f) * 200).toInt(); c.drawCircle(sx, sy, cell * (0.3f + k * 4f), strokePaint) }
    }

    private fun drawShimmer(c: Canvas, e: GameEngine) {
        if (shimmerT < 0f || overT >= 0f) return
        val pos = shimmerT / 1.2f * (GameEngine.SIZE * 2 + 4) - 2
        paint.color = Color.WHITE
        for (r in 0 until GameEngine.SIZE) for (col in 0 until GameEngine.SIZE) {
            if (e.cell(r, col) == 0) continue
            val dist = abs((r + col) - pos)
            if (dist > 1.5f) continue
            paint.alpha = ((1f - dist / 1.5f) * 95).toInt()
            val g = cell * 0.12f
            c.drawRoundRect(cellLeft(col) + g, cellTop(r) + g, cellLeft(col) + cell - g * 1.4f, cellTop(r) + cell - g * 1.6f, cell * 0.15f, cell * 0.15f, paint)
        }
    }

    private fun drawPreview(c: Canvas, e: GameEngine) {
        val i = dragIndex
        if (i < 0 || snapR < 0) return
        val p = e.tray[i] ?: return
        val pulse = 0.5f + 0.5f * sin(time * 10f)
        paint.color = theme.accent
        for (row in previewRows) {
            paint.alpha = (45 + 55 * pulse).toInt()
            c.drawRoundRect(cellLeft(0), cellTop(row), cellLeft(GameEngine.SIZE), cellTop(row) + cell, cell * 0.2f, cell * 0.2f, paint)
        }
        for (col in previewCols) {
            paint.alpha = (45 + 55 * pulse).toInt()
            c.drawRoundRect(cellLeft(col), cellTop(0), cellLeft(col) + cell, cellTop(GameEngine.SIZE), cell * 0.2f, cell * 0.2f, paint)
        }
        val color = blockColor(p.color)
        for (cl in p.cells) painter.draw(c, color, cellLeft(snapC + cl.c), cellTop(snapR + cl.r), cell, 0.9f, 100, false)
        strokePaint.color = Color.WHITE; strokePaint.strokeWidth = 2f * d; strokePaint.alpha = (120 + 100 * pulse).toInt()
        for (cl in p.cells) {
            val x = cellLeft(snapC + cl.c); val y = cellTop(snapR + cl.r); val g = cell * 0.1f
            c.drawRoundRect(x + g, y + g, x + cell - g, y + cell - g, cell * 0.18f, cell * 0.18f, strokePaint)
        }
    }

    private fun drawHint(c: Canvas, e: GameEngine) {
        val h = hint ?: return
        val p = e.tray[h.trayIndex] ?: run { hint = null; return }
        if (dragIndex >= 0) return
        val pulse = 0.5f + 0.5f * sin(hintT * 6f)
        dashPaint.color = 0xFFFFE680.toInt()
        dashPaint.strokeWidth = 3f * d
        dashPaint.pathEffect = DashPathEffect(floatArrayOf(8 * d, 6 * d), hintT * 30f * d)
        dashPaint.alpha = (150 + 100 * pulse).toInt()
        paint.color = 0xFFFFE680.toInt(); paint.alpha = (25 + 35 * pulse).toInt()
        for (cl in p.cells) {
            val x = cellLeft(h.c + cl.c); val y = cellTop(h.r + cl.r); val g = cell * 0.08f
            c.drawRoundRect(x + g, y + g, x + cell - g, y + cell - g, cell * 0.2f, cell * 0.2f, paint)
            c.drawRoundRect(x + g, y + g, x + cell - g, y + cell - g, cell * 0.2f, cell * 0.2f, dashPaint)
        }
    }

    private fun drawClearing(c: Canvas) {
        for (b in clearing) {
            if (b.burst) continue
            // Pre-burst: block brightens and swells, then shatters.
            val k = (b.t / b.delay.coerceAtLeast(0.01f)).coerceIn(0f, 1f)
            val col = BlockPainter.tint(blockColor(b.color), 0.25f + 0.6f * k)
            painter.draw(c, col, cellLeft(b.c), cellTop(b.r), cell, 1f + 0.12f * k)
        }
    }

    private fun drawDebris(c: Canvas) {
        if (overT < 0f) return
        for (b in debris) {
            if (overT < b.delay) continue
            c.save()
            c.rotate(b.rot, b.x + cell / 2, b.y + cell / 2)
            val fade = ((1.6f - (overT - b.delay)) / 1.2f).coerceIn(0f, 1f)
            painter.draw(c, BlockPainter.GRAY, b.x, b.y, cell, 0.95f, (fade * 255).toInt(), false)
            c.restore()
        }
    }

    private fun trayPieceOrigin(i: Int, rows: Int, cols: Int, s: Float): Pair<Float, Float> {
        val rect = slotRects[i]
        return (rect.centerX() - cols * s / 2f) to (rect.centerY() - rows * s / 2f)
    }

    private fun drawTray(c: Canvas, e: GameEngine) {
        // Glass pedestals under each tray slot, lit in the piece's colour.
        for (i in 0 until GameEngine.TRAY) {
            val rr = slotRects[i]
            val pr = RectF(rr.left + 8 * d, rr.top + 10 * d, rr.right - 8 * d, rr.bottom - 6 * d)
            val pc = e.tray[i]?.let { blockColor(it.color) } ?: Color.WHITE
            val live = e.tray[i] != null && i != dragIndex
            paint.shader = LinearGradient(0f, pr.top, 0f, pr.bottom, 0x26FFFFFF, 0x0AFFFFFF, Shader.TileMode.CLAMP)
            c.drawRoundRect(pr, 22 * d, 22 * d, paint)
            if (live) {
                paint.shader = RadialGradient(pr.centerX(), pr.bottom, pr.width() * 0.7f, BlockPainter.withAlpha(pc, 115), BlockPainter.withAlpha(pc, 0), Shader.TileMode.CLAMP)
                c.drawRoundRect(pr, 22 * d, 22 * d, paint)
            }
            paint.shader = null
            strokePaint.shader = LinearGradient(0f, pr.top, 0f, pr.bottom, 0x66FFFFFF, if (live) BlockPainter.withAlpha(pc, 140) else 0x10FFFFFF, Shader.TileMode.CLAMP)
            strokePaint.strokeWidth = 1.2f * d; strokePaint.alpha = 255
            c.drawRoundRect(pr, 22 * d, 22 * d, strokePaint)
            strokePaint.shader = null
        }
        for (i in 0 until GameEngine.TRAY) {
            val p = e.tray[i] ?: continue
            val color = if (overT >= 0f) BlockPainter.GRAY else blockColor(p.color)
            val fits = e.fitsAnywhere(p)
            if (i == dragIndex) {
                val s = trayCell + (cell - trayCell) * dragScale
                val lift = (cell * 1.6f + p.rows * cell / 2f) * dragScale
                val ox = dragX - p.cols * s / 2f
                val oy = dragY - lift - p.rows * s / 2f
                paint.color = Color.BLACK; paint.alpha = 80
                for (cl in p.cells) c.drawRoundRect(ox + cl.c * s + 8 * d, oy + cl.r * s + 14 * d, ox + (cl.c + 1) * s + 8 * d, oy + (cl.r + 1) * s + 14 * d, s * 0.2f, s * 0.2f, paint)
                for (cl in p.cells) painter.draw(c, color, ox + cl.c * s, oy + cl.r * s, s, 1.05f)
                p.gem?.let { g -> painter.drawGem(c, ox + g.c * s + s / 2, oy + g.r * s + s / 2, s * 0.62f, time) }
                continue
            }
            val sp = spawnAnim[i]
            // Elastic pop-in, staggered per slot.
            val k = ((sp - i * 0.12f) / (1f - i * 0.12f)).coerceIn(0f, 1f)
            val ease = if (k >= 1f) 1f else 1f - (1f - k).let { it * it } * cos(k * 9f)
            val (bx, by) = trayPieceOrigin(i, p.rows, p.cols, trayCell)
            var ox = bx; var oy = by + (1f - k) * 90f * d
            val ra = returnAnim[i]
            if (ra > 0f) { ox += (returnFrom[i][0] - bx) * ra * ra; oy += (returnFrom[i][1] - by) * ra * ra }
            val hinted = hint?.trayIndex == i && dragIndex < 0
            val bob = sin(time * 2.2f + i * 1.3f) * 2.5f * d + if (hinted) sin(hintT * 6f) * 5f * d else 0f
            val alpha = if (fits || overT >= 0f) (255 * k).toInt() else (95 * k).toInt()
            if (armed == Armed.ROTATE) {
                strokePaint.color = theme.accent2; strokePaint.strokeWidth = 2 * d
                strokePaint.alpha = (120 + 100 * sin(time * 8f)).toInt().coerceIn(0, 255)
                val rr = slotRects[i]
                c.drawRoundRect(rr.left + 10 * d, rr.top + 8 * d, rr.right - 10 * d, rr.bottom - 8 * d, 18 * d, 18 * d, strokePaint)
            }
            for (cl in p.cells) painter.draw(c, color, ox + cl.c * trayCell, oy + cl.r * trayCell + bob, trayCell, ease.coerceIn(0f, 1.2f), alpha)
            p.gem?.let { g -> painter.drawGem(c, ox + g.c * trayCell + trayCell / 2, oy + g.r * trayCell + trayCell / 2 + bob, trayCell * 0.62f * ease.coerceIn(0f, 1.2f), time, alpha) }
        }
    }

    // --------------------------------------------------------------- input

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(ev: MotionEvent): Boolean {
        val e = engine ?: return false
        if (paused || overT >= 0f || intro < 0.6f) return true
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) { listener?.onInteraction(); hint = null }
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (armed == Armed.BOMB) {
                    val col = ((ev.x - cellLeft(0)) / cell).toInt()
                    val row = ((ev.y - cellTop(0)) / cell).toInt()
                    if (ev.x >= cellLeft(0) && ev.y >= cellTop(0) && row in 0 until GameEngine.SIZE && col in 0 until GameEngine.SIZE) detonate(row, col)
                    else armed = Armed.NONE
                    return true
                }
                val slot = slotRects.indexOfFirst { it.contains(ev.x, ev.y) }
                if (slot >= 0 && e.tray[slot] != null) {
                    if (armed == Armed.ROTATE) {
                        if (e.rotate(slot)) { spawnAnim[slot] = 0.5f; lastTray[slot] = e.tray[slot]; listener?.onRotated(); listener?.onStateChanged() }
                        armed = Armed.NONE
                        return true
                    }
                    dragIndex = slot
                    dragX = ev.x; dragY = ev.y
                    updateSnap(e)
                    listener?.onPickup()
                    parent?.requestDisallowInterceptTouchEvent(true)
                }
            }
            MotionEvent.ACTION_MOVE -> if (dragIndex >= 0) {
                dragX = ev.x; dragY = ev.y
                val oldR = snapR; val oldC = snapC
                updateSnap(e)
                if (hapticsEnabled && (snapR != oldR || snapC != oldC) && snapR >= 0) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (dragIndex >= 0) {
                val i = dragIndex
                dragX = ev.x; dragY = ev.y
                updateSnap(e)
                val r = snapR; val col = snapC
                dragIndex = -1
                previewRows = emptyList(); previewCols = emptyList()
                if (r >= 0 && ev.actionMasked == MotionEvent.ACTION_UP) {
                    val res = e.place(i, r, col)
                    if (res != null) { onPlacedFx(res); listener?.onPlaced(res, ::panOf); listener?.onStateChanged(); checkGameOver(); return true }
                }
                val p = e.tray[i]
                if (p != null) {
                    returnAnim[i] = 1f
                    returnFrom[i][0] = dragX - p.cols * trayCell / 2f
                    returnFrom[i][1] = dragY - (cell * 1.6f + p.rows * cell / 2f) - p.rows * trayCell / 2f
                }
                if (hypot(ev.x - slotRects[i].centerX(), ev.y - slotRects[i].centerY()) > cell) listener?.onInvalidDrop()
            }
        }
        return true
    }

    private fun updateSnap(e: GameEngine) {
        val p = e.tray[dragIndex] ?: return
        val lift = cell * 1.6f + p.rows * cell / 2f
        val cx = dragX; val cy = dragY - lift
        val c0 = ((cx - p.cols * cell / 2f - cellLeft(0)) / cell).roundToInt()
        val r0 = ((cy - p.rows * cell / 2f - cellTop(0)) / cell).roundToInt()
        // Magnetic snap: also try neighbours so near-misses still land.
        val candidates = listOf(r0 to c0, r0 - 1 to c0, r0 + 1 to c0, r0 to c0 - 1, r0 to c0 + 1)
        val hit = candidates.firstOrNull { (rr, cc) -> e.canPlace(p, rr, cc) }
        if (hit != null && (hit == (r0 to c0) || nearEnough(cx, cy, p.rows, p.cols, hit))) {
            snapR = hit.first; snapC = hit.second
            val (rows, cols) = e.previewClears(p, snapR, snapC)
            previewRows = rows; previewCols = cols
        } else {
            snapR = -1; snapC = -1
            previewRows = emptyList(); previewCols = emptyList()
        }
    }

    private fun nearEnough(cx: Float, cy: Float, rows: Int, cols: Int, rc: Pair<Int, Int>): Boolean {
        val tx = cellLeft(rc.second) + cols * cell / 2f
        val ty = cellTop(rc.first) + rows * cell / 2f
        return hypot(cx - tx, cy - ty) < cell * 0.85f
    }

    private fun onPlacedFx(res: PlaceResult) {
        for (cl in res.placed) {
            dropT[cl.r * GameEngine.SIZE + cl.c] = 0f
            fx.dust(cellLeft(cl.c) + cell / 2, cellTop(cl.r) + cell, Color.WHITE, cell)
        }
        punch = 0.3f
        ripple(res.placed.map { cellLeft(it.c) + cell / 2 }.average().toFloat(), res.placed.map { cellTop(it.r) + cell / 2 }.average().toFloat())
        if (res.lines == 0) return
        val center = (GameEngine.SIZE - 1) / 2f
        for ((cl, color) in res.clearedCells) {
            val distRow = if (cl.r in res.clearedRows) abs(cl.c - center) else Float.MAX_VALUE
            val distCol = if (cl.c in res.clearedCols) abs(cl.r - center) else Float.MAX_VALUE
            clearing += Clearing(cl.r, cl.c, color, 0f, 0.06f + min(distRow, distCol) * 0.03f)
        }
        gemFx(res.gems)
        if (res.feverStarted) {
            fx.text("FEVER ×2!", boardRect.centerX(), boardRect.top + boardRect.height() * 0.3f, 0xFFFFC93C.toInt(), true)
            fx.confetti(width.toFloat(), 0f, intArrayOf(0xFFFFD23D.toInt(), 0xFFFF7A2E.toInt(), 0xFFFFFFFF.toInt()), 90)
            flash = 1f; flashColor = 0xFFFFC93C.toInt(); slowmo = 0.4f
        }
        val tx = if (scoreTarget[0] >= 0) scoreTarget[0] else width / 2f
        val ty = if (scoreTarget[1] >= 0) scoreTarget[1] else 0f
        res.clearedCells.forEachIndexed { k, (cl, color) ->
            if (k % 3 == 0) fx.orb(cellLeft(cl.c) + cell / 2, cellTop(cl.r) + cell / 2, tx, ty, blockColor(color), k * 0.012f)
        }
        for (row in res.clearedRows) {
            fx.beam(true, cellTop(row) + cell / 2, cellLeft(0), cellLeft(GameEngine.SIZE), theme.accent)
            fx.wave(boardRect.centerX(), cellTop(row) + cell / 2, boardRect.width() * 0.75f, theme.accent)
        }
        for (col in res.clearedCols) {
            fx.beam(false, cellLeft(col) + cell / 2, cellTop(0), cellTop(GameEngine.SIZE), theme.accent2)
            fx.wave(cellLeft(col) + cell / 2, boardRect.centerY(), boardRect.width() * 0.75f, theme.accent2)
        }
        shake = min(1f, 0.25f + 0.17f * res.lines + 0.05f * res.combo)
        punch = min(1f, 0.6f + 0.15f * res.lines)
        flash = min(0.85f, 0.22f + 0.13f * res.lines); flashColor = theme.accent
        if (res.lines >= 3 || res.allClear) slowmo = 0.32f

        val cx = res.placed.map { cellLeft(it.c) + cell / 2 }.average().toFloat()
        val cy = res.placed.map { cellTop(it.r) }.average().toFloat()
        fx.text("+${res.points}", cx, cy, Color.WHITE, false)
        val praise = when {
            res.allClear -> "PERFECT!"
            res.lines >= 5 -> "UNREAL!"
            res.lines == 4 -> "AMAZING!"
            res.lines == 3 -> "GREAT!"
            res.lines == 2 -> "NICE!"
            res.combo >= 4 -> "ON FIRE!"
            else -> null
        }
        val midY = boardRect.top + boardRect.height() * 0.42f
        if (praise != null) fx.text(praise, boardRect.centerX(), midY, theme.accent2, true)
        if (res.combo >= 2) fx.text("COMBO ×${res.combo}", boardRect.centerX(), midY + 58f * d, if (res.combo >= 5) 0xFFFFB13D.toInt() else theme.accent, praise == null)
        if (res.allClear) {
            flash = 1f; flashColor = Color.WHITE
            fx.wave(boardRect.centerX(), boardRect.centerY(), boardRect.width() * 1.4f, Color.WHITE, 2f)
            fx.confetti(width.toFloat(), 0f, theme.blocks, 120)
        }
    }

    private fun gemFx(gems: List<com.vardheon.gridglow.game.Cell>) {
        val gx = if (gemTarget[0] >= 0) gemTarget[0] else width * 0.8f
        val gy = if (gemTarget[1] >= 0) gemTarget[1] else 0f
        gems.forEachIndexed { k, g ->
            val x = cellLeft(g.c) + cell / 2; val y = cellTop(g.r) + cell / 2
            fx.orb(x, y, gx, gy, 0xFF8FF3FF.toInt(), 0.1f + k * 0.08f)
            fx.burst(x, y, 0xFF8FF3FF.toInt(), 14, 420f * d, cell)
            fx.wave(x, y, cell * 1.6f, 0xFF8FF3FF.toInt(), 1.5f)
            fx.text("+💎", x, y - cell * 0.4f, 0xFF8FF3FF.toInt(), false)
        }
    }

    private fun detonate(row: Int, col: Int) {
        val e = engine ?: return
        val cleared = e.useBomb(row, col) ?: return
        gemFx(e.lastBombGems.toList())
        armed = Armed.NONE
        for ((cl, color) in cleared) clearing += Clearing(cl.r, cl.c, color, 0f, 0.05f + hypot((cl.r - row).toFloat(), (cl.c - col).toFloat()) * 0.05f)
        val x = cellLeft(col) + cell / 2; val y = cellTop(row) + cell / 2
        fx.burst(x, y, 0xFFFF7A3D.toInt(), 50, 760f * d, cell)
        repeat(18) { fx.flame(x + (Random.nextFloat() - 0.5f) * cell * 2, y + (Random.nextFloat() - 0.5f) * cell * 2, 0xFFFF8A2E.toInt(), cell * 0.4f) }
        fx.wave(x, y, cell * 4f, 0xFFFFB13D.toInt(), 2f)
        fx.wave(x, y, cell * 7f, Color.WHITE)
        shake = 1f; punch = 1f; flash = 0.85f; flashColor = 0xFFFF9A5A.toInt(); slowmo = 0.25f
        listener?.onBomb(cleared.size)
        listener?.onStateChanged()
    }

    /** Celebration text + bursts (achievements, level complete, new best). */
    fun celebrate(text: String, confetti: Boolean = false) {
        fx.text(text, width / 2f, boardRect.top + boardRect.height() * 0.22f, theme.accent, true)
        for (k in 0 until 4) fx.burst(width * (0.2f + 0.2f * k), boardRect.top, theme.blocks[k], 20, 520f * d, cell)
        if (confetti) fx.confetti(width.toFloat(), 0f, theme.blocks, 160)
    }
}
