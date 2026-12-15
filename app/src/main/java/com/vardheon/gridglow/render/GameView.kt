package com.vardheon.gridglow.render

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Camera
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.MotionEvent
import android.view.View
import com.vardheon.gridglow.game.Cell
import com.vardheon.gridglow.game.GameEngine
import com.vardheon.gridglow.game.GameMode
import com.vardheon.gridglow.game.PlaceResult
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * The game surface: board, tray, drag-and-drop, and all motion effects
 * (3D board tilt, spinning line clears, particles, shockwaves, screen shake).
 */
@SuppressLint("ViewConstructor")
class GameView(context: Context) : View(context), SensorEventListener {

    interface Listener {
        fun onPickup()
        fun onPlaced(result: PlaceResult)
        fun onInvalidDrop()
        fun onBomb(cleared: Int)
        fun onRotated()
        fun onStateChanged()
        fun onGameOver()
        fun onTick() {}
    }

    enum class Armed { NONE, BOMB, ROTATE }

    var listener: Listener? = null
    var engine: GameEngine? = null
        set(value) { field = value; resetVisuals(); invalidate() }
    var theme: GameTheme = Themes.NEON
        set(value) { field = value; painter.clear(); rebuildShaders(); invalidate() }
    var tiltEnabled = true
    var paused = false
    var armed = Armed.NONE
        set(value) { field = value; invalidate() }

    private val d = resources.displayMetrics.density
    private val painter = BlockPainter()
    private val fx = Effects(d)
    private val camera = Camera()
    private val matrix3d = Matrix()

    // Layout
    private val boardRect = RectF()
    private var cell = 0f
    private var trayCell = 0f
    private val slotRects = Array(GameEngine.TRAY) { RectF() }

    // Drag
    private var dragIndex = -1
    private var dragX = 0f
    private var dragY = 0f
    private var snapR = -1
    private var snapC = -1
    private var previewRows: List<Int> = emptyList()
    private var previewCols: List<Int> = emptyList()
    private var dragScale = 0f // eases from tray scale to board scale
    private val returnAnim = FloatArray(GameEngine.TRAY) // 1 -> 0 when piece flies home
    private val returnFrom = Array(GameEngine.TRAY) { floatArrayOf(0f, 0f) }
    private val spawnAnim = FloatArray(GameEngine.TRAY) { 1f } // 0 -> 1 entrance
    private val lastTray = arrayOfNulls<Any>(GameEngine.TRAY)

    // Board animations
    private class Clearing(val r: Int, val c: Int, val color: Int, var t: Float, val delay: Float)
    private val clearing = ArrayList<Clearing>()
    private val dropT = FloatArray(GameEngine.SIZE * GameEngine.SIZE) { 1f }
    private var shake = 0f
    private var flash = 0f
    private var flashColor = Color.WHITE
    private var intro = 0f
    private var overT = -1f // >=0 while game-over cascade plays
    private var overNotified = false
    private var time = 0f
    private var lastNanos = 0L

    // Tilt
    private var sensorTiltX = 0f
    private var sensorTiltY = 0f
    private var tiltX = 0f
    private var tiltY = 0f
    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager

    // Background
    private class Star(val x: Float, val y: Float, val z: Float, val phase: Float)
    private val stars = List(90) { Star(Random.nextFloat(), Random.nextFloat(), 0.3f + Random.nextFloat() * 0.7f, Random.nextFloat() * 6.28f) }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private var bgShader: Shader? = null

    var hapticsEnabled = true

    fun resetVisuals() {
        clearing.clear(); fx.particles.clear(); fx.texts.clear(); fx.waves.clear()
        dropT.fill(1f); overT = -1f; overNotified = false; intro = 0f
        dragIndex = -1; armed = Armed.NONE
        spawnAnim.fill(0f); returnAnim.fill(0f); lastTray.fill(null)
    }

