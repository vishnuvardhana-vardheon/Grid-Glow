package com.vardheon.gridglow.ui

import android.app.Activity
import android.widget.Toast
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vardheon.gridglow.GridGlowApp
import com.vardheon.gridglow.R
import com.vardheon.gridglow.ads.BannerAd
import com.vardheon.gridglow.audio.Sfx
import com.vardheon.gridglow.data.Economy
import com.vardheon.gridglow.game.GameEngine
import com.vardheon.gridglow.game.GameMode
import com.vardheon.gridglow.render.GameTheme
import kotlinx.coroutines.launch
import kotlin.math.sin

@Composable
fun HomeScreen(
    p: Palette,
    theme: GameTheme,
    refresh: Int,
    onPlay: (GameMode, Boolean) -> Unit,
    onLevels: () -> Unit,
    onNav: (String) -> Unit,
) {
    val app = GridGlowApp.instance
    val prefs = app.prefs
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var profile by remember(refresh) { mutableStateOf(app.online.profile()) }
    var reward by remember(refresh) { mutableStateOf(Economy.pendingLoginReward(prefs)) }
    var coins by remember(refresh) { mutableStateOf(prefs.coins) }
    val saved = remember(refresh) { prefs.savedGame()?.let { runCatching { GameEngine.restore(it) }.getOrNull() } }

    NeonBackground(p) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            // Top bar: profile + coins
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                val signedIn = profile != null
                Row(Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.3f))
                    .clickable {
                        click()
                        if (!signedIn && app.online.signInAvailable) scope.launch {
                            app.online.signInWithGoogle(ctx as Activity)
                                .onSuccess { profile = it; coins = prefs.coins }
                                .onFailure { Toast.makeText(ctx, R.string.sign_in_failed, Toast.LENGTH_SHORT).show() }
                        } else onNav("settings")
                    }
                    .padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(26.dp).clip(CircleShape).background(Brush.linearGradient(listOf(p.accent, p.accent2))), contentAlignment = Alignment.Center) {
                        Text((profile?.name?.firstOrNull() ?: '★').toString(), color = Color(0xFF0B0820), fontWeight = FontWeight.Black, fontSize = 13.sp)
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(profile?.name?.take(14) ?: if (app.online.signInAvailable) stringResource(R.string.sign_in_google) else stringResource(R.string.streak_days, prefs.loginStreak.coerceAtLeast(1)),
                        color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
                Spacer(Modifier.weight(1f))
                CoinChip(coins, p) { onNav("shop") }
            }

            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                VSpace(8)
                LogoBlocks(theme)
                VSpace(10)
                GlowTitle("GRID GLOW", p, 44)
                Text(stringResource(R.string.tagline), color = Color.White.copy(alpha = 0.7f), fontSize = 15.sp, letterSpacing = 2.sp)
                VSpace(22)

                if (saved != null) {
                    NeonButton("${stringResource(R.string.continue_game)}  ·  ${"%,d".format(saved.score)}", p, Modifier.fillMaxWidth(), leading = "▶") { onPlay(saved.mode, true) }
                    VSpace(12)
                }
                ModeCard(p, "∞", stringResource(R.string.mode_classic), stringResource(R.string.mode_classic_desc), stringResource(R.string.best, "%,d".format(prefs.best(GameMode.CLASSIC))), true) { onPlay(GameMode.CLASSIC, false) }
                VSpace(10)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SmallMode(p, "🗺️", stringResource(R.string.mode_adventure), stringResource(R.string.stars_total, prefs.totalStars()), Modifier.weight(1f), onLevels)
                    SmallMode(p, "⚡", stringResource(R.string.mode_blitz), stringResource(R.string.best, "%,d".format(prefs.best(GameMode.BLITZ))), Modifier.weight(1f)) { onPlay(GameMode.BLITZ, false) }
                }
                VSpace(10)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    val played = prefs.dailyKey == GameMode.todayKey()
                    SmallMode(p, "📅", stringResource(R.string.mode_daily), if (played) stringResource(R.string.best, "%,d".format(prefs.dailyBest)) else stringResource(R.string.streak_days, prefs.dailyStreak), Modifier.weight(1f)) { onPlay(GameMode.DAILY, false) }
                    SmallMode(p, "🏆", stringResource(R.string.weekly_event), stringResource(R.string.best, "%,d".format(if (prefs.weeklyKey == GameMode.weekKey()) prefs.weeklyBest else 0)), Modifier.weight(1f)) { onNav("leaderboard") }
                }
                VSpace(16)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    NavIcon("🛒", stringResource(R.string.shop), p) { onNav("shop") }
                    NavIcon("🏅", stringResource(R.string.leaderboard), p) { onNav("leaderboard") }
                    NavIcon("🎖️", stringResource(R.string.achievements), p) { onNav("achievements") }
                    NavIcon("⚙️", stringResource(R.string.settings), p) { onNav("settings") }
                }
                VSpace(16)
            }
            BannerAd(app.ads)
        }

        reward?.let { (day, amount) ->
            DailyRewardDialog(p, day, amount, app.ads.rewardedReady,
                onClaim = { doubled ->
                    if (doubled) {
                        app.ads.showRewarded(ctx as Activity, "daily_double", onReward = {
                            Economy.claimLoginReward(prefs, true); app.sound.play(Sfx.COIN); coins = prefs.coins; reward = null
                        }, onUnavailable = { Economy.claimLoginReward(prefs, false); coins = prefs.coins; reward = null })
                    } else {
                        Economy.claimLoginReward(prefs, false); app.sound.play(Sfx.COIN); coins = prefs.coins; reward = null
                    }
                })
        }
    }
}

