package com.vardheon.gridglow.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.sin

/** Jewel colourways for buttons: light face, deep face, dark ledge (3D edge). */
enum class Jewel(val light: Color, val deep: Color, val ledge: Color) {
    RUBY(Color(0xFFFF5C8A), Color(0xFFC8124F), Color(0xFF6E0629)),
    EMERALD(Color(0xFF3BD67F), Color(0xFF0E8A45), Color(0xFF054A24)),
    SAPPHIRE(Color(0xFF4FA3FF), Color(0xFF1453C4), Color(0xFF0A2C6E)),
    AMETHYST(Color(0xFFB57BFF), Color(0xFF6A2BD1), Color(0xFF35127A)),
    AMBER(Color(0xFFFFB347), Color(0xFFD9700A), Color(0xFF7A3A00)),
    TEAL(Color(0xFF3DE8E0), Color(0xFF0E9AA8), Color(0xFF05505A)),
}

object Gold {
    val light = Color(0xFFFFF1B8)
    val mid = Color(0xFFFFC93C)
    val dark = Color(0xFFB8860B)
    val rim get() = Brush.verticalGradient(listOf(light, mid, dark))
}

/** Rich purple menu backdrop: spotlight, slowly turning sun rays, drifting blocks. */
@Composable
fun MenuBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val time = rememberTime()
    Box(modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF3A1F8C), Color(0xFF2A1470), Color(0xFF170A45))))) {
        Canvas(Modifier.fillMaxSize()) {
            val t = time.value
            val c = Offset(size.width / 2, size.height * 0.3f)
            drawCircle(Brush.radialGradient(listOf(Color(0xFF7B5CFF).copy(alpha = 0.55f), Color.Transparent), c, size.width * 0.85f), size.width * 0.85f, c)
            val rays = Path().apply {
                val n = 16
                val r = size.height * 1.2f
                for (i in 0 until n) {
                    val a0 = Math.toRadians(i * 360.0 / n); val a1 = Math.toRadians(i * 360.0 / n + 360.0 / n / 2)
                    moveTo(c.x, c.y)
                    lineTo(c.x + r * cos(a0).toFloat(), c.y + r * sin(a0).toFloat())
                    lineTo(c.x + r * cos(a1).toFloat(), c.y + r * sin(a1).toFloat())
                    close()
                }
            }
            rotate(t * 4f, c) { drawPath(rays, Color.White.copy(alpha = 0.045f)) }
            // Drifting translucent blocks
            for (i in 0 until 10) {
                val sx = ((i * 0.173f + sin(t * 0.08f + i) * 0.04f) % 1f) * size.width
                val sy = (1f - ((i * 0.311f + t * 0.01f * (1 + i % 3)) % 1.15f)) * size.height
                val s = (14f + (i % 4) * 8f) * density
                rotate(t * 10f * (if (i % 2 == 0) 1 else -1) + i * 33f, Offset(sx, sy)) {
                    drawRoundRect(Color.White.copy(alpha = 0.06f), Offset(sx - s / 2, sy - s / 2), Size(s, s), CornerRadius(s * 0.25f))
                }
            }
        }
        content()
    }
}

/** A chunky button: dark ledge underneath, face that sinks when pressed. */
@Composable
fun PressableSlab(
    onClick: () -> Unit,
    face: Brush,
    ledge: Color,
    height: Dp,
    modifier: Modifier = Modifier,
    corner: Dp = 22.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val sink by animateFloatAsState(if (pressed) 1f else 0f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessHigh), label = "sink")
    val depth = 7.dp
    val shape = RoundedCornerShape(corner)
    Box(modifier.height(height + depth).clickable(src, null) { click(); onClick() }) {
        Box(Modifier.fillMaxWidth().height(height).offset(y = depth).clip(shape).background(ledge))
        Box(Modifier.fillMaxWidth().height(height).offset(y = depth * sink).clip(shape).background(face), content = content)
    }
}

/** Gold coin-rim medallion with a jewel centre and a white icon. */
@Composable
fun Medallion(icon: GameIcon, size: Dp, jewel: Jewel, modifier: Modifier = Modifier) {
    Box(
        modifier.size(size).clip(CircleShape).background(Gold.rim).padding(size * 0.08f).clip(CircleShape)
            .background(Brush.radialGradient(listOf(jewel.light, jewel.deep, jewel.ledge))),
        contentAlignment = Alignment.Center,
    ) {
        GameIconView(icon, size * 0.5f)
        Box(Modifier.align(Alignment.TopCenter).padding(top = size * 0.05f).size(width = size * 0.55f, height = size * 0.2f).clip(CircleShape).background(Color.White.copy(alpha = 0.22f)))
    }
}

