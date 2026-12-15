package com.vardheon.gridglow.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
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
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vardheon.gridglow.GridGlowApp
import com.vardheon.gridglow.audio.Sfx
import com.vardheon.gridglow.render.GameTheme
import kotlin.math.sin

/** Compose colours derived from the active game theme. */
data class Palette(val bgTop: Color, val bgBottom: Color, val card: Color, val accent: Color, val accent2: Color, val gold: Color = Color(0xFFFFC93C)) {
    companion object {
        fun from(t: GameTheme) = Palette(Color(t.bgTop), Color(t.bgBottom), Color(t.board).copy(alpha = 0.72f), Color(t.accent), Color(t.accent2))
    }
}

val Heavy = FontFamily.SansSerif

@Composable
fun GridGlowTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFF2BD9FE), secondary = Color(0xFFFF4FD8)), content = content)
}

/** Animated gradient backdrop with drifting glowing squares. */
@Composable
fun NeonBackground(p: Palette, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val t by rememberInfiniteTransition(label = "bg").animateFloat(0f, 1000f, infiniteRepeatable(tween(1_000_000, easing = { it })), label = "t")
    Box(modifier.fillMaxSize().background(Brush.verticalGradient(listOf(p.bgTop, p.bgBottom)))) {
        Canvas(Modifier.fillMaxSize()) {
            val time = t * 1000f / 1000f
            drawCircle(Brush.radialGradient(listOf(p.accent.copy(alpha = 0.22f), Color.Transparent), center = Offset(size.width * (0.2f + 0.05f * sin(time * 0.2f)), size.height * 0.2f), radius = size.width * 0.8f), radius = size.width * 0.8f, center = Offset(size.width * (0.2f + 0.05f * sin(time * 0.2f)), size.height * 0.2f))
            drawCircle(Brush.radialGradient(listOf(p.accent2.copy(alpha = 0.2f), Color.Transparent), center = Offset(size.width * 0.9f, size.height * (0.75f + 0.04f * sin(time * 0.15f))), radius = size.width * 0.9f), radius = size.width * 0.9f, center = Offset(size.width * 0.9f, size.height * (0.75f + 0.04f * sin(time * 0.15f))))
            for (i in 0 until 14) {
                val sx = ((i * 0.137f + time * 0.004f * (1 + i % 3)) % 1f) * size.width
                val sy = ((i * 0.293f + time * 0.009f * (1 + i % 2)) % 1f) * size.height
                val s = 8f + (i % 4) * 7f
                drawRoundRect(if (i % 2 == 0) p.accent.copy(alpha = 0.12f) else p.accent2.copy(alpha = 0.12f),
                    topLeft = Offset(sx, size.height - sy), size = androidx.compose.ui.geometry.Size(s, s),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(s * 0.25f))
            }
        }
        content()
    }
}

fun click() { GridGlowApp.instance.sound.play(Sfx.CLICK); GridGlowApp.instance.haptics.tick() }

/** Chunky glowing button with press-scale. */
@Composable
fun NeonButton(
    text: String,
    p: Palette,
    modifier: Modifier = Modifier,
    primary: Boolean = true,
    enabled: Boolean = true,
    height: Dp = 56.dp,
    leading: String? = null,
    onClick: () -> Unit,
) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val shape = RoundedCornerShape(18.dp)
    val brush = if (primary) Brush.horizontalGradient(listOf(p.accent, p.accent2)) else Brush.horizontalGradient(listOf(Color.White.copy(alpha = 0.10f), Color.White.copy(alpha = 0.06f)))
    Box(
        modifier
            .height(height)
            .scale(if (pressed) 0.95f else 1f)
            .alpha(if (enabled) 1f else 0.45f)
            .clip(shape)
            .background(brush)
            .border(1.5.dp, if (primary) Color.White.copy(alpha = 0.35f) else p.accent.copy(alpha = 0.45f), shape)
            .clickable(src, null, enabled = enabled) { click(); onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (leading != null) { Text(leading, fontSize = 18.sp); Spacer(Modifier.width(8.dp)) }
            Text(text, color = if (primary) Color(0xFF0B0820) else Color.White, fontWeight = FontWeight.Black, fontSize = 17.sp, letterSpacing = 0.5.sp)
        }
    }
}