/** Spinning 3D-ish logo made of four glowing blocks. */
@Composable
private fun LogoBlocks(theme: GameTheme) {
    val inf = rememberInfiniteTransition(label = "logo")
    val rot by inf.animateFloat(-12f, 12f, infiniteRepeatable(tween(2600), RepeatMode.Reverse), label = "r")
    val bob by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(1800), RepeatMode.Reverse), label = "b")
    Canvas(Modifier.size(110.dp).graphicsLayer { rotationY = rot * 1.5f; rotationX = 8f; cameraDistance = 16f * density }.rotate(rot * 0.3f)) {
        val s = size.width / 2.3f
        val gap = size.width * 0.06f
        val colors = theme.blocks
        for (i in 0 until 4) {
            val x = (i % 2) * (s + gap) + size.width * 0.05f
            val y = (i / 2) * (s + gap) + size.width * 0.05f + sin((bob + i * 0.25f) * 6.28f) * 4f
            val c = Color(colors[i])
            drawRoundRect(c.copy(alpha = 0.35f), Offset(x - 6, y - 6), Size(s + 12, s + 12), CornerRadius(s * 0.3f))
            drawRoundRect(Brush.linearGradient(listOf(Color.White.copy(alpha = 0.3f).compositeOver(c), c.copy(red = c.red * 0.6f, green = c.green * 0.6f, blue = c.blue * 0.6f)), Offset(x, y), Offset(x + s, y + s)), Offset(x, y), Size(s, s), CornerRadius(s * 0.2f))
            drawRoundRect(Color.White.copy(alpha = 0.45f), Offset(x + s * 0.12f, y + s * 0.08f), Size(s * 0.76f, s * 0.22f), CornerRadius(s * 0.1f))
        }
    }
}

private fun Color.compositeOver(bg: Color): Color {
    val a = alpha
    return Color(red * a + bg.red * (1 - a), green * a + bg.green * (1 - a), blue * a + bg.blue * (1 - a), 1f)
}