enum class OrbMotion { NONE, SPIN, WIGGLE, BOUNCE, PULSE }

/** Side-rail orb: gold rim, glossy jewel, icon, label ribbon and notification badge. */
@Composable
fun JewelOrb(label: String, icon: GameIcon, jewel: Jewel, size: Dp = 64.dp, badge: Int = 0, motion: OrbMotion = OrbMotion.NONE, onClick: () -> Unit) {
    val t = if (motion == OrbMotion.NONE) 0f else rememberInfiniteTransition(label = "orb").animateFloat(
        0f, 1f, infiniteRepeatable(tween(if (motion == OrbMotion.SPIN) 2600 else 1000, easing = LinearEasing), RepeatMode.Restart), label = "t").value
    val wave = sin(t * 2 * Math.PI).toFloat()
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed) 0.9f else 1f, spring(Spring.DampingRatioMediumBouncy), label = "p")
    Box(Modifier.width(size + 18.dp).clickable(src, null) { click(); onClick() }, contentAlignment = Alignment.TopCenter) {
        Box(
            Modifier.size(size).graphicsLayer {
                scaleX = press; scaleY = press
                when (motion) {
                    OrbMotion.WIGGLE -> rotationZ = if (t < 0.5f) wave * 12f else 0f
                    OrbMotion.BOUNCE -> translationY = -kotlin.math.abs(wave) * 5.dp.toPx()
                    OrbMotion.PULSE -> { val k = 1f + 0.06f * wave; scaleX = k * press; scaleY = k * press }
                    else -> {}
                }
            }.clip(CircleShape).background(Gold.rim).padding(3.dp).clip(CircleShape)
                .background(Brush.radialGradient(listOf(jewel.light, jewel.deep, jewel.ledge))),
            contentAlignment = Alignment.Center,
        ) {
            GameIconView(icon, size * 0.5f, Modifier.graphicsLayer { if (motion == OrbMotion.SPIN) rotationZ = t * 360f })
            Box(Modifier.align(Alignment.TopCenter).padding(top = 3.dp).size(width = size * 0.62f, height = size * 0.22f).clip(CircleShape).background(Color.White.copy(alpha = 0.24f)))
        }
        Text(
            label.uppercase(), color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 0.4.sp, maxLines = 1,
            modifier = Modifier.padding(top = size - 10.dp).clip(RoundedCornerShape(50))
                .background(Brush.verticalGradient(listOf(jewel.deep, jewel.ledge))).border(1.dp, Gold.mid, RoundedCornerShape(50))
                .padding(horizontal = 7.dp, vertical = 1.dp),
        )
        if (badge != 0) {
            Box(Modifier.align(Alignment.TopEnd).offset(x = (-4).dp).size(if (badge > 0) 20.dp else 14.dp).clip(CircleShape)
                .background(Color(0xFFFF2D4D)).border(2.dp, Color.White, CircleShape), contentAlignment = Alignment.Center) {
                if (badge > 0) Text("$badge", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black)
            }
        }
    }
}

private fun Modifier.stripes(alpha: Float = 0.07f) = drawBehind {
    val step = 22.dp.toPx()
    var x = -size.height
    while (x < size.width) {
        drawLine(Color.White.copy(alpha = alpha), Offset(x, size.height), Offset(x + size.height, 0f), strokeWidth = 7.dp.toPx())
        x += step
    }
}

private fun Modifier.goldBorder(corner: Dp) = border(2.dp, Brush.verticalGradient(listOf(Gold.light, Gold.dark)), RoundedCornerShape(corner))

