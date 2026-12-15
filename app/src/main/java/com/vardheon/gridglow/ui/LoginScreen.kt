package com.vardheon.gridglow.ui

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vardheon.gridglow.BuildConfig
import com.vardheon.gridglow.GridGlowApp
import com.vardheon.gridglow.R
import com.vardheon.gridglow.audio.Sfx
import com.vardheon.gridglow.render.GameTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * First screen: animated 3D block cube, the pitch, and Google sign-in.
 * "Play as guest" stays available so Play reviewers and offline players can
 * always reach the game (Play policy requires reviewers can access the app).
 */
@Composable
fun LoginScreen(p: Palette, theme: GameTheme, onDone: () -> Unit) {
    val app = GridGlowApp.instance
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    NeonBackground(p) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.weight(0.6f))
            Box(Modifier.enter(0)) { HeroCube(theme) }
            VSpace(18)
            Box(Modifier.enter(1)) { GlowTitle("GRID GLOW", p, 50) }
            Text(stringResource(R.string.tagline), color = Color.White.copy(alpha = 0.8f), fontSize = 17.sp, letterSpacing = 2.sp, modifier = Modifier.enter(2))
            VSpace(22)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.enter(3)) {
                FeatureChip("☁", stringResource(R.string.feature_cloud), p)
                FeatureChip("🏆", stringResource(R.string.feature_ranks), p)
                FeatureChip("🎁", stringResource(R.string.feature_rewards), p)
            }
            Spacer(Modifier.weight(1f))

            Text(stringResource(R.string.login_sub), color = Color.White.copy(alpha = 0.75f), fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.enter(4))
            VSpace(14)
            Box(Modifier.enter(5)) {
                GoogleButton(stringResource(if (busy) R.string.signing_in else R.string.continue_google), busy) {
                    if (busy) return@GoogleButton
                    error = null
                    if (!app.online.signInAvailable) { error = ctx.getString(R.string.sign_in_unavailable); return@GoogleButton }
                    busy = true
                    scope.launch {
                        app.online.signInWithGoogle(ctx as Activity)
                            .onSuccess { app.sound.play(Sfx.LEVEL_UP); app.prefs.guestChosen = false; onDone() }
                            .onFailure { error = ctx.getString(R.string.sign_in_failed) }
                        busy = false
                    }
                }
            }
            if (error != null) {
                VSpace(10)
                Text(error!!, color = Color(0xFFFFB4B4), fontSize = 13.sp, textAlign = TextAlign.Center)
            }
            VSpace(14)
            Text(stringResource(R.string.play_guest), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.enter(6).clip(CircleShape).clickable { click(); app.prefs.guestChosen = true; onDone() }.padding(horizontal = 20.dp, vertical = 10.dp))
            Text(stringResource(R.string.guest_note), color = Color.White.copy(alpha = 0.5f), fontSize = 12.sp)
            VSpace(16)
            Text(stringResource(R.string.login_legal), color = Color.White.copy(alpha = 0.55f), fontSize = 12.sp, textAlign = TextAlign.Center,
                textDecoration = TextDecoration.Underline,
                modifier = Modifier.clickable { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(BuildConfig.PRIVACY_POLICY_URL))) }.padding(6.dp))
            VSpace(12)
        }
    }
}

@Composable
private fun FeatureChip(icon: String, label: String, p: Palette) {
    Row(Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.08f)).border(1.dp, Color.White.copy(alpha = 0.15f), CircleShape)
        .padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(icon, fontSize = 13.sp); Spacer(Modifier.width(5.dp))
        Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** White Google-style sign-in button with the four-colour G mark. */
