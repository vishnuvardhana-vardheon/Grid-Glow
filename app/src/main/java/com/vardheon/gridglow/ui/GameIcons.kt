package com.vardheon.gridglow.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import kotlin.math.cos
import kotlin.math.sin

/**
 * Vector icon set drawn in code: crisp at any size and identical on every phone
 * (no reliance on how a device renders emoji).
 */
enum class GameIcon {
    PLAY, SHOP, WHEEL, TROPHY, MEDAL, GEAR, GIFT, TARGET, CHEST, MAP, BOLT, CALENDAR, CROWN,
    BOMB, UNDO, ROTATE, SHUFFLE, BULB, GEM, SOUND_ON, SOUND_OFF, MUSIC, BACK, HOME, RESTART, PAUSE,
    LOCK, STAR, CHECK, VIDEO, PALETTE, USER, COIN_PLUS, CLOSE, FIRE, BLOCKS,
}

@Composable
fun GameIconView(icon: GameIcon, size: Dp, modifier: Modifier = Modifier, tint: Color = Color.White, shadow: Boolean = true) {
    Canvas(modifier.size(size)) {
        if (shadow) {
            drawContext.transform.translate(0f, this.size.width * 0.05f)
            drawIcon(icon, Color.Black.copy(alpha = 0.3f))
            drawContext.transform.translate(0f, -this.size.width * 0.05f)
        }
        drawIcon(icon, tint)
    }
}

