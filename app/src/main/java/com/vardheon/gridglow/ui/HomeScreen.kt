package com.vardheon.gridglow.ui

import android.app.Activity
import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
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
import com.vardheon.gridglow.data.LuckyWheel
import com.vardheon.gridglow.data.MissionType
import com.vardheon.gridglow.data.Missions
import com.vardheon.gridglow.data.PlayerLevel
import com.vardheon.gridglow.data.WheelPrize
import com.vardheon.gridglow.game.GameEngine
import com.vardheon.gridglow.game.GameMode
import com.vardheon.gridglow.render.GameTheme
import kotlinx.coroutines.launch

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
    var tick by remember { mutableIntStateOf(0) }
    val profile = remember(refresh, tick) { app.online.profile() }
    var reward by remember(refresh) { mutableStateOf(Economy.pendingLoginReward(prefs)) }
    val coins = remember(refresh, tick) { prefs.coins }
    val saved = remember(refresh) { prefs.savedGame()?.let { runCatching { GameEngine.restore(it) }.getOrNull() } }
    var showWheel by remember { mutableStateOf(false) }
    var burstKey by remember { mutableIntStateOf(0) }
    var treasure by remember { mutableStateOf<com.vardheon.gridglow.data.GemChest.Treasure?>(null) }
    val missions = remember(refresh, tick) { Missions.today(prefs) }
    val badgeMissions = remember(refresh, tick) { Missions.unclaimedCount(prefs) }
    val wheelReady = remember(refresh, tick) { LuckyWheel.freeSpinReady(prefs) }

    NeonBackground(p) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            // ---- Top bar: avatar + level, coins
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp).enter(0), verticalAlignment = Alignment.CenterVertically) {
                val lvl = PlayerLevel.level(prefs.xp)
                Row(Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.35f)).clickable { click(); onNav("settings") }
                    .padding(start = 4.dp, end = 14.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(38.dp).clip(CircleShape).background(Brush.linearGradient(listOf(p.accent, p.accent2))).border(2.dp, Color.White, CircleShape),
                        contentAlignment = Alignment.Center) {
                        Text((profile?.name?.firstOrNull() ?: 'G').uppercase(), color = p.ink, fontWeight = FontWeight.Black, fontSize = 18.sp, fontFamily = Display)
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(profile?.name?.take(14) ?: stringResource(R.string.guest), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.player_level, lvl), color = p.gold, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                            Spacer(Modifier.width(6.dp))
                            GlowBar(PlayerLevel.progress(prefs.xp), p, Modifier.width(64.dp), height = 6.dp, colors = listOf(p.gold, Color(0xFFFF9A3D)))
                        }
                    }
                }
                Spacer(Modifier.weight(1f))
                CoinChip(coins, p) { onNav("shop") }
            }

            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.enter(1)) { HeroCube(theme, 112) }
                VSpace(4)
                Box(Modifier.enter(2)) { GlowTitle("GRID GLOW", p, 44) }
                VSpace(16)

                // ---- Main play
                val pulse by rememberInfiniteTransition(label = "play").animateFloat(1f, 1.04f, infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "p")
                if (saved != null) {
                    NeonButton("${stringResource(R.string.continue_game)}  ·  ${"%,d".format(saved.score)}", p, Modifier.fillMaxWidth().enter(3).graphicsLayer { scaleX = pulse; scaleY = pulse }, leading = "▶", height = 64.dp) { onPlay(saved.mode, true) }
                    VSpace(10)
                    NeonButton(stringResource(R.string.new_game), p, Modifier.fillMaxWidth().enter(4), primary = false, height = 52.dp) { prefs.saveGame(null); onPlay(GameMode.CLASSIC, false) }
                } else {
                    NeonButton(stringResource(R.string.play), p, Modifier.fillMaxWidth().enter(3).graphicsLayer { scaleX = pulse; scaleY = pulse }, leading = "▶", height = 68.dp) { onPlay(GameMode.CLASSIC, false) }
                }
                Text(stringResource(R.string.best, "%,d".format(prefs.best(GameMode.CLASSIC))), color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
                VSpace(14)

                // ---- Journey: the one clear "what's next" path
                val next = prefs.unlockedLevel().coerceAtMost(com.vardheon.gridglow.game.Levels.COUNT)
                JourneyCard(p, theme, next, prefs.totalStars(), Modifier.enter(5), onLevels)
                VSpace(10)
                // ---- Quick modes: compact, one tap
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.enter(6)) {
                    val played = prefs.dailyKey == GameMode.todayKey()
                    QuickMode("⚡", stringResource(R.string.mode_blitz), listOf(Color(0xFFFFC93C), Color(0xFFFF7A3D)), Modifier.weight(1f)) { onPlay(GameMode.BLITZ, false) }
                    QuickMode("📅", stringResource(R.string.mode_daily), listOf(Color(0xFF2BD9FE), Color(0xFF6B7CFF)), Modifier.weight(1f), if (played) 0 else 1) { onPlay(GameMode.DAILY, false) }
                    QuickMode("🏆", stringResource(R.string.weekly_event), listOf(Color(0xFFFF4FD8), Color(0xFF9B6BFF)), Modifier.weight(1f)) { onNav("leaderboard") }
                }
                VSpace(12)
                // ---- Gem chest meter
                GemChestCard(p, Modifier.enter(7)) { t ->
                    treasure = t; burstKey++; tick++
                }

                // ---- Missions
                SectionLabel(stringResource(R.string.missions), p)
                GlassCard(p, Modifier.fillMaxWidth().enter(7)) {
                    missions.forEach { m ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                val targetText = if (m.type == MissionType.SCORE || m.type == MissionType.BLITZ) "%,d".format(m.target) else "${m.target}"
                                Text(stringResource(m.type.text, targetText), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 2)
                                VSpace(4)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    GlowBar(m.progress / m.target.toFloat(), p, Modifier.weight(1f), height = 8.dp)
                                    Spacer(Modifier.width(8.dp))
                                    Text("${m.progress.coerceAtMost(m.target)}/${m.target}".let { if (m.target >= 1000) "%,d".format(m.progress.coerceAtMost(m.target)) else it },
                                        color = Color.White.copy(alpha = 0.6f), fontSize = 11.sp)
                                }
                            }
                            Spacer(Modifier.width(10.dp))
                            when {
                                m.claimed -> Text("✓", color = Color(0xFF7CFF6B), fontSize = 22.sp, fontWeight = FontWeight.Black, modifier = Modifier.width(76.dp), textAlign = TextAlign.Center)
                                m.done -> NeonButton("+${m.reward}", p, Modifier.width(76.dp), height = 38.dp, colors = listOf(Color(0xFFFFE680), Color(0xFFFFA800))) {
                                    Missions.claim(prefs, m.slot); app.sound.play(Sfx.COIN); tick++; burstKey++
                                }
                                else -> Row(Modifier.width(76.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                                    CoinIcon(14.dp); Text(" ${m.reward}", color = p.gold, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                }
                            }
                        }
                    }
                    if (Missions.chestReady(prefs)) {
                        VSpace(6)
                        NeonButton(stringResource(R.string.claim_chest), p, Modifier.fillMaxWidth(), leading = "🎁", height = 46.dp) {
                            val c = Missions.claimChest(prefs); app.sound.play(Sfx.WIN); tick++; burstKey++
                            Toast.makeText(ctx, ctx.getString(R.string.coins_earned, c), Toast.LENGTH_SHORT).show()
                        }
                    } else Text(stringResource(R.string.chest_desc), color = Color.White.copy(alpha = 0.5f), fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                }
                VSpace(16)
            }

            // ---- Bottom dock
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)
                .clip(RoundedCornerShape(26.dp)).background(Color.Black.copy(alpha = 0.35f)).border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(26.dp))
                .padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                DockItem("🛒", stringResource(R.string.shop)) { onNav("shop") }
                DockItem("🎡", stringResource(R.string.lucky_wheel), if (wheelReady) 1 else 0) { showWheel = true }
                DockItem("🏅", stringResource(R.string.leaderboard)) { onNav("leaderboard") }
                DockItem("🎖️", stringResource(R.string.achievements), badgeMissions.coerceAtMost(0)) { onNav("achievements") }
                DockItem("⚙️", stringResource(R.string.settings)) { onNav("settings") }
            }
            BannerAd(app.ads)
        }

        reward?.let { (day, amount) ->
            DailyRewardDialog(p, day, amount, app.ads.rewardedReady,
                onClaim = { doubled ->
                    if (doubled) {
                        app.ads.showRewarded(ctx as Activity, "daily_double", onReward = {
                            Economy.claimLoginReward(prefs, true); app.sound.play(Sfx.COIN); tick++; reward = null; burstKey++
                        }, onUnavailable = { Economy.claimLoginReward(prefs, false); tick++; reward = null })
                    } else {
                        Economy.claimLoginReward(prefs, false); app.sound.play(Sfx.COIN); tick++; reward = null; burstKey++
                    }
                })
        }
        if (showWheel) WheelDialog(p) { showWheel = false; tick++; burstKey++ }
        treasure?.let { t -> TreasureDialog(p, t) { treasure = null } }
        CoinBurst(burstKey)
    }
}