@Composable
private fun GoogleButton(text: String, busy: Boolean, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val shape = RoundedCornerShape(30.dp)
    Box(Modifier.fillMaxWidth().height(64.dp)) {
        Box(Modifier.fillMaxWidth().height(58.dp).offset(y = 6.dp).clip(shape).background(Color(0xFFB9C2D6)))
        Row(
            Modifier.fillMaxWidth().height(58.dp).offset(y = if (pressed) 6.dp else 0.dp).clip(shape).background(Color.White)
                .clickable(src, null) { click(); onClick() }.padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
        ) {
            if (busy) CircularProgressIndicator(Modifier.size(22.dp), color = Color(0xFF4285F4), strokeWidth = 3.dp)
            else GoogleMark(24.dp)
            Spacer(Modifier.width(14.dp))
            Text(text, color = Color(0xFF1F1F1F), fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun GoogleMark(size: androidx.compose.ui.unit.Dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width * 0.2f
        val inset = w / 2
        val arcSize = Size(this.size.width - w, this.size.height - w)
        val tl = Offset(inset, inset)
        drawArc(Color(0xFFEA4335), -150f, 105f, false, tl, arcSize, style = Stroke(w))
        drawArc(Color(0xFFFBBC05), 150f, 60f, false, tl, arcSize, style = Stroke(w))
        drawArc(Color(0xFF34A853), 60f, 90f, false, tl, arcSize, style = Stroke(w))
        drawArc(Color(0xFF4285F4), -45f, 105f, false, tl, arcSize, style = Stroke(w))
        drawRect(Color(0xFF4285F4), Offset(this.size.width / 2, this.size.height / 2 - w / 2), Size(this.size.width / 2 - inset * 0.2f, w))
    }
}

/** A 3x3x3-looking cube of glossy blocks that assembles, then slowly tumbles. */
@Composable
fun HeroCube(theme: GameTheme, sizeDp: Int = 150) {
    val time = rememberTime()
    val build = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(150); build.animateTo(1f, spring(Spring.DampingRatioLowBouncy, Spring.StiffnessVeryLow)) }
    Canvas(Modifier.size(sizeDp.dp).graphicsLayer {
        val t = time.value
        rotationY = sin(t * 0.6f) * 28f
        rotationX = 14f + sin(t * 0.45f) * 8f
        cameraDistance = 14f * density
    }) {
        val t = time.value
        val n = 3
        val s = size.width / (n + 0.9f)
        val gap = s * 0.12f
        val origin = (size.width - (n * s + (n - 1) * gap)) / 2
        for (r in 0 until n) for (c in 0 until n) {
            val i = r * n + c
            val k = ((build.value * 1.6f - i * 0.07f)).coerceIn(0f, 1f)
            if (k <= 0f) continue
            val bob = sin(t * 2f + i * 0.7f) * s * 0.04f
            val x = origin + c * (s + gap)
            val y = origin + r * (s + gap) - (1f - k) * size.height * 0.6f + bob
            val col = Color(theme.blocks[(i * 3) % theme.blocks.size])
            val sc = 0.6f + 0.4f * k
            val ss = s * sc
            val ox = x + (s - ss) / 2; val oy = y + (s - ss) / 2
            drawRoundRect(col.copy(alpha = 0.35f), Offset(ox - ss * 0.1f, oy - ss * 0.1f), Size(ss * 1.2f, ss * 1.2f), CornerRadius(ss * 0.3f))
            drawRoundRect(Color(col.red * 0.5f, col.green * 0.5f, col.blue * 0.5f), Offset(ox, oy + ss * 0.08f), Size(ss, ss), CornerRadius(ss * 0.22f))
            drawRoundRect(Brush.linearGradient(listOf(col.lighten(0.4f), col), Offset(ox, oy), Offset(ox + ss, oy + ss)), Offset(ox, oy), Size(ss, ss * 0.92f), CornerRadius(ss * 0.22f))
            drawRoundRect(Color.White.copy(alpha = 0.45f), Offset(ox + ss * 0.12f, oy + ss * 0.08f), Size(ss * 0.76f, ss * 0.24f), CornerRadius(ss * 0.12f))
            // Orbiting spark
            val a = t * 1.4f + i * (2 * PI.toFloat() / 9)
            if (i % 3 == 0) drawCircle(Color.White.copy(alpha = 0.7f), s * 0.05f, Offset(size.width / 2 + cos(a) * size.width * 0.55f, size.height / 2 + sin(a) * size.height * 0.2f))
        }
    }
}
