package com.vardheon.gridglow.ui

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.Animatable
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
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vardheon.gridglow.GridGlowApp
import com.vardheon.gridglow.R
import com.vardheon.gridglow.audio.Sfx
import com.vardheon.gridglow.render.GameTheme
import kotlin.math.sin

/** Compose colours derived from the active game theme. */
data class Palette(val bgTop: Color, val bgBottom: Color, val card: Color, val accent: Color, val accent2: Color, val gold: Color = Color(0xFFFFC93C)) {
    val ink get() = Color(0xFF0B0820)
    companion object {
        fun from(t: GameTheme) = Palette(Color(t.bgTop), Color(t.bgBottom), Color(t.board).copy(alpha = 0.72f), Color(t.accent), Color(t.accent2))
    }
}

// ------------------------------------------------------------------ type

@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private fun varFont(res: Int, w: Int) = Font(res, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))

/** Rounded game font: Baloo 2 (Latin + Devanagari) or Baloo Tammudu 2 (Telugu). */
fun gameFont(locale: String): FontFamily {
    val res = if (locale.startsWith("te")) R.font.baloo_tammudu2 else R.font.baloo2
    return FontFamily(varFont(res, 400), varFont(res, 500), varFont(res, 600), varFont(res, 700), varFont(res, 800))
}

/** Display font for big titles and numbers. */
val Display = FontFamily(varFont(R.font.fredoka, 500), varFont(R.font.fredoka, 600), varFont(R.font.fredoka, 700))

@Composable
fun GridGlowTheme(content: @Composable () -> Unit) {
    val locale = LocalConfiguration.current.locales[0].language
    val f = remember(locale) { gameFont(locale) }
    val base = Typography()
    val typo = Typography(
        displayLarge = base.displayLarge.copy(fontFamily = f), displayMedium = base.displayMedium.copy(fontFamily = f),
        headlineLarge = base.headlineLarge.copy(fontFamily = f), headlineMedium = base.headlineMedium.copy(fontFamily = f),
        titleLarge = base.titleLarge.copy(fontFamily = f), titleMedium = base.titleMedium.copy(fontFamily = f),
        bodyLarge = base.bodyLarge.copy(fontFamily = f), bodyMedium = base.bodyMedium.copy(fontFamily = f), bodySmall = base.bodySmall.copy(fontFamily = f),
        labelLarge = base.labelLarge.copy(fontFamily = f), labelMedium = base.labelMedium.copy(fontFamily = f), labelSmall = base.labelSmall.copy(fontFamily = f),
    )
    MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFF2BD9FE), secondary = Color(0xFFFF4FD8)), typography = typo, content = content)
}

// ------------------------------------------------------------ backgrounds

/** Seconds since first composition, advancing every frame. Read it only in draw lambdas. */
@Composable
fun rememberTime(): androidx.compose.runtime.State<Float> {
    val t = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        while (true) withFrameNanos { t.floatValue = (it - start) / 1e9f }
    }
    return t
}

private const val AURORA_SKSL = """
uniform float2 res;
uniform float time;
layout(color) uniform half4 c1;
layout(color) uniform half4 c2;
layout(color) uniform half4 top;
layout(color) uniform half4 bottom;

float hash(float2 p) { return fract(sin(dot(p, float2(127.1, 311.7))) * 43758.5453); }
float noise(float2 p) {
    float2 i = floor(p); float2 f = fract(p);
    float2 u = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + float2(1,0)), u.x), mix(hash(i + float2(0,1)), hash(i + float2(1,1)), u.x), u.y);
}
float fbm(float2 p) { float v = 0.0; float a = 0.5; for (int i = 0; i < 4; i++) { v += a * noise(p); p *= 2.03; a *= 0.5; } return v; }

half4 main(float2 xy) {
    float2 uv = xy / res;
    half4 col = mix(top, bottom, uv.y);
    float t = time * 0.06;
    float2 q = float2(uv.x * 1.6, uv.y * 2.2);
    float n1 = fbm(q + float2(t, -t * 0.7));
    float n2 = fbm(q * 1.3 + float2(-t * 0.8, t * 0.5) + n1);
    float band1 = smoothstep(0.35, 0.0, abs(uv.y - 0.22 - 0.12 * sin(uv.x * 3.0 + time * 0.25) - (n1 - 0.5) * 0.25));
    float band2 = smoothstep(0.30, 0.0, abs(uv.y - 0.75 - 0.10 * sin(uv.x * 2.4 - time * 0.2) - (n2 - 0.5) * 0.3));
    col.rgb += c1.rgb * band1 * 0.32 * n2;
    col.rgb += c2.rgb * band2 * 0.30 * n1;
    // Twinkling star dust
    float2 g = floor(xy / 7.0);
    float s = hash(g);
    float tw = 0.5 + 0.5 * sin(time * (1.0 + s * 3.0) + s * 40.0);
    col.rgb += half3(step(0.994, s) * tw * 0.8);
    // Vignette
    float v = smoothstep(1.1, 0.3, length(uv - float2(0.5, 0.45)));
    col.rgb *= 0.55 + 0.45 * v;
    return col;
}
"""