@Composable
private fun ModeTile(p: Palette, icon: String, title: String, stat: String, colors: List<Color>, modifier: Modifier, onClick: () -> Unit) {
    GlassCard(p, modifier.height(112.dp), onClick = onClick) {
        Box(Modifier.size(42.dp).clip(RoundedCornerShape(14.dp)).background(Brush.linearGradient(colors))
            .drawBehind { drawRoundRect(Color.White.copy(alpha = 0.3f), Offset(size.width * 0.1f, size.height * 0.08f), androidx.compose.ui.geometry.Size(size.width * 0.8f, size.height * 0.3f), androidx.compose.ui.geometry.CornerRadius(12f)) },
            contentAlignment = Alignment.Center) { Text(icon, fontSize = 22.sp) }
        Spacer(Modifier.weight(1f))
        Text(title, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, maxLines = 1)
        Text(stat, color = colors.first(), fontSize = 12.sp, maxLines = 1, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun DockItem(icon: String, label: String, badge: Int = 0, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(64.dp).clip(RoundedCornerShape(16.dp)).clickable { click(); onClick() }.padding(vertical = 2.dp)) {
        Box {
            Text(icon, fontSize = 24.sp, modifier = Modifier.padding(4.dp))
            if (badge > 0) Badge(badge, Modifier.align(Alignment.TopEnd))
        }
        Text(label, color = Color.White.copy(alpha = 0.85f), fontSize = 10.sp, maxLines = 1, textAlign = TextAlign.Center)
    }
}

@Composable
private fun DailyRewardDialog(p: Palette, day: Int, amount: Int, adReady: Boolean, onClaim: (Boolean) -> Unit) {
    val rewards = Economy.loginRewards
    Dim(null) {
        ModalCard(p) {
            GlowTitle(stringResource(R.string.daily_reward_title), p, 30)
            VSpace(6)
            Text(stringResource(R.string.daily_reward_desc), color = Color.White.copy(alpha = 0.75f), textAlign = TextAlign.Center, fontSize = 14.sp)
            VSpace(16)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (row in 0 until 2) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (col in 0 until 4) {
                        val i = row * 4 + col
                        if (i > 6) { Spacer(Modifier.weight(1f)); continue }
                        val past = i < day; val today = i == day
                        val shape = RoundedCornerShape(16.dp)
                        val glow by rememberInfiniteTransition(label = "d$i").animateFloat(0.9f, 1.06f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "g")
                        Column(
                            Modifier.weight(1f).aspectRatio(0.78f).graphicsLayer { if (today) { scaleX = glow; scaleY = glow } }.clip(shape)
                                .background(if (today) Brush.verticalGradient(listOf(p.accent, p.accent2)) else Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.1f), Color.White.copy(alpha = 0.04f))))
                                .border(if (today) 2.dp else 1.dp, if (today) Color.White else Color.White.copy(alpha = 0.12f), shape).padding(4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                        ) {
                            Text(stringResource(R.string.daily_reward_day, i + 1), fontSize = 10.sp, color = if (today) p.ink else Color.White.copy(alpha = 0.7f), fontWeight = FontWeight.Bold)
                            Text(if (past) "✓" else if (i == 6) "🎁" else "🪙", fontSize = 20.sp)
                            Text("${rewards[i]}", fontSize = 13.sp, fontWeight = FontWeight.Black, color = if (today) p.ink else p.gold)
                        }
                    }
                }
            }
            VSpace(18)
            NeonButton("${stringResource(R.string.claim)}  +$amount", p, Modifier.fillMaxWidth()) { onClaim(false) }
            if (adReady) {
                VSpace(8)
                NeonButton(stringResource(R.string.claim_double), p, Modifier.fillMaxWidth(), primary = false, leading = "▶") { onClaim(true) }
            }
        }
    }
}