fun DrawScope.drawIcon(icon: GameIcon, c: Color) {
    val w = size.width
    fun o(x: Float, y: Float) = Offset(x * w, y * w)
    fun sz(x: Float, y: Float) = Size(x * w, y * w)
    val line = Stroke(w * 0.09f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val thin = Stroke(w * 0.065f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val dark = Color.Black.copy(alpha = 0.35f)
    fun path(vararg pts: Float, close: Boolean = true) = Path().apply {
        moveTo(pts[0] * w, pts[1] * w); var i = 2
        while (i < pts.size) { lineTo(pts[i] * w, pts[i + 1] * w); i += 2 }
        if (close) close()
    }
    fun star(cx: Float, cy: Float, r: Float, inner: Float = 0.45f) = Path().apply {
        for (i in 0 until 10) {
            val a = Math.toRadians(-90.0 + i * 36.0)
            val rr = if (i % 2 == 0) r else r * inner
            val x = (cx + rr * cos(a).toFloat()) * w; val y = (cy + rr * sin(a).toFloat()) * w
            if (i == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }
    when (icon) {
        GameIcon.PLAY -> drawPath(path(0.3f, 0.14f, 0.86f, 0.5f, 0.3f, 0.86f), c)
        GameIcon.SHOP -> {
            drawArc(c, 180f, 180f, false, o(0.32f, 0.08f), sz(0.36f, 0.4f), style = line)
            drawPath(path(0.14f, 0.32f, 0.86f, 0.32f, 0.92f, 0.9f, 0.08f, 0.9f), c)
            drawCircle(dark, 0.045f * w, o(0.35f, 0.46f)); drawCircle(dark, 0.045f * w, o(0.65f, 0.46f))
        }
        GameIcon.WHEEL -> {
            drawCircle(c, 0.4f * w, o(0.5f, 0.54f), style = line)
            for (i in 0 until 8) {
                val a = Math.toRadians(i * 45.0 + 22.5)
                drawLine(c, o(0.5f, 0.54f), o(0.5f + 0.36f * cos(a).toFloat(), 0.54f + 0.36f * sin(a).toFloat()), w * 0.055f, StrokeCap.Round)
            }
            drawCircle(c, 0.11f * w, o(0.5f, 0.54f))
            drawPath(path(0.38f, 0.0f, 0.62f, 0.0f, 0.5f, 0.2f), c)
        }
        GameIcon.TROPHY -> {
            val cup = Path().apply {
                moveTo(0.24f * w, 0.1f * w); lineTo(0.76f * w, 0.1f * w); lineTo(0.72f * w, 0.4f * w)
                quadraticTo(0.66f * w, 0.62f * w, 0.5f * w, 0.63f * w); quadraticTo(0.34f * w, 0.62f * w, 0.28f * w, 0.4f * w); close()
            }
            drawPath(cup, c)
            drawArc(c, 90f, 180f, false, o(0.08f, 0.16f), sz(0.24f, 0.26f), style = line)
            drawArc(c, 270f, 180f, false, o(0.68f, 0.16f), sz(0.24f, 0.26f), style = line)
            drawRect(c, o(0.45f, 0.6f), sz(0.1f, 0.16f))
            drawRoundRect(c, o(0.27f, 0.76f), sz(0.46f, 0.13f), CornerRadius(0.04f * w))
            drawPath(star(0.5f, 0.32f, 0.11f), dark)
        }
        GameIcon.MEDAL -> {
            drawPath(path(0.3f, 0.04f, 0.44f, 0.04f, 0.56f, 0.38f, 0.42f, 0.42f), c)
            drawPath(path(0.7f, 0.04f, 0.56f, 0.04f, 0.44f, 0.38f, 0.58f, 0.42f), c.copy(alpha = c.alpha * 0.8f))
            drawCircle(c, 0.28f * w, o(0.5f, 0.64f))
            drawPath(star(0.5f, 0.64f, 0.16f), dark)
        }
        GameIcon.GEAR -> {
            for (i in 0 until 8) {
                val a = Math.toRadians(i * 45.0)
                drawRoundRect(c, o(0.5f + 0.34f * cos(a).toFloat() - 0.09f, 0.5f + 0.34f * sin(a).toFloat() - 0.09f), sz(0.18f, 0.18f), CornerRadius(0.04f * w))
            }
            drawCircle(c, 0.33f * w, o(0.5f, 0.5f))
            drawCircle(dark, 0.13f * w, o(0.5f, 0.5f))
        }
        GameIcon.GIFT -> {
            drawRoundRect(c, o(0.14f, 0.44f), sz(0.72f, 0.46f), CornerRadius(0.06f * w))
            drawRoundRect(c, o(0.08f, 0.29f), sz(0.84f, 0.17f), CornerRadius(0.05f * w))
            drawRect(dark, o(0.45f, 0.29f), sz(0.1f, 0.61f))
            drawOval(c, o(0.22f, 0.08f), sz(0.28f, 0.22f), style = line)
            drawOval(c, o(0.5f, 0.08f), sz(0.28f, 0.22f), style = line)
        }
        GameIcon.TARGET -> {
            drawCircle(c, 0.4f * w, o(0.46f, 0.54f), style = line)
            drawCircle(c, 0.22f * w, o(0.46f, 0.54f), style = line)
            drawCircle(c, 0.08f * w, o(0.46f, 0.54f))
            drawLine(c, o(0.46f, 0.54f), o(0.86f, 0.14f), line.width, StrokeCap.Round)
            drawPath(path(0.86f, 0.14f, 0.98f, 0.02f, 0.98f, 0.18f, 0.82f, 0.18f), c)
        }
        GameIcon.CHEST -> {
            drawRoundRect(c, o(0.1f, 0.42f), sz(0.8f, 0.46f), CornerRadius(0.06f * w))
            drawRoundRect(c, o(0.1f, 0.14f), sz(0.8f, 0.3f), CornerRadius(0.18f * w, 0.18f * w))
            drawRect(dark, o(0.1f, 0.42f), sz(0.8f, 0.06f))
            drawRect(dark, o(0.26f, 0.14f), sz(0.07f, 0.74f)); drawRect(dark, o(0.67f, 0.14f), sz(0.07f, 0.74f))
            drawRoundRect(Color(0xFFFFE07A), o(0.42f, 0.4f), sz(0.16f, 0.18f), CornerRadius(0.04f * w))
        }
        GameIcon.MAP -> {
            drawPath(path(0.08f, 0.2f, 0.36f, 0.1f, 0.64f, 0.2f, 0.92f, 0.1f, 0.92f, 0.8f, 0.64f, 0.9f, 0.36f, 0.8f, 0.08f, 0.9f), c)
            drawLine(dark, o(0.36f, 0.1f), o(0.36f, 0.8f), w * 0.035f); drawLine(dark, o(0.64f, 0.2f), o(0.64f, 0.9f), w * 0.035f)
            val route = Path().apply { moveTo(0.18f * w, 0.72f * w); quadraticTo(0.4f * w, 0.4f * w, 0.56f * w, 0.62f * w); quadraticTo(0.7f * w, 0.8f * w, 0.8f * w, 0.36f * w) }
            drawPath(route, Color(0xFFFF4D6D), style = Stroke(w * 0.05f, cap = StrokeCap.Round, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(w * 0.06f, w * 0.05f))))
            drawCircle(Color(0xFFFF4D6D), 0.06f * w, o(0.8f, 0.34f))
        }
        GameIcon.BOLT -> drawPath(path(0.58f, 0.04f, 0.18f, 0.56f, 0.46f, 0.56f, 0.38f, 0.96f, 0.82f, 0.4f, 0.54f, 0.4f), c)
        GameIcon.CALENDAR -> {
            drawRoundRect(c, o(0.1f, 0.18f), sz(0.8f, 0.72f), CornerRadius(0.1f * w))
            drawRect(Color(0xFFFF4D6D), o(0.1f, 0.18f), sz(0.8f, 0.2f))
            drawRoundRect(c, o(0.26f, 0.06f), sz(0.08f, 0.2f), CornerRadius(0.04f * w)); drawRoundRect(c, o(0.66f, 0.06f), sz(0.08f, 0.2f), CornerRadius(0.04f * w))
            for (r in 0 until 2) for (k in 0 until 3) drawRoundRect(dark, o(0.22f + k * 0.2f, 0.48f + r * 0.18f), sz(0.14f, 0.12f), CornerRadius(0.03f * w))
        }
        GameIcon.CROWN -> {
            drawPath(path(0.08f, 0.32f, 0.3f, 0.52f, 0.5f, 0.18f, 0.7f, 0.52f, 0.92f, 0.32f, 0.84f, 0.78f, 0.16f, 0.78f), c)
            drawRoundRect(c, o(0.16f, 0.8f), sz(0.68f, 0.1f), CornerRadius(0.04f * w))
            drawCircle(dark, 0.05f * w, o(0.5f, 0.6f))
        }
        GameIcon.BOMB -> {
            drawCircle(c, 0.34f * w, o(0.45f, 0.6f))
            drawRoundRect(c, o(0.56f, 0.2f), sz(0.18f, 0.16f), CornerRadius(0.03f * w))
            drawPath(Path().apply { moveTo(0.68f * w, 0.2f * w); quadraticTo(0.74f * w, 0.04f * w, 0.88f * w, 0.1f * w) }, c, style = thin)
            drawPath(star(0.9f, 0.1f, 0.09f), Color(0xFFFFD23D))
            drawCircle(Color.White.copy(alpha = 0.45f), 0.07f * w, o(0.34f, 0.5f))
        }
        GameIcon.UNDO -> {
            drawArc(c, 200f, 250f, false, o(0.16f, 0.22f), sz(0.66f, 0.66f), style = line)
            drawPath(path(0.06f, 0.36f, 0.34f, 0.24f, 0.3f, 0.56f), c)
        }
        GameIcon.RESTART -> {
            drawArc(c, -60f, 300f, false, o(0.16f, 0.16f), sz(0.68f, 0.68f), style = line)
            drawPath(path(0.62f, 0.04f, 0.9f, 0.2f, 0.6f, 0.34f), c)
        }
        GameIcon.ROTATE -> {
            drawArc(c, 20f, 290f, false, o(0.14f, 0.14f), sz(0.72f, 0.72f), style = line)
            drawPath(path(0.92f, 0.46f, 0.74f, 0.66f, 0.98f, 0.72f), c)
            drawRoundRect(c, o(0.38f, 0.38f), sz(0.24f, 0.24f), CornerRadius(0.05f * w))
        }
        GameIcon.SHUFFLE -> {
            drawLine(c, o(0.1f, 0.28f), o(0.36f, 0.28f), line.width, StrokeCap.Round)
            drawPath(Path().apply { moveTo(0.36f * w, 0.28f * w); cubicTo(0.6f * w, 0.28f * w, 0.5f * w, 0.72f * w, 0.78f * w, 0.72f * w) }, c, style = line)
            drawLine(c, o(0.1f, 0.72f), o(0.36f, 0.72f), line.width, StrokeCap.Round)
            drawPath(Path().apply { moveTo(0.36f * w, 0.72f * w); cubicTo(0.6f * w, 0.72f * w, 0.5f * w, 0.28f * w, 0.78f * w, 0.28f * w) }, c, style = line)
            drawPath(path(0.76f, 0.14f, 0.96f, 0.28f, 0.76f, 0.42f), c); drawPath(path(0.76f, 0.58f, 0.96f, 0.72f, 0.76f, 0.86f), c)
        }
        GameIcon.BULB -> {
            drawCircle(c, 0.3f * w, o(0.5f, 0.4f))
            drawPath(path(0.32f, 0.52f, 0.68f, 0.52f, 0.62f, 0.72f, 0.38f, 0.72f), c)
            drawRoundRect(c, o(0.37f, 0.75f), sz(0.26f, 0.07f), CornerRadius(0.03f * w)); drawRoundRect(c, o(0.4f, 0.85f), sz(0.2f, 0.07f), CornerRadius(0.03f * w))
            drawCircle(Color.White.copy(alpha = 0.5f), 0.07f * w, o(0.4f, 0.32f))
        }
        GameIcon.GEM -> {
            drawPath(path(0.24f, 0.14f, 0.76f, 0.14f, 0.94f, 0.38f, 0.5f, 0.92f, 0.06f, 0.38f), c)
            drawPath(path(0.06f, 0.38f, 0.94f, 0.38f, 0.5f, 0.92f), dark.copy(alpha = 0.18f))
            drawLine(dark, o(0.06f, 0.38f), o(0.94f, 0.38f), w * 0.035f)
            drawPath(path(0.3f, 0.38f, 0.5f, 0.14f, 0.7f, 0.38f, 0.5f, 0.92f), Color.White.copy(alpha = 0.25f))
        }
        GameIcon.SOUND_ON, GameIcon.SOUND_OFF -> {
            drawPath(path(0.08f, 0.36f, 0.28f, 0.36f, 0.52f, 0.14f, 0.52f, 0.86f, 0.28f, 0.64f, 0.08f, 0.64f), c)
            if (icon == GameIcon.SOUND_ON) {
                drawArc(c, -45f, 90f, false, o(0.46f, 0.3f), sz(0.26f, 0.4f), style = thin)
                drawArc(c, -50f, 100f, false, o(0.44f, 0.12f), sz(0.48f, 0.76f), style = thin)
            } else {
                drawLine(c, o(0.64f, 0.36f), o(0.9f, 0.64f), line.width, StrokeCap.Round)
                drawLine(c, o(0.9f, 0.36f), o(0.64f, 0.64f), line.width, StrokeCap.Round)
            }
        }
        GameIcon.MUSIC -> {
            drawOval(c, o(0.08f, 0.66f), sz(0.3f, 0.24f)); drawOval(c, o(0.56f, 0.58f), sz(0.3f, 0.24f))
            drawLine(c, o(0.35f, 0.76f), o(0.35f, 0.16f), thin.width); drawLine(c, o(0.83f, 0.68f), o(0.83f, 0.08f), thin.width)
            drawPath(path(0.35f, 0.16f, 0.83f, 0.06f, 0.83f, 0.2f, 0.35f, 0.3f), c)
        }
        GameIcon.BACK -> {
            drawLine(c, o(0.8f, 0.5f), o(0.24f, 0.5f), line.width, StrokeCap.Round)
            drawPath(path(0.46f, 0.24f, 0.2f, 0.5f, 0.46f, 0.76f, close = false), c, style = line)
        }
        GameIcon.HOME -> {
            drawPath(path(0.5f, 0.1f, 0.94f, 0.48f, 0.82f, 0.48f, 0.82f, 0.9f, 0.18f, 0.9f, 0.18f, 0.48f, 0.06f, 0.48f), c)
            drawRoundRect(dark, o(0.4f, 0.6f), sz(0.2f, 0.3f), CornerRadius(0.04f * w))
        }
        GameIcon.PAUSE -> {
            drawRoundRect(c, o(0.22f, 0.16f), sz(0.18f, 0.68f), CornerRadius(0.05f * w))
            drawRoundRect(c, o(0.6f, 0.16f), sz(0.18f, 0.68f), CornerRadius(0.05f * w))
        }
        GameIcon.LOCK -> {
            drawArc(c, 180f, 180f, false, o(0.26f, 0.1f), sz(0.48f, 0.5f), style = line)
            drawLine(c, o(0.26f, 0.35f), o(0.26f, 0.44f), line.width); drawLine(c, o(0.74f, 0.35f), o(0.74f, 0.44f), line.width)
            drawRoundRect(c, o(0.16f, 0.42f), sz(0.68f, 0.5f), CornerRadius(0.08f * w))
            drawCircle(dark, 0.07f * w, o(0.5f, 0.62f)); drawRect(dark, o(0.47f, 0.62f), sz(0.06f, 0.14f))
        }
        GameIcon.STAR -> drawPath(star(0.5f, 0.54f, 0.46f), c)
        GameIcon.CHECK -> drawPath(path(0.12f, 0.52f, 0.4f, 0.8f, 0.9f, 0.22f, close = false), c, style = Stroke(w * 0.13f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        GameIcon.VIDEO -> {
            drawRoundRect(c, o(0.04f, 0.24f), sz(0.64f, 0.52f), CornerRadius(0.1f * w))
            drawPath(path(0.7f, 0.42f, 0.96f, 0.26f, 0.96f, 0.74f, 0.7f, 0.58f), c)
            drawPath(path(0.27f, 0.36f, 0.5f, 0.5f, 0.27f, 0.64f), dark)
        }
        GameIcon.PALETTE -> {
            drawPath(Path().apply {
                moveTo(0.5f * w, 0.08f * w); cubicTo(0.96f * w, 0.08f * w, 1.0f * w, 0.62f * w, 0.72f * w, 0.66f * w)
                cubicTo(0.56f * w, 0.68f * w, 0.62f * w, 0.92f * w, 0.46f * w, 0.92f * w); cubicTo(0.12f * w, 0.92f * w, 0.0f * w, 0.62f * w, 0.06f * w, 0.42f * w)
                cubicTo(0.12f * w, 0.2f * w, 0.3f * w, 0.08f * w, 0.5f * w, 0.08f * w); close()
            }, c)
            drawCircle(Color(0xFFFF4D6D), 0.07f * w, o(0.3f, 0.36f)); drawCircle(Color(0xFFFFC93C), 0.07f * w, o(0.5f, 0.24f))
            drawCircle(Color(0xFF2BD9FE), 0.07f * w, o(0.72f, 0.34f)); drawCircle(Color(0xFF7CFF6B), 0.07f * w, o(0.26f, 0.6f))
        }
        GameIcon.USER -> {
            drawCircle(c, 0.2f * w, o(0.5f, 0.32f))
            drawPath(Path().apply { moveTo(0.12f * w, 0.92f * w); cubicTo(0.12f * w, 0.56f * w, 0.88f * w, 0.56f * w, 0.88f * w, 0.92f * w); close() }, c)
        }
        GameIcon.COIN_PLUS -> {
            drawLine(c, o(0.5f, 0.18f), o(0.5f, 0.82f), w * 0.16f, StrokeCap.Round)
            drawLine(c, o(0.18f, 0.5f), o(0.82f, 0.5f), w * 0.16f, StrokeCap.Round)
        }
        GameIcon.CLOSE -> {
            drawLine(c, o(0.2f, 0.2f), o(0.8f, 0.8f), w * 0.12f, StrokeCap.Round)
            drawLine(c, o(0.8f, 0.2f), o(0.2f, 0.8f), w * 0.12f, StrokeCap.Round)
        }
        GameIcon.FIRE -> {
            drawPath(Path().apply {
                moveTo(0.5f * w, 0.04f * w); cubicTo(0.62f * w, 0.3f * w, 0.88f * w, 0.4f * w, 0.84f * w, 0.66f * w)
                cubicTo(0.8f * w, 0.9f * w, 0.62f * w, 0.96f * w, 0.5f * w, 0.96f * w); cubicTo(0.3f * w, 0.96f * w, 0.14f * w, 0.84f * w, 0.16f * w, 0.62f * w)
                cubicTo(0.18f * w, 0.44f * w, 0.32f * w, 0.4f * w, 0.36f * w, 0.24f * w); cubicTo(0.44f * w, 0.32f * w, 0.46f * w, 0.18f * w, 0.5f * w, 0.04f * w); close()
            }, c)
            drawPath(Path().apply {
                moveTo(0.5f * w, 0.5f * w); cubicTo(0.6f * w, 0.62f * w, 0.66f * w, 0.7f * w, 0.62f * w, 0.8f * w)
                cubicTo(0.58f * w, 0.9f * w, 0.42f * w, 0.9f * w, 0.38f * w, 0.8f * w); cubicTo(0.34f * w, 0.68f * w, 0.46f * w, 0.62f * w, 0.5f * w, 0.5f * w); close()
            }, Color(0xFFFFE07A))
        }
        GameIcon.BLOCKS -> {
            val g = 0.06f
            drawRoundRect(c, o(0.08f, 0.08f), sz(0.4f, 0.4f), CornerRadius(0.08f * w))
            drawRoundRect(c, o(0.52f, 0.08f), sz(0.4f, 0.4f), CornerRadius(0.08f * w))
            drawRoundRect(c, o(0.08f, 0.52f), sz(0.4f, 0.4f), CornerRadius(0.08f * w))
            drawRoundRect(c.copy(alpha = c.alpha * 0.55f), o(0.52f, 0.52f), sz(0.4f, 0.4f), CornerRadius(0.08f * w))
            drawRoundRect(Color.White.copy(alpha = 0.35f), o(0.08f + g, 0.08f + g), sz(0.28f, 0.1f), CornerRadius(0.04f * w))
        }
    }
}