@RequiresApi(33)
private class AuroraShader { val shader = RuntimeShader(AURORA_SKSL) }

/** Living animated backdrop: GPU aurora shader on Android 13+, gradient blobs elsewhere. */
@Composable
fun NeonBackground(p: Palette, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val timeState = rememberTime()
    val bg = if (Build.VERSION.SDK_INT >= 33) {
        val holder = remember { AuroraShader() }
        Modifier.drawWithCache {
            val sh = holder.shader
            val brush = ShaderBrush(sh)
            onDrawBehind {
                sh.setFloatUniform("res", size.width, size.height)
                sh.setFloatUniform("time", timeState.value)
                sh.setColorUniform("c1", p.accent.toArgb())
                sh.setColorUniform("c2", p.accent2.toArgb())
                sh.setColorUniform("top", p.bgTop.toArgb())
                sh.setColorUniform("bottom", p.bgBottom.toArgb())
                drawRect(brush)
            }
        }
    } else {
        Modifier.background(Brush.verticalGradient(listOf(p.bgTop, p.bgBottom))).drawBehind {
            val time = timeState.value
            val a = Offset(size.width * (0.2f + 0.06f * sin(time * 0.2f)), size.height * 0.2f)
            drawCircle(Brush.radialGradient(listOf(p.accent.copy(alpha = 0.25f), Color.Transparent), a, size.width * 0.8f), size.width * 0.8f, a)
            val b = Offset(size.width * 0.9f, size.height * (0.75f + 0.04f * sin(time * 0.15f)))
            drawCircle(Brush.radialGradient(listOf(p.accent2.copy(alpha = 0.22f), Color.Transparent), b, size.width * 0.9f), size.width * 0.9f, b)
        }
    }
    Box(modifier.fillMaxSize().then(bg)) {
        FloatingBlocks(p, timeState)
        content()
    }
}