/** Spinning prize wheel: free once a day, extra spins with rewarded ads. */
@Composable
private fun WheelDialog(p: Palette, onClose: () -> Unit) {
    val app = GridGlowApp.instance
    val prefs = app.prefs
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val rot = remember { Animatable(0f) }
    var spinning by remember { mutableStateOf(false) }
    var won by remember { mutableStateOf<WheelPrize?>(null) }
    var tick by remember { mutableIntStateOf(0) }
    val prizes = WheelPrize.entries
    val seg = 360f / prizes.size
    val free = remember(tick) { LuckyWheel.freeSpinReady(prefs) }
    val adLeft = remember(tick) { LuckyWheel.adSpinsLeft(prefs) }

    fun spin() {
        val idx = LuckyWheel.roll()
        spinning = true; won = null
        scope.launch {
            // Pointer is at the top (-90°); land segment idx centre under it.
            val target = rot.value - (rot.value % 360f) + 360f * 6 + (360f - (idx * seg + seg / 2))
            var lastSeg = -1
            rot.animateTo(target, tween(4200, easing = androidx.compose.animation.core.CubicBezierEasing(0.12f, 0.8f, 0.2f, 1f))) {
                val s = ((value % 360f) / seg).toInt()
                if (s != lastSeg) { lastSeg = s; app.sound.play(Sfx.SPIN_TICK, 0.6f); app.haptics.tick() }
            }
            LuckyWheel.grant(prefs, prizes[idx]); won = prizes[idx]
            app.sound.play(if (prizes[idx] == WheelPrize.JACKPOT) Sfx.NEW_BEST else Sfx.WIN)
            spinning = false; tick++
        }
    }

    Dim(if (spinning) null else onClose) {
        ModalCard(p) {
            GlowTitle(stringResource(R.string.lucky_wheel), p, 30)
            VSpace(14)
            Box(Modifier.size(260.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(250.dp).graphicsLayer { rotationZ = rot.value }) {
                    val r = size.minDimension / 2
                    prizes.forEachIndexed { i, pr ->
                        val c = Color(pr.color)
                        drawArc(Brush.radialGradient(listOf(c.lighten(0.35f), c), center, r), -90f + i * seg, seg, true)
                        drawArc(Color.White.copy(alpha = 0.5f), -90f + i * seg, seg, true, style = androidx.compose.ui.graphics.drawscope.Stroke(3f))
                        rotate(i * seg + seg / 2, center) {
                            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                                color = android.graphics.Color.parseColor("#1A0F3A"); textSize = r * 0.16f; textAlign = android.graphics.Paint.Align.CENTER
                                typeface = android.graphics.Typeface.DEFAULT_BOLD
                            }
                            drawContext.canvas.nativeCanvas.drawText(pr.label, center.x, center.y - r * 0.62f, paint)
                        }
                    }
                    drawCircle(Color.White, r, style = androidx.compose.ui.graphics.drawscope.Stroke(8f))
                    for (k in 0 until 16) {
                        val a = Math.toRadians(k * 22.5)
                        drawCircle(if (k % 2 == 0) Color(0xFFFFE680) else Color.White, 5f, Offset(center.x + (r - 4f) * kotlin.math.cos(a).toFloat(), center.y + (r - 4f) * kotlin.math.sin(a).toFloat()))
                    }
                    drawCircle(Brush.radialGradient(listOf(Color.White, Color(0xFFFFC93C))), r * 0.16f)
                }
                // Pointer
                Canvas(Modifier.size(30.dp).align(Alignment.TopCenter)) {
                    val path = androidx.compose.ui.graphics.Path().apply { moveTo(size.width / 2, size.height); lineTo(0f, 0f); lineTo(size.width, 0f); close() }
                    drawPath(path, Color.White)
                    drawPath(path, Color(0xFFFF3D6E), style = androidx.compose.ui.graphics.drawscope.Stroke(4f))
                }
            }
            VSpace(12)
            won?.let { w ->
                Text("${stringResource(R.string.you_won)}  ${w.label}${if (w.coins > 0) " 🪙" else ""}", color = p.gold, fontSize = 22.sp, fontWeight = FontWeight.Black, fontFamily = Display)
                VSpace(8)
            }
            when {
                spinning -> Text("…", color = Color.White, fontSize = 22.sp)
                free -> NeonButton(stringResource(R.string.spin_free), p, Modifier.fillMaxWidth(), leading = "🎡") { LuckyWheel.useFree(prefs); spin() }
                adLeft > 0 -> NeonButton(stringResource(R.string.spin_ad, adLeft), p, Modifier.fillMaxWidth(), primary = false, leading = "▶") {
                    app.ads.showRewarded(ctx as Activity, "wheel", onReward = { LuckyWheel.useAd(prefs); spin() },
                        onUnavailable = { Toast.makeText(ctx, R.string.ad_not_ready, Toast.LENGTH_SHORT).show() })
                }
                else -> Text(stringResource(R.string.come_back), color = Color.White.copy(alpha = 0.7f))
            }
            if (!spinning) Text(stringResource(R.string.close), color = Color.White.copy(alpha = 0.6f), modifier = Modifier.clickable { click(); onClose() }.padding(12.dp))
        }
    }
}