@Composable
private fun ModeCard(p: Palette, icon: String, title: String, desc: String, stat: String, hero: Boolean, onClick: () -> Unit) {
    val glow by rememberInfiniteTransition(label = "mc").animateFloat(0.5f, 1f, infiniteRepeatable(tween(1400), RepeatMode.Reverse), label = "g")
    val shape = RoundedCornerShape(26.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape)
            .background(Brush.linearGradient(listOf(p.accent.copy(alpha = 0.35f * glow), p.accent2.copy(alpha = 0.30f))))
            .border(2.dp, Brush.linearGradient(listOf(p.accent, p.accent2)), shape)
            .clickable { click(); onClick() }
            .padding(20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(58.dp).clip(RoundedCornerShape(18.dp)).background(Color.White.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
            Text(icon, fontSize = 30.sp, color = Color.White, fontWeight = FontWeight.Black)
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Black)
            Text(desc, color = Color.White.copy(alpha = 0.8f), fontSize = 13.sp)
            Text(stat, color = p.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
        Text("▶", color = Color.White, fontSize = 28.sp)
    }
}

@Composable
private fun SmallMode(p: Palette, icon: String, title: String, stat: String, modifier: Modifier, onClick: () -> Unit) {
    GlassCard(p, modifier.height(104.dp), onClick = onClick) {
        Text(icon, fontSize = 24.sp)
        Spacer(Modifier.weight(1f))
        Text(title, color = Color.White, fontWeight = FontWeight.Black, fontSize = 16.sp, maxLines = 1)
        Text(stat, color = p.accent, fontSize = 12.sp, maxLines = 1)
    }
}

@Composable
private fun NavIcon(icon: String, label: String, p: Palette, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(78.dp).clip(RoundedCornerShape(16.dp)).clickable { click(); onClick() }.padding(6.dp)) {
        Box(Modifier.size(54.dp).clip(RoundedCornerShape(18.dp)).background(Color.White.copy(alpha = 0.08f)).border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(18.dp)), contentAlignment = Alignment.Center) {
            Text(icon, fontSize = 24.sp)
        }
        VSpace(4)
        Text(label, color = Color.White.copy(alpha = 0.85f), fontSize = 11.sp, maxLines = 1, textAlign = TextAlign.Center)
    }
}

@Composable
private fun DailyRewardDialog(p: Palette, day: Int, amount: Int, adReady: Boolean, onClaim: (Boolean) -> Unit) {
    val rewards = Economy.loginRewards
    Dim(null) {
        ModalCard(p) {
            GlowTitle(stringResource(R.string.daily_reward_title), p, 28)
            VSpace(6)
            Text(stringResource(R.string.daily_reward_desc), color = Color.White.copy(alpha = 0.75f), textAlign = TextAlign.Center, fontSize = 14.sp)
            VSpace(16)
            // 7-day calendar
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (row in 0 until 2) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (col in 0 until 4) {
                        val i = row * 4 + col
                        if (i > 6) { Spacer(Modifier.weight(1f)); continue }
                        val past = i < day; val today = i == day
                        val shape = RoundedCornerShape(14.dp)
                        Column(
                            Modifier.weight(1f).aspectRatio(0.8f).clip(shape)
                                .background(if (today) Brush.verticalGradient(listOf(p.accent, p.accent2)) else Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.08f), Color.White.copy(alpha = 0.04f))))
                                .border(1.dp, if (today) Color.White else Color.White.copy(alpha = 0.12f), shape)
                                .padding(4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                        ) {
                            Text(stringResource(R.string.daily_reward_day, i + 1), fontSize = 10.sp, color = if (today) Color(0xFF0B0820) else Color.White.copy(alpha = 0.7f), fontWeight = FontWeight.Bold)
                            Text(if (past) "✓" else if (i == 6) "🎁" else "🪙", fontSize = 18.sp)
                            Text("${rewards[i]}", fontSize = 12.sp, fontWeight = FontWeight.Black, color = if (today) Color(0xFF0B0820) else p.gold)
                        }
                    }
                }
            }
            VSpace(18)
            NeonButton("${stringResource(R.string.claim)}  +$amount", p, Modifier.fillMaxWidth()) { onClaim(false) }
            if (adReady) {
                VSpace(10)
                NeonButton(stringResource(R.string.claim_double), p, Modifier.fillMaxWidth(), primary = false, leading = "▶") { onClaim(true) }
            }
        }
    }
}