/** Headline card: striped jewel face, medallion, title, live subtitle, play button. */
@Composable
fun RoyalBanner(title: String, subtitle: String, icon: GameIcon, jewel: Jewel, height: Dp = 92.dp, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val glow by rememberInfiniteTransition(label = "live").animateFloat(0.35f, 1f, infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "g")
    val shine by rememberInfiniteTransition(label = "shine").animateFloat(-0.5f, 1.6f, infiniteRepeatable(tween(2600)), label = "s")
    PressableSlab(onClick, Brush.linearGradient(listOf(jewel.light, jewel.deep)), jewel.ledge, height, modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxSize().goldBorder(22.dp).stripes().drawBehind {
            val x = size.width * shine
            drawRect(Brush.linearGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.25f), Color.Transparent), Offset(x - size.height, 0f), Offset(x + size.height, size.height)))
            drawRoundRect(Color.White.copy(alpha = 0.18f), Offset(size.width * 0.03f, size.height * 0.06f), Size(size.width * 0.94f, size.height * 0.3f), CornerRadius(size.height * 0.3f))
        }) {
            Row(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Medallion(icon, height * 0.7f, jewel)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(title.uppercase(), color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Black, letterSpacing = 0.5.sp, maxLines = 1,
                        style = TextStyle(shadow = Shadow(jewel.ledge, Offset(0f, 4f), 0f)))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(Color(0xFF6BFF9C).copy(alpha = glow)))
                        Spacer(Modifier.width(6.dp))
                        Text(subtitle, color = Color.White.copy(alpha = 0.92f), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Box(Modifier.size(40.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.22f)).border(1.5.dp, Color.White.copy(alpha = 0.6f), CircleShape),
                    contentAlignment = Alignment.Center) { GameIconView(GameIcon.PLAY, 18.dp) }
            }
        }
    }
}

/** Square-ish mode card: medallion on top, title and subtitle. */
@Composable
fun RoyalTile(title: String, subtitle: String, icon: GameIcon, jewel: Jewel, height: Dp = 128.dp, modifier: Modifier = Modifier, badge: Int = 0, onClick: () -> Unit) {
    Box(modifier) {
        PressableSlab(onClick, Brush.verticalGradient(listOf(jewel.light, jewel.deep)), jewel.ledge, height) {
            Box(Modifier.fillMaxSize().goldBorder(22.dp).drawBehind {
                drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.28f), Color.Transparent), Offset(size.width / 2, size.height * 0.32f), size.width * 0.45f),
                    size.width * 0.45f, Offset(size.width / 2, size.height * 0.32f))
            }) {
                Column(Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Medallion(icon, height * 0.42f, jewel)
                    Spacer(Modifier.height(6.dp))
                    Text(title.uppercase(), color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Black, letterSpacing = 0.5.sp, maxLines = 1,
                        style = TextStyle(shadow = Shadow(jewel.ledge, Offset(0f, 3f), 0f)))
                    Text(subtitle, color = Color.White.copy(alpha = 0.9f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        if (badge > 0) Box(Modifier.align(Alignment.TopEnd).offset(x = 4.dp, y = (-4).dp).size(22.dp).clip(CircleShape).background(Color(0xFFFF2D4D)).border(2.dp, Color.White, CircleShape),
            contentAlignment = Alignment.Center) { Text("$badge", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Black) }
    }
}

/** Slim secondary button with an icon. */
@Composable
fun RoyalPill(title: String, icon: GameIcon, jewel: Jewel, height: Dp = 56.dp, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(modifier) {
        PressableSlab(onClick, Brush.verticalGradient(listOf(jewel.light, jewel.deep)), jewel.ledge, height) {
            Box(Modifier.fillMaxSize().border(1.5.dp, Gold.mid.copy(alpha = 0.75f), RoundedCornerShape(22.dp)), contentAlignment = Alignment.Center) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GameIconView(icon, 24.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(title.uppercase(), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp, maxLines = 1,
                        style = TextStyle(shadow = Shadow(jewel.ledge, Offset(0f, 3f), 0f)))
                }
            }
        }
    }
}

/** Round glass button with a gold rim and a drawn icon. */
@Composable
fun GlassIconButton(icon: GameIcon, size: Dp = 44.dp, badge: Boolean = false, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val sc by animateFloatAsState(if (pressed) 0.88f else 1f, spring(Spring.DampingRatioMediumBouncy), label = "gb")
    Box {
        Box(Modifier.size(size).graphicsLayer { scaleX = sc; scaleY = sc }.clip(CircleShape)
            .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.18f), Color.White.copy(alpha = 0.06f))))
            .border(1.5.dp, Gold.mid.copy(alpha = 0.6f), CircleShape).clickable(src, null) { click(); onClick() },
            contentAlignment = Alignment.Center) { GameIconView(icon, size * 0.5f) }
        if (badge) Box(Modifier.align(Alignment.TopEnd).size(12.dp).clip(CircleShape).background(Color(0xFFFF2D4D)).border(2.dp, Color.White, CircleShape))
    }
}