@Composable
private fun JourneyCard(p: Palette, theme: GameTheme, next: Int, stars: Int, modifier: Modifier, onClick: () -> Unit) {
    val time = rememberTime()
    GlassCard(p, modifier.fillMaxWidth(), highlight = true, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.journey).uppercase(), color = p.accent, fontSize = 12.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                Text(stringResource(R.string.level_n, next), color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold, fontFamily = Display)
                val goal = com.vardheon.gridglow.game.Levels.goal(next)
                Text(if (goal == com.vardheon.gridglow.game.LevelGoal.GEMS) stringResource(R.string.goal_gems, com.vardheon.gridglow.game.Levels.gemTarget(next))
                     else stringResource(R.string.target, "%,d".format(com.vardheon.gridglow.game.Levels.target(next))),
                    color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp)
                Text("★ $stars", color = p.gold, fontSize = 14.sp, fontWeight = FontWeight.Black)
            }
            // Mini path preview: 4 nodes climbing to the current level.
            Canvas(Modifier.size(width = 120.dp, height = 84.dp)) {
                val t = time.value
                val pts = List(4) { i -> Offset(size.width * (0.12f + i * 0.26f), size.height * (0.85f - i * 0.22f) + kotlin.math.sin(i * 1.7f) * 6f) }
                for (i in 0 until 3) {
                    val a = pts[i]; val b = pts[i + 1]
                    for (k in 0..6) { val f = k / 6f; drawCircle(Color.White.copy(alpha = 0.35f), 2.2f, Offset(a.x + (b.x - a.x) * f, a.y + (b.y - a.y) * f)) }
                }
                pts.forEachIndexed { i, o ->
                    val done = i < 3
                    val r = if (done) 10f else 15f + 2f * kotlin.math.sin(t * 4f)
                    if (!done) drawCircle(p.accent.copy(alpha = 0.3f), r * 1.8f, o)
                    drawCircle(if (done) Color(theme.blocks[i]) else Color.White, r, o)
                    drawCircle(Color.White.copy(alpha = 0.6f), r * 0.35f, Offset(o.x - r * 0.3f, o.y - r * 0.3f))
                }
            }
            Text("›", color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun QuickMode(icon: String, label: String, colors: List<Color>, modifier: Modifier, badge: Int = 0, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Box(modifier) {
        Column(Modifier.fillMaxWidth().clip(shape).background(Brush.verticalGradient(listOf(colors.first().copy(alpha = 0.35f), colors.last().copy(alpha = 0.18f))))
            .border(1.5.dp, Brush.linearGradient(colors), shape).clickable { click(); onClick() }.padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Text(icon, fontSize = 26.sp)
            Text(label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
        if (badge > 0) Badge(badge, Modifier.align(Alignment.TopEnd))
    }
}

@Composable
private fun GemChestCard(p: Palette, modifier: Modifier, onOpened: (com.vardheon.gridglow.data.GemChest.Treasure) -> Unit) {
    val prefs = GridGlowApp.instance.prefs
    var tick by remember { mutableIntStateOf(0) }
    val ready = remember(tick) { com.vardheon.gridglow.data.GemChest.ready(prefs) }
    val prog = remember(tick) { com.vardheon.gridglow.data.GemChest.progress(prefs) }
    val wobble by rememberInfiniteTransition(label = "chest").animateFloat(-8f, 8f, infiniteRepeatable(tween(260), RepeatMode.Reverse), label = "w")
    GlassCard(p, modifier.fillMaxWidth(), highlight = ready, onClick = if (ready) ({
        com.vardheon.gridglow.data.GemChest.open(prefs)?.let { GridGlowApp.instance.sound.play(Sfx.CHEST); onOpened(it) }; tick++
    }) else null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("🧰", fontSize = 34.sp, modifier = Modifier.graphicsLayer { rotationZ = if (ready) wobble else 0f })
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.gem_chest), color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                VSpace(4)
                GlowBar(prog, p, Modifier.fillMaxWidth(), colors = listOf(Color(0xFF8FF3FF), Color(0xFF2B8CFF)), height = 10.dp)
                VSpace(2)
                Text(if (ready) stringResource(R.string.tap_to_open) else "💎 ${prefs.gemChest.coerceAtMost(com.vardheon.gridglow.data.GemChest.SIZE)}/${com.vardheon.gridglow.data.GemChest.SIZE}",
                    color = if (ready) p.gold else Color.White.copy(alpha = 0.6f), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** Chest-opening reveal: lid pop, light rays, reward list. */
@Composable
private fun TreasureDialog(p: Palette, t: com.vardheon.gridglow.data.GemChest.Treasure, onClose: () -> Unit) {
    val time = rememberTime()
    val pop = remember { Animatable(0f) }
    LaunchedEffect(Unit) { pop.animateTo(1f, androidx.compose.animation.core.spring(0.35f, 200f)) }
    Dim(onClose) {
        ModalCard(p) {
            Box(Modifier.size(170.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(170.dp)) {
                    val tt = time.value
                    rotate(tt * 40f) {
                        for (k in 0 until 12) {
                            val a = Math.toRadians(k * 30.0)
                            drawLine(Brush.linearGradient(listOf(p.gold.copy(alpha = 0.7f), Color.Transparent), center,
                                Offset(center.x + kotlin.math.cos(a).toFloat() * size.width / 2, center.y + kotlin.math.sin(a).toFloat() * size.height / 2)),
                                center, Offset(center.x + kotlin.math.cos(a).toFloat() * size.width / 2, center.y + kotlin.math.sin(a).toFloat() * size.height / 2), 14f)
                        }
                    }
                }
                Text("🧰", fontSize = 72.sp, modifier = Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value })
            }
            GlowTitle(stringResource(R.string.you_won), p, 30)
            VSpace(10)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                RewardPill("🪙", "+${t.coins}", p.gold)
                if (t.bombs > 0) RewardPill("💣", "+${t.bombs}", Color.White)
                if (t.undos > 0) RewardPill("↶", "+${t.undos}", Color.White)
                if (t.rotates > 0) RewardPill("🔄", "+${t.rotates}", Color.White)
            }
            VSpace(18)
            NeonButton(stringResource(R.string.claim), p, Modifier.fillMaxWidth(), onClick = onClose)
        }
    }
}

@Composable
private fun RewardPill(icon: String, text: String, color: Color) {
    Row(Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.35f)).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(icon, fontSize = 18.sp); Spacer(Modifier.width(4.dp))
        Text(text, color = color, fontWeight = FontWeight.Black, fontSize = 16.sp)
    }
}

/** Coins burst from the centre and arc into the coin counter (top-right). */
@Composable
fun CoinBurst(key: Int) {
    if (key == 0) return
    val anim = remember(key) { Animatable(0f) }
    LaunchedEffect(key) {
        anim.snapTo(0f); anim.animateTo(1f, tween(1100))
    }
    if (anim.value >= 1f) return
    Canvas(Modifier.fillMaxSize()) {
        val start = Offset(size.width / 2, size.height * 0.5f)
        val end = Offset(size.width - 70.dp.toPx(), 40.dp.toPx())
        for (i in 0 until 14) {
            val delay = i * 0.035f
            val k = ((anim.value - delay) / (1f - 0.5f)).coerceIn(0f, 1f)
            if (k <= 0f || k >= 1f) continue
            val e = k * k * (3 - 2 * k)
            val spread = Offset(kotlin.math.cos(i * 0.9f) * 120f, kotlin.math.sin(i * 1.3f) * 90f - 80f)
            val ctrl = Offset(start.x + spread.x * 2.2f, start.y + spread.y * 2.2f)
            val x = (1 - e) * (1 - e) * start.x + 2 * (1 - e) * e * ctrl.x + e * e * end.x
            val y = (1 - e) * (1 - e) * start.y + 2 * (1 - e) * e * ctrl.y + e * e * end.y
            val r = 11.dp.toPx() * (1f - e * 0.4f)
            drawCircle(Color(0xFFB36B00), r, Offset(x, y + r * 0.12f))
            drawCircle(Brush.linearGradient(listOf(Color(0xFFFFF0A0), Color(0xFFFFB800)), Offset(x - r, y - r), Offset(x + r, y + r)), r * 0.92f, Offset(x, y))
            drawCircle(Color.White.copy(alpha = 0.7f), r * 0.25f, Offset(x - r * 0.35f, y - r * 0.35f))
        }
    }
}