/** Slowly drifting translucent 3D blocks in the background. */
@Composable
private fun FloatingBlocks(p: Palette, timeState: androidx.compose.runtime.State<Float>) {
    Canvas(Modifier.fillMaxSize()) {
        val time = timeState.value
        for (i in 0 until 12) {
            val speed = 0.012f * (1 + i % 3)
            val sx = ((i * 0.137f + sin(time * 0.1f + i) * 0.03f) % 1f) * size.width
            val sy = (1f - ((i * 0.293f + time * speed) % 1.2f)) * size.height
            val s = (10f + (i % 4) * 9f) * density / 2.6f * 2.6f
            val col = if (i % 2 == 0) p.accent else p.accent2
            val rot = time * 12f * (if (i % 2 == 0) 1 else -1) + i * 30f
            rotateBlock(Offset(sx, sy), s, rot, col)
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.rotateBlock(c: Offset, s: Float, rot: Float, col: Color) {
    drawContext.canvas.save()
    drawContext.transform.rotate(rot, c)
    drawRoundRect(col.copy(alpha = 0.10f), Offset(c.x - s / 2, c.y - s / 2), Size(s, s), CornerRadius(s * 0.25f))
    drawRoundRect(Color.White.copy(alpha = 0.08f), Offset(c.x - s / 2 + s * 0.12f, c.y - s / 2 + s * 0.1f), Size(s * 0.76f, s * 0.22f), CornerRadius(s * 0.1f))
    drawContext.canvas.restore()
}

// --------------------------------------------------------------- controls

fun click() { GridGlowApp.instance.sound.play(Sfx.CLICK); GridGlowApp.instance.haptics.tick() }

/**
 * Chunky 3D "candy" button: a darker base slab, a glossy face that sinks on
 * press with a spring, and a light sweep that glints across it.
 */
@Composable
fun NeonButton(
    text: String,
    p: Palette,
    modifier: Modifier = Modifier,
    primary: Boolean = true,
    enabled: Boolean = true,
    height: Dp = 58.dp,
    leading: String? = null,
    colors: List<Color>? = null,
    textColor: Color? = null,
    onClick: () -> Unit,
) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val depth = 6.dp
    val sink by animateFloatAsState(if (pressed) 1f else 0f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessHigh), label = "sink")
    val shape = RoundedCornerShape(20.dp)
    val faceColors = colors ?: if (primary) listOf(p.accent, p.accent2) else listOf(Color(0xFF3A3170), Color(0xFF2A2357))
    val base = faceColors.map { Color(it.red * 0.55f, it.green * 0.55f, it.blue * 0.55f, 1f) }
    val shine = rememberInfiniteTransition(label = "shine").animateFloat(-0.6f, 1.8f, infiniteRepeatable(tween(2800)), label = "s")
    Box(modifier.height(height + depth).alpha(if (enabled) 1f else 0.45f)
        .clickable(src, null, enabled = enabled) { click(); onClick() }) {
        // Base slab
        Box(Modifier.fillMaxWidth().height(height).offset(y = depth).clip(shape).background(Brush.horizontalGradient(base)))
        // Face
        Box(
            Modifier.fillMaxWidth().height(height).offset(y = depth * sink)
                .clip(shape)
                .background(Brush.verticalGradient(listOf(faceColors.first().lighten(0.25f), faceColors.last())))
                .drawBehind {
                    // Gloss band
                    drawRoundRect(Color.White.copy(alpha = 0.28f), Offset(size.width * 0.04f, size.height * 0.08f),
                        Size(size.width * 0.92f, size.height * 0.38f), CornerRadius(size.height * 0.3f))
                    // Glint sweep
                    if (primary) {
                        val x = size.width * shine.value
                        drawRect(Brush.linearGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.35f), Color.Transparent),
                            Offset(x - size.height, 0f), Offset(x + size.height, size.height)))
                    }
                }
                .border(1.5.dp, Color.White.copy(alpha = if (primary) 0.45f else 0.18f), shape),
            contentAlignment = Alignment.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (leading != null) { Text(leading, fontSize = 20.sp, color = textColor ?: (if (primary) p.ink else Color.White)); Spacer(Modifier.width(10.dp)) }
                Text(text, color = textColor ?: (if (primary) p.ink else Color.White), fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, letterSpacing = 0.3.sp,
                    style = TextStyle(shadow = if (primary) Shadow(Color.White.copy(alpha = 0.5f), Offset(0f, 2f), 0f) else Shadow(Color.Black.copy(alpha = 0.4f), Offset(0f, 2f), 0f)))
            }
        }
    }
}

fun Color.lighten(f: Float) = Color(red + (1 - red) * f, green + (1 - green) * f, blue + (1 - blue) * f, alpha)

@Composable
fun GlassCard(p: Palette, modifier: Modifier = Modifier, highlight: Boolean = false, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val sc by animateFloatAsState(if (pressed) 0.97f else 1f, spring(Spring.DampingRatioMediumBouncy), label = "gc")
    var m = modifier.graphicsLayer { scaleX = sc; scaleY = sc }.clip(shape)
        .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.12f), Color.White.copy(alpha = 0.04f))))
        .border(if (highlight) 2.dp else 1.dp, if (highlight) Brush.linearGradient(listOf(p.accent, p.accent2)) else Brush.linearGradient(listOf(Color.White.copy(alpha = 0.25f), Color.White.copy(alpha = 0.06f))), shape)
    if (onClick != null) m = m.clickable(src, null) { click(); onClick() }
    Column(m.padding(16.dp), content = content)
}

@Composable
fun CoinChip(coins: Int, p: Palette, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val shown = remember { Animatable(coins.toFloat()) }
    LaunchedEffect(coins) { shown.animateTo(coins.toFloat(), tween(700)) }
    var m = modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.4f)).border(1.5.dp, Brush.horizontalGradient(listOf(p.gold, Color(0xFFFF9A3D))), CircleShape)
    if (onClick != null) m = m.clickable { click(); onClick() }
    Row(m.padding(start = 6.dp, end = 12.dp, top = 5.dp, bottom = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        CoinIcon(22.dp)
        Spacer(Modifier.width(6.dp))
        Text("%,d".format(shown.value.toInt()), color = p.gold, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, fontFamily = Display)
        if (onClick != null) {
            Spacer(Modifier.width(6.dp))
            Box(Modifier.size(18.dp).clip(CircleShape).background(Color(0xFF7CFF6B)), contentAlignment = Alignment.Center) {
                Text("+", color = p.ink, fontWeight = FontWeight.Black, fontSize = 14.sp)
            }
        }
    }
}