    /** Called after a revive or external engine mutation. */
    fun refresh() {
        overT = -1f; overNotified = false
        val e = engine ?: return
        for (i in 0 until GameEngine.TRAY) if (e.tray[i] !== lastTray[i]) spawnAnim[i] = 0f
        flash = 0.6f; flashColor = theme.accent
        fx.wave(boardRect.centerX(), boardRect.centerY(), boardRect.width() * 0.8f, theme.accent)
        invalidate()
    }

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
        // Gravity x/y -> small rotation angles.
        sensorTiltY = (-e.values[0] / 9.81f * 9f).coerceIn(-7f, 7f)
        sensorTiltX = ((e.values[1] - 6.5f) / 9.81f * 9f).coerceIn(-7f, 7f)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        val margin = 14f * d
        val trayH = h * 0.22f
        val boardSize = min(w - margin * 2, h - trayH - margin * 2)
        val left = (w - boardSize) / 2f
        val top = ((h - trayH) - boardSize) / 2f
        boardRect.set(left, top, left + boardSize, top + boardSize)
        val inner = boardSize - 2 * 8f * d
        cell = inner / GameEngine.SIZE
        trayCell = min(cell * 0.58f, trayH / 5.6f)
        val slotW = w / 3f
        for (i in 0 until GameEngine.TRAY) {
            slotRects[i].set(slotW * i, h - trayH, slotW * (i + 1), h.toFloat() - 6f * d)
        }
        painter.clear()
        rebuildShaders()
    }

    private fun rebuildShaders() {
        if (height == 0) return
        bgShader = LinearGradient(0f, 0f, 0f, height.toFloat(), theme.bgTop, theme.bgBottom, Shader.TileMode.CLAMP)
    }

    private fun cellLeft(c: Int) = boardRect.left + 8f * d + c * cell
    private fun cellTop(r: Int) = boardRect.top + 8f * d + r * cell

    // ---------------------------------------------------------------- loop

    override fun onDraw(canvas: Canvas) {
        val now = System.nanoTime()
        val dt = if (lastNanos == 0L) 0.016f else ((now - lastNanos) / 1e9f).coerceIn(0f, 0.05f)
        lastNanos = now
        update(dt)
        render(canvas)
        postInvalidateOnAnimation()
    }

    private fun update(dt: Float) {
        time += dt
        intro = (intro + dt / 0.9f).coerceAtMost(1f)
        val e = engine
        val wantTilt = tiltEnabled && dragIndex < 0
        tiltX += ((if (wantTilt) sensorTiltX else 0f) - tiltX) * min(1f, dt * 6f)
        tiltY += ((if (wantTilt) sensorTiltY else 0f) - tiltY) * min(1f, dt * 6f)
        shake = (shake - dt * 2.5f).coerceAtLeast(0f)
        flash = (flash - dt * 2.2f).coerceAtLeast(0f)
        for (i in dropT.indices) if (dropT[i] < 1f) dropT[i] = (dropT[i] + dt / 0.28f).coerceAtMost(1f)
        clearing.removeAll { it.t += dt; it.t > it.delay + 0.55f }
        for (i in 0 until GameEngine.TRAY) {
            if (returnAnim[i] > 0f) returnAnim[i] = (returnAnim[i] - dt / 0.22f).coerceAtLeast(0f)
            if (spawnAnim[i] < 1f) spawnAnim[i] = (spawnAnim[i] + dt / 0.45f).coerceAtMost(1f)
        }
        val targetScale = if (dragIndex >= 0) 1f else 0f
        dragScale += (targetScale - dragScale) * min(1f, dt * 18f)
        fx.update(dt)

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
                overT += dt
                if (overT > 1.3f && !overNotified) { overNotified = true; listener?.onGameOver() }
            }
        }
    }

    fun checkGameOver() {
        val e = engine ?: return
        if (overT < 0f && !e.hasAnyMove()) startGameOver()
    }

    private fun startGameOver() {
        if (overT >= 0f) return
        overT = 0f; overNotified = false
        shake = 0.4f
        dragIndex = -1
    }

    private fun render(c: Canvas) {
        val e = engine
        // Background (solid base first, then gradient)
        c.drawColor(theme.bgBottom)
        paint.shader = bgShader
        c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        paint.shader = null
        drawNebula(c)
        drawStars(c)

        // Screen shake
        c.save()
        if (shake > 0f) {
            val s = shake * shake * 22f * d
            c.translate((Random.nextFloat() - 0.5f) * s, (Random.nextFloat() - 0.5f) * s)
        }

        // 3D board transform (tilt + intro flip)
        c.save()
        val introEase = 1f - (1f - intro).let { it * it * it }
        camera.save()
        camera.setLocation(0f, 0f, -14f)
        camera.rotateX(tiltX + (1f - introEase) * 70f)
        camera.rotateY(tiltY)
        camera.getMatrix(matrix3d)
        camera.restore()
        matrix3d.preTranslate(-boardRect.centerX(), -boardRect.centerY())
        matrix3d.postTranslate(boardRect.centerX(), boardRect.centerY())
        c.concat(matrix3d)
        val boardAlpha = (introEase * 255).toInt()
        drawBoard(c, boardAlpha)
        if (e != null) {
            drawBlocks(c, e)
            drawPreview(c, e)
            drawClearing(c)
        }
        c.restore()

        if (e != null) drawTray(c, e)
        fx.draw(c)
        c.restore()

        if (flash > 0f) {
            paint.color = flashColor
            paint.alpha = (flash * flash * 120).toInt()
            c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        }
        if (armed != Armed.NONE) drawArmedHint(c)
    }

    private fun drawNebula(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        val px = tiltY * 3f * d; val py = tiltX * 3f * d
        fun blob(cx: Float, cy: Float, r: Float, color: Int) {
            paint.shader = RadialGradient(cx, cy, r, BlockPainter.withAlpha(color, 55), BlockPainter.withAlpha(color, 0), Shader.TileMode.CLAMP)
            c.drawCircle(cx, cy, r, paint)
        }
        blob(w * (0.2f + 0.08f * sin(time * 0.13f)) + px, h * 0.25f + py, w * 0.8f, theme.accent)
        blob(w * (0.85f + 0.06f * sin(time * 0.17f + 2f)) - px, h * 0.7f - py, w * 0.9f, theme.accent2)
        paint.shader = null
    }

    private fun drawStars(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        paint.color = Color.WHITE
        for (s in stars) {
            val tw = 0.45f + 0.55f * sin(time * (1.2f + s.z) + s.phase).let { it * it }
            paint.alpha = (tw * 200 * s.z).toInt()
            val x = (s.x * w + tiltY * 6f * d * s.z + time * 4f * d * s.z) % w
            val y = s.y * h + tiltX * 6f * d * s.z
            c.drawCircle(x, y, (0.6f + 1.4f * s.z) * d, paint)
        }
    }

    private fun drawBoard(c: Canvas, alpha: Int) {
        val r = 20f * d
        // Drop shadow
        paint.color = Color.BLACK; paint.alpha = alpha * 90 / 255
        c.drawRoundRect(boardRect.left + 4 * d, boardRect.top + 12 * d, boardRect.right + 4 * d, boardRect.bottom + 16 * d, r, r, paint)
        // Body
        paint.shader = LinearGradient(0f, boardRect.top, 0f, boardRect.bottom,
            BlockPainter.tint(theme.board, 0.08f), BlockPainter.shade(theme.board, 0.7f), Shader.TileMode.CLAMP)
        paint.alpha = alpha
        c.drawRoundRect(boardRect, r, r, paint)
        paint.shader = null

        // Neon frame with a rotating sweep and soft glow passes.
        val sweep = SweepGradient(boardRect.centerX(), boardRect.centerY(),
            intArrayOf(theme.accent, theme.accent2, theme.accent, theme.accent2, theme.accent), null)
        val m = Matrix(); m.setRotate(time * 40f, boardRect.centerX(), boardRect.centerY()); sweep.setLocalMatrix(m)
        strokePaint.shader = sweep
        for (i in 3 downTo 0) {
            strokePaint.strokeWidth = (2f + i * 5f) * d
            strokePaint.alpha = if (i == 0) alpha else alpha * (40 - i * 10) / 255
            c.drawRoundRect(boardRect, r, r, strokePaint)
        }
        strokePaint.shader = null

        // Recessed slots
        val gap = cell * 0.07f
        for (rr in 0 until GameEngine.SIZE) for (cc in 0 until GameEngine.SIZE) {
            val x = cellLeft(cc) + gap; val y = cellTop(rr) + gap
            val s = cell - gap * 2
            paint.color = theme.slot; paint.alpha = alpha
            c.drawRoundRect(x, y, x + s, y + s, s * 0.18f, s * 0.18f, paint)
            paint.color = Color.BLACK; paint.alpha = alpha * 60 / 255
            c.drawRoundRect(x, y, x + s, y + s * 0.18f, s * 0.18f, s * 0.18f, paint)
        }
    }

    private fun blockColor(idx: Int) = theme.blocks[idx.mod(theme.blocks.size)]

    private fun drawBlocks(c: Canvas, e: GameEngine) {
        val pulse = 0.5f + 0.5f * sin(time * 10f)
        for (r in 0 until GameEngine.SIZE) for (col in 0 until GameEngine.SIZE) {
            val v = e.cell(r, col)
            if (v == 0) continue
            var color = blockColor(v - 1)
            if (overT >= 0f) {
                val k = ((overT * 9f - r) / 1.5f).coerceIn(0f, 1f)
                if (k > 0.5f) color = BlockPainter.GRAY
            }
            val t = dropT[r * GameEngine.SIZE + col]
            val scale = if (t < 1f) 1f + 0.25f * (1f - t) * kotlin.math.cos(t * 9.42f) else 1f
            val highlight = (r in previewRows || col in previewCols)
            painter.draw(c, color, cellLeft(col), cellTop(r), cell, scale.coerceIn(0.6f, 1.3f))
            if (highlight) {
                paint.color = Color.WHITE; paint.alpha = (60 + 90 * pulse).toInt()
                val g = cell * 0.1f
                c.drawRoundRect(cellLeft(col) + g, cellTop(r) + g, cellLeft(col) + cell - g, cellTop(r) + cell - g, cell * 0.16f, cell * 0.16f, paint)
            }
        }
    }

    private fun drawPreview(c: Canvas, e: GameEngine) {
        val i = dragIndex
        if (i < 0 || snapR < 0) return
        val p = e.tray[i] ?: return
        // Glow bars across rows/cols about to clear.
        val pulse = 0.5f + 0.5f * sin(time * 10f)
        paint.color = theme.accent
        for (row in previewRows) {
            paint.alpha = (40 + 50 * pulse).toInt()
            c.drawRoundRect(cellLeft(0), cellTop(row), cellLeft(GameEngine.SIZE), cellTop(row) + cell, cell * 0.2f, cell * 0.2f, paint)
        }
        for (col in previewCols) {
            paint.alpha = (40 + 50 * pulse).toInt()
            c.drawRoundRect(cellLeft(col), cellTop(0), cellLeft(col) + cell, cellTop(GameEngine.SIZE), cell * 0.2f, cell * 0.2f, paint)
        }
        val color = blockColor(p.color)
        for (cl in p.cells) painter.draw(c, color, cellLeft(snapC + cl.c), cellTop(snapR + cl.r), cell, 0.92f, 95, false)
    }

    private fun drawClearing(c: Canvas) {
        for (b in clearing) {
            val t = ((b.t - b.delay) / 0.55f)
            if (t < 0f) {
                painter.draw(c, blockColor(b.color), cellLeft(b.c), cellTop(b.r), cell)
                continue
            }
            val x = cellLeft(b.c); val y = cellTop(b.r)
            val cx = x + cell / 2; val cy = y + cell / 2
            c.save()
            camera.save()
            camera.rotateY(t * 200f)
            camera.rotateX(t * 90f)
            camera.getMatrix(matrix3d)
            camera.restore()
            matrix3d.preTranslate(-cx, -cy); matrix3d.postTranslate(cx, cy - t * t * cell * 0.8f)
            c.concat(matrix3d)
            val scale = 1f + 0.25f * sin(t * 3.14f) - t * 0.7f
            val col = if (t < 0.25f) BlockPainter.tint(blockColor(b.color), 0.7f) else blockColor(b.color)
            painter.draw(c, col, x, y, cell, scale.coerceAtLeast(0.05f), ((1f - t) * 255).toInt().coerceIn(0, 255))
            c.restore()
        }
    }

    private fun trayPieceOrigin(i: Int, rows: Int, cols: Int, s: Float): Pair<Float, Float> {
        val rect = slotRects[i]
        return (rect.centerX() - cols * s / 2f) to (rect.centerY() - rows * s / 2f)
    }

    private fun drawTray(c: Canvas, e: GameEngine) {
        for (i in 0 until GameEngine.TRAY) {
            val p = e.tray[i] ?: continue
            val color = if (overT >= 0f) BlockPainter.GRAY else blockColor(p.color)
            val fits = e.fitsAnywhere(p)
            if (i == dragIndex) {
                val s = trayCell + (cell - trayCell) * dragScale
                val lift = (cell * 1.6f + p.rows * cell / 2f) * dragScale
                val ox = dragX - p.cols * s / 2f
                val oy = dragY - lift - p.rows * s / 2f
                // Shadow under the dragged piece
                paint.color = Color.BLACK; paint.alpha = 70
                for (cl in p.cells) c.drawRoundRect(ox + cl.c * s + 6 * d, oy + cl.r * s + 10 * d, ox + (cl.c + 1) * s + 6 * d, oy + (cl.r + 1) * s + 10 * d, s * 0.2f, s * 0.2f, paint)
                for (cl in p.cells) painter.draw(c, color, ox + cl.c * s, oy + cl.r * s, s, 1.04f)
                continue
            }
            val sp = spawnAnim[i]
            val ease = 1f - (1f - sp).let { it * it * it }
            val (bx, by) = trayPieceOrigin(i, p.rows, p.cols, trayCell)
            var ox = bx; var oy = by + (1f - ease) * 120f * d
            val ra = returnAnim[i]
            if (ra > 0f) { ox += (returnFrom[i][0] - bx) * ra * ra; oy += (returnFrom[i][1] - by) * ra * ra }
            val bob = sin(time * 2.2f + i * 1.3f) * 2.5f * d
            val alpha = if (fits || overT >= 0f) (255 * ease).toInt() else (110 * ease).toInt()
            val rotHint = armed == Armed.ROTATE
            if (rotHint) {
                strokePaint.color = theme.accent2; strokePaint.strokeWidth = 2 * d
                strokePaint.alpha = (120 + 100 * sin(time * 8f)).toInt().coerceIn(0, 255)
                val rr = slotRects[i]
                c.drawRoundRect(rr.left + 10 * d, rr.top + 6 * d, rr.right - 10 * d, rr.bottom - 6 * d, 16 * d, 16 * d, strokePaint)
            }
            for (cl in p.cells) painter.draw(c, color, ox + cl.c * trayCell, oy + cl.r * trayCell + bob, trayCell, ease, alpha)
        }
    }

    private fun drawArmedHint(c: Canvas) {
        paint.color = if (armed == Armed.BOMB) 0xFFFF5A5A.toInt() else theme.accent2
        val a = 0.5f + 0.5f * sin(time * 6f)
        strokePaint.color = paint.color
        strokePaint.alpha = (90 + 120 * a).toInt()
        strokePaint.strokeWidth = 4 * d
        if (armed == Armed.BOMB) c.drawRoundRect(boardRect, 20 * d, 20 * d, strokePaint)
    }

    // --------------------------------------------------------------- input

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(ev: MotionEvent): Boolean {
        val e = engine ?: return false
        if (paused || overT >= 0f || intro < 0.6f) return true
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (armed == Armed.BOMB) {
                    val col = ((ev.x - cellLeft(0)) / cell).toInt()
                    val row = ((ev.y - cellTop(0)) / cell).toInt()
                    if (ev.x >= cellLeft(0) && ev.y >= cellTop(0) && row in 0 until GameEngine.SIZE && col in 0 until GameEngine.SIZE) {
                        detonate(row, col)
                    } else armed = Armed.NONE
                    return true
                }
                val slot = slotRects.indexOfFirst { it.contains(ev.x, ev.y) }
                if (slot >= 0 && e.tray[slot] != null) {
                    if (armed == Armed.ROTATE) {
                        if (e.rotate(slot)) { spawnAnim[slot] = 0.4f; lastTray[slot] = e.tray[slot]; listener?.onRotated(); listener?.onStateChanged() }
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
                if (hapticsEnabled && (snapR != oldR || snapC != oldC) && snapR >= 0) performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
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
                    if (res != null) { onPlacedFx(res); listener?.onPlaced(res); listener?.onStateChanged(); checkGameOver(); return true }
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
        if (e.canPlace(p, r0, c0)) {
            snapR = r0; snapC = c0
            val (rows, cols) = e.previewClears(p, r0, c0)
            previewRows = rows; previewCols = cols
        } else {
            snapR = -1; snapC = -1
            previewRows = emptyList(); previewCols = emptyList()
        }
    }

    private fun onPlacedFx(res: PlaceResult) {
        for (cl in res.placed) dropT[cl.r * GameEngine.SIZE + cl.c] = 0f
        if (res.lines == 0) return
        // Stagger the spin-out from the centre of each cleared line.
        val center = (GameEngine.SIZE - 1) / 2f
        for ((cl, color) in res.clearedCells) {
            val distRow = if (cl.r in res.clearedRows) abs(cl.c - center) else Float.MAX_VALUE
            val distCol = if (cl.c in res.clearedCols) abs(cl.r - center) else Float.MAX_VALUE
            val delay = min(distRow, distCol) * 0.035f
            clearing += Clearing(cl.r, cl.c, color, 0f, delay)
            val x = cellLeft(cl.c) + cell / 2; val y = cellTop(cl.r) + cell / 2
            fx.burst(x, y, blockColor(color), 7 + res.combo, 320f * d * (1f + res.lines * 0.15f), cell)
        }
        for (row in res.clearedRows) fx.wave(boardRect.centerX(), cellTop(row) + cell / 2, boardRect.width() * 0.7f, theme.accent)
        for (col in res.clearedCols) fx.wave(cellLeft(col) + cell / 2, boardRect.centerY(), boardRect.width() * 0.7f, theme.accent2)
        shake = min(1f, 0.25f + 0.15f * res.lines + 0.05f * res.combo)
        flash = min(0.9f, 0.25f + 0.12f * res.lines); flashColor = theme.accent

        val cx = res.placed.map { cellLeft(it.c) + cell / 2 }.average().toFloat()
        val cy = res.placed.map { cellTop(it.r) }.average().toFloat()
        fx.text("+${res.points}", cx, cy, Color.WHITE, false)
        val praise = when {
            res.allClear -> "PERFECT CLEAR!"
            res.lines >= 5 -> "UNREAL!"
            res.lines == 4 -> "AMAZING!"
            res.lines == 3 -> "GREAT!"
            res.lines == 2 -> "NICE!"
            else -> null
        }
        val midY = boardRect.top + boardRect.height() * 0.42f
        if (praise != null) fx.text(praise, boardRect.centerX(), midY, theme.accent2, true)
        if (res.combo >= 2) fx.text("COMBO x${res.combo}", boardRect.centerX(), midY + 56f * d, theme.accent, praise == null)
        if (res.allClear) { flash = 1f; flashColor = Color.WHITE; fx.wave(boardRect.centerX(), boardRect.centerY(), boardRect.width() * 1.4f, Color.WHITE) }
    }

    private fun detonate(row: Int, col: Int) {
        val e = engine ?: return
        val cleared = e.useBomb(row, col) ?: return
        armed = Armed.NONE
        for ((cl, color) in cleared) {
            clearing += Clearing(cl.r, cl.c, color, 0f, hypot((cl.r - row).toFloat(), (cl.c - col).toFloat()) * 0.04f)
            fx.burst(cellLeft(cl.c) + cell / 2, cellTop(cl.r) + cell / 2, blockColor(color), 10, 480f * d, cell)
        }
        val x = cellLeft(col) + cell / 2; val y = cellTop(row) + cell / 2
        fx.burst(x, y, 0xFFFF7A3D.toInt(), 40, 700f * d, cell)
        fx.wave(x, y, cell * 4f, 0xFFFFB13D.toInt())
        fx.wave(x, y, cell * 6f, Color.WHITE)
        shake = 1f; flash = 0.8f; flashColor = 0xFFFF9A5A.toInt()
        listener?.onBomb(cleared.size)
        listener?.onStateChanged()
    }

    /** Small celebration for achievements, new records, etc. */
    fun celebrate(text: String) {
        fx.text(text, width / 2f, boardRect.top + boardRect.height() * 0.2f, theme.accent, true)
        for (k in 0 until 4) fx.burst(width * (0.2f + 0.2f * k), boardRect.top, theme.blocks[k], 18, 500f * d, cell)
    }
}