@Composable
fun GlassCard(p: Palette, modifier: Modifier = Modifier, highlight: Boolean = false, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    var m = modifier.clip(shape).background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.09f), Color.White.copy(alpha = 0.03f))))
        .border(1.dp, if (highlight) p.accent else Color.White.copy(alpha = 0.12f), shape)
    if (onClick != null) m = m.clickable { click(); onClick() }
    Column(m.padding(16.dp), content = content)
}

@Composable
fun CoinChip(coins: Int, p: Palette, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    var m = modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.35f)).border(1.dp, p.gold.copy(alpha = 0.6f), CircleShape)
    if (onClick != null) m = m.clickable { click(); onClick() }
    Row(m.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        CoinIcon(16.dp)
        Spacer(Modifier.width(6.dp))
        Text("%,d".format(coins), color = p.gold, fontWeight = FontWeight.Black, fontSize = 15.sp)
        if (onClick != null) { Spacer(Modifier.width(6.dp)); Text("+", color = Color.White, fontWeight = FontWeight.Black) }
    }
}

@Composable
fun CoinIcon(size: Dp) {
    Canvas(Modifier.size(size)) {
        drawCircle(Brush.linearGradient(listOf(Color(0xFFFFE680), Color(0xFFFFA800))))
        drawCircle(Color(0xFFB36B00), radius = this.size.minDimension * 0.32f, style = androidx.compose.ui.graphics.drawscope.Stroke(width = this.size.minDimension * 0.08f))
        drawCircle(Color.White.copy(alpha = 0.6f), radius = this.size.minDimension * 0.12f, center = Offset(this.size.width * 0.35f, this.size.height * 0.33f))
    }
}

@Composable
fun GlowTitle(text: String, p: Palette, size: Int = 46) {
    val pulse by rememberInfiniteTransition(label = "glow").animateFloat(0.6f, 1f, infiniteRepeatable(tween(1600), RepeatMode.Reverse), label = "g")
    Text(
        text,
        style = TextStyle(
            brush = Brush.horizontalGradient(listOf(p.accent, Color.White, p.accent2)),
            fontSize = size.sp, fontWeight = FontWeight.Black, letterSpacing = 3.sp, textAlign = TextAlign.Center,
            shadow = Shadow(p.accent.copy(alpha = pulse), blurRadius = 38f * pulse),
        ),
    )
}

@Composable
fun ScreenScaffold(title: String, p: Palette, onBack: () -> Unit, trailing: @Composable () -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    NeonBackground(p) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { click(); onBack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = Color.White) }
                Text(title, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
                trailing()
                Spacer(Modifier.width(8.dp))
            }
            content()
        }
    }
}

@Composable
fun SectionLabel(text: String, p: Palette) {
    Text(text.uppercase(), color = p.accent, fontWeight = FontWeight.Black, fontSize = 13.sp, letterSpacing = 2.sp, modifier = Modifier.padding(start = 4.dp, top = 18.dp, bottom = 8.dp))
}

@Composable
fun Stars(n: Int, max: Int = 3, size: Int = 16) {
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        repeat(max) { i -> Text("★", fontSize = size.sp, color = if (i < n) Color(0xFFFFC93C) else Color.White.copy(alpha = 0.2f)) }
    }
}

@Composable
fun Dim(onDismiss: (() -> Unit)?, content: @Composable BoxScope.() -> Unit) {
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.72f))
            .clickable(remember { MutableInteractionSource() }, null) { onDismiss?.invoke() },
        contentAlignment = Alignment.Center, content = content,
    )
}

/** Modal card used for pause, results, revive, rewards. */
@Composable
fun ModalCard(p: Palette, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(28.dp)
    Column(
        Modifier.padding(24.dp).fillMaxWidth().clip(shape)
            .background(Brush.verticalGradient(listOf(p.bgTop, p.bgBottom)))
            .border(2.dp, Brush.linearGradient(listOf(p.accent, p.accent2)), shape)
            .clickable(remember { MutableInteractionSource() }, null) {}
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        content = content,
    )
}

@Composable
fun VSpace(h: Int) = Spacer(Modifier.height(h.dp))