@Composable
fun CoinIcon(size: Dp) {
    Canvas(Modifier.size(size)) {
        val r = this.size.minDimension / 2
        drawCircle(Color(0xFFB36B00), r, center.copy(y = center.y + r * 0.08f))
        drawCircle(Brush.linearGradient(listOf(Color(0xFFFFF0A0), Color(0xFFFFB800), Color(0xFFFF9500))), r * 0.94f)
        drawCircle(Color(0xFFD98A00), r * 0.62f, style = Stroke(width = r * 0.13f))
        drawRoundRect(Color(0xFFFFF6C8), Offset(center.x - r * 0.12f, center.y - r * 0.38f), Size(r * 0.24f, r * 0.76f), CornerRadius(r * 0.1f))
        drawCircle(Color.White.copy(alpha = 0.7f), r * 0.16f, Offset(center.x - r * 0.4f, center.y - r * 0.42f))
    }
}

@Composable
fun GlowTitle(text: String, p: Palette, size: Int = 46) {
    val pulse by rememberInfiniteTransition(label = "glow").animateFloat(0.55f, 1f, infiniteRepeatable(tween(1600), RepeatMode.Reverse), label = "g")
    Box(contentAlignment = Alignment.Center) {
        // Outline layer for punchy readability
        Text(text, style = TextStyle(color = Color(0xFF0B0820).copy(alpha = 0.85f), fontSize = size.sp, fontWeight = FontWeight.Bold, fontFamily = Display,
            letterSpacing = 2.sp, textAlign = TextAlign.Center, drawStyle = androidx.compose.ui.graphics.drawscope.Stroke(width = size * 0.35f)))
        Text(
            text,
            style = TextStyle(
                brush = Brush.verticalGradient(listOf(Color.White, p.accent.lighten(0.3f), p.accent2)),
                fontSize = size.sp, fontWeight = FontWeight.Bold, fontFamily = Display, letterSpacing = 2.sp, textAlign = TextAlign.Center,
                shadow = Shadow(p.accent.copy(alpha = pulse), blurRadius = 42f * pulse),
            ),
        )
    }
}

@Composable
fun ScreenScaffold(title: String, p: Palette, onBack: () -> Unit, trailing: @Composable () -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    NeonBackground(p) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                RoundIconButton("‹", p) { onBack() }
                Spacer(Modifier.width(12.dp))
                Text(title, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold, fontFamily = Display, modifier = Modifier.weight(1f))
                trailing()
                Spacer(Modifier.width(4.dp))
            }
            content()
        }
    }
}

@Composable
fun RoundIconButton(icon: String, p: Palette, size: Dp = 46.dp, badge: Int = 0, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val sc by animateFloatAsState(if (pressed) 0.88f else 1f, spring(Spring.DampingRatioMediumBouncy), label = "rb")
    Box {
        Box(Modifier.size(size).graphicsLayer { scaleX = sc; scaleY = sc }.clip(CircleShape)
            .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.18f), Color.White.copy(alpha = 0.06f))))
            .border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape)
            .clickable(src, null) { click(); onClick() }, contentAlignment = Alignment.Center) {
            Text(icon, color = Color.White, fontSize = (size.value * 0.48f).sp, fontWeight = FontWeight.Bold)
        }
        if (badge > 0) Badge(badge, Modifier.align(Alignment.TopEnd))
    }
}

@Composable
fun Badge(n: Int, modifier: Modifier = Modifier) {
    val pulse by rememberInfiniteTransition(label = "badge").animateFloat(0.9f, 1.15f, infiniteRepeatable(tween(600), RepeatMode.Reverse), label = "b")
    Box(modifier.size(20.dp).graphicsLayer { scaleX = pulse; scaleY = pulse }.clip(CircleShape).background(Color(0xFFFF3D6E)).border(1.5.dp, Color.White, CircleShape),
        contentAlignment = Alignment.Center) {
        Text("$n", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Black)
    }
}