/** Red ribbon banner with folded tails. */
@Composable
fun Ribbon(text: String, modifier: Modifier = Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val w = size.width; val h = size.height; val tail = h * 0.55f
            val fold = Color(0xFF7A0A22)
            drawPath(Path().apply { moveTo(0f, h * 0.25f); lineTo(tail, h * 0.25f); lineTo(tail, h * 1.05f); lineTo(0f, h * 1.05f); lineTo(tail * 0.45f, h * 0.65f); close() }, fold)
            drawPath(Path().apply { moveTo(w, h * 0.25f); lineTo(w - tail, h * 0.25f); lineTo(w - tail, h * 1.05f); lineTo(w, h * 1.05f); lineTo(w - tail * 0.45f, h * 0.65f); close() }, fold)
            drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFF4D6D), Color(0xFFC8102E), Color(0xFF8E0A24))), Offset(tail * 0.7f, 0f), Size(w - tail * 1.4f, h * 0.88f), CornerRadius(h * 0.12f))
            drawRoundRect(Gold.mid, Offset(tail * 0.7f + 4f, 4f), Size(w - tail * 1.4f - 8f, h * 0.88f - 8f), CornerRadius(h * 0.1f), style = Stroke(3f))
        }
        Text(text.uppercase(), color = Gold.mid, fontSize = 22.sp, fontWeight = FontWeight.Black, letterSpacing = 6.sp,
            style = TextStyle(brush = Brush.verticalGradient(listOf(Gold.light, Gold.mid, Color(0xFFFF9A3D))), shadow = Shadow(Color(0xFF5A0718), Offset(0f, 3f), 0f)),
            modifier = Modifier.padding(start = 48.dp, end = 48.dp, top = 6.dp, bottom = 14.dp))
    }
}

/** Big 3D multicolour title: each letter in a block colour with a thick outline and extrusion. */
@Composable
fun Logo3D(text: String, size: Int = 64) {
    val colors = listOf(Color(0xFFFF3D6E), Color(0xFFFFB800), Color(0xFF2BD96B), Color(0xFF2B9BFF), Color(0xFFB57BFF), Color(0xFFFF7A3D), Color(0xFF3DE8E0))
    val bob by rememberInfiniteTransition(label = "logo").animateFloat(0f, 1f, infiniteRepeatable(tween(1800), RepeatMode.Reverse), label = "b")
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        var ci = 0
        text.forEachIndexed { i, ch ->
            if (ch == ' ') { Spacer(Modifier.width((size * 0.28f).dp)); return@forEachIndexed }
            val col = colors[ci++ % colors.size]
            val dy = sin((bob + i * 0.18f) * Math.PI.toFloat()) * 3f
            Box(Modifier.graphicsLayer { translationY = -dy * density; rotationZ = (if (i % 2 == 0) -3f else 3f) }) {
                val base = TextStyle(fontSize = size.sp, fontWeight = FontWeight.Black, fontFamily = Display, textAlign = TextAlign.Center)
                // Extrusion
                for (k in 6 downTo 1) Text(ch.toString(), style = base.copy(color = Color(col.red * 0.45f, col.green * 0.45f, col.blue * 0.45f)), modifier = Modifier.offset(y = (k * 1.2f).dp))
                // Outline
                Text(ch.toString(), style = base.copy(color = Color(0xFF1A0B4D), drawStyle = Stroke(width = size * 0.3f)))
                // Face
                Text(ch.toString(), style = base.copy(brush = Brush.verticalGradient(listOf(col.lighten(0.45f), col, Color(col.red * 0.8f, col.green * 0.8f, col.blue * 0.8f)))))
            }
        }
    }
}

/** Star coin used everywhere for currency. */
@Composable
fun StarCoin(size: Dp) {
    Canvas(Modifier.size(size)) {
        val r = this.size.minDimension / 2
        drawCircle(Color(0xFFB36B00), r, center.copy(y = center.y + r * 0.1f))
        drawCircle(Brush.linearGradient(listOf(Color(0xFFFFF0A0), Color(0xFFFFC300), Color(0xFFFF9500)), Offset.Zero, Offset(this.size.width, this.size.height)), r * 0.95f)
        drawCircle(Color(0xFFE09A00), r * 0.7f)
        drawCircle(Brush.linearGradient(listOf(Color(0xFFFFE680), Color(0xFFFFB800))), r * 0.62f)
        val star = Path().apply {
            for (i in 0 until 10) {
                val a = Math.toRadians(-90.0 + i * 36.0); val rr = if (i % 2 == 0) r * 0.42f else r * 0.18f
                val x = center.x + rr * cos(a).toFloat(); val y = center.y + rr * sin(a).toFloat()
                if (i == 0) moveTo(x, y) else lineTo(x, y)
            }
            close()
        }
        drawPath(star, Color(0xFFD98A00))
        drawCircle(Color.White.copy(alpha = 0.6f), r * 0.14f, Offset(center.x - r * 0.45f, center.y - r * 0.45f))
    }
}