@Composable
fun SectionLabel(text: String, p: Palette) {
    Row(Modifier.padding(start = 4.dp, top = 20.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(width = 4.dp, height = 18.dp).clip(CircleShape).background(Brush.verticalGradient(listOf(p.accent, p.accent2))))
        Spacer(Modifier.width(8.dp))
        Text(text.uppercase(), color = Color.White.copy(alpha = 0.9f), fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, letterSpacing = 1.5.sp)
    }
}

@Composable
fun Stars(n: Int, max: Int = 3, size: Int = 16) {
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        repeat(max) { i ->
            val sc = remember { Animatable(if (i < n) 0f else 1f) }
            LaunchedEffect(n) { if (i < n) { kotlinx.coroutines.delay(150L * i); sc.animateTo(1f, spring(Spring.DampingRatioHighBouncy, Spring.StiffnessLow)) } }
            Text("★", fontSize = size.sp, color = if (i < n) Color(0xFFFFC93C) else Color.White.copy(alpha = 0.2f),
                modifier = Modifier.graphicsLayer { scaleX = sc.value; scaleY = sc.value },
                style = TextStyle(shadow = if (i < n) Shadow(Color(0xFFFF9A3D), blurRadius = 14f) else null))
        }
    }
}

@Composable
fun Dim(onDismiss: (() -> Unit)?, content: @Composable BoxScope.() -> Unit) {
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) { a.animateTo(1f, tween(220)) }
    Box(
        Modifier.fillMaxSize().background(Color(0xFF05030F).copy(alpha = 0.78f * a.value))
            .clickable(remember { MutableInteractionSource() }, null) { onDismiss?.invoke() },
        contentAlignment = Alignment.Center, content = content,
    )
}

/** Modal card with a springy entrance, gradient border and top glow. */
@Composable
fun ModalCard(p: Palette, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(32.dp)
    val sc = remember { Animatable(0.75f) }
    LaunchedEffect(Unit) { GridGlowApp.instance.sound.play(Sfx.SWOOSH_UI, 0.6f); sc.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow)) }
    Column(
        Modifier.padding(22.dp).fillMaxWidth()
            .graphicsLayer { scaleX = sc.value; scaleY = sc.value; alpha = ((sc.value - 0.75f) / 0.25f).coerceIn(0f, 1f) }
            .clip(shape)
            .background(Brush.verticalGradient(listOf(p.bgTop.lighten(0.08f), p.bgBottom)))
            .drawBehind {
                drawCircle(Brush.radialGradient(listOf(p.accent.copy(alpha = 0.35f), Color.Transparent), Offset(size.width / 2, 0f), size.width * 0.7f),
                    size.width * 0.7f, Offset(size.width / 2, 0f))
            }
            .border(2.dp, Brush.linearGradient(listOf(p.accent, p.accent2)), shape)
            .clickable(remember { MutableInteractionSource() }, null) {}
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        content = content,
    )
}

@Composable
fun VSpace(h: Int) = Spacer(Modifier.height(h.dp))

/** Staggered entrance: slides up and fades in [index] * 60ms after first show. */
@Composable
fun Modifier.enter(index: Int): Modifier {
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(60L * index); a.animateTo(1f, spring(Spring.DampingRatioLowBouncy, Spring.StiffnessLow)) }
    return this.graphicsLayer { alpha = a.value.coerceIn(0f, 1f); translationY = (1f - a.value) * 60f }
}

/** Animated progress bar with gradient fill and gloss. */
@Composable
fun GlowBar(fraction: Float, p: Palette, modifier: Modifier = Modifier, colors: List<Color>? = null, height: Dp = 10.dp) {
    val f by animateFloatAsState(fraction.coerceIn(0f, 1f), tween(450), label = "bar")
    Box(modifier.height(height).clip(CircleShape).background(Color.Black.copy(alpha = 0.35f))) {
        Box(Modifier.fillMaxWidth(f).height(height).clip(CircleShape).background(Brush.horizontalGradient(colors ?: listOf(p.accent, p.accent2)))
            .drawBehind { drawRoundRect(Color.White.copy(alpha = 0.35f), Offset(size.height * 0.3f, size.height * 0.15f), Size(size.width - size.height * 0.6f, size.height * 0.3f), CornerRadius(size.height)) })
    }
}

/** Small state holder to show a one-shot value (e.g. reward popups). */
@Composable
fun <T> rememberOneShot(): Pair<T?, (T?) -> Unit> {
    var v by remember { mutableStateOf<T?>(null) }
    return v to { x: T? -> v = x }
}
