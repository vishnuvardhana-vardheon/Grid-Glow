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
import androidx.compose.foundation.layout.offset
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
    val pending = remember(refresh, tick) { Economy.pendingLoginReward(prefs) }
    var showDaily by remember(refresh) { mutableStateOf(Economy.pendingLoginReward(prefs) != null) }
    val coins = remember(refresh, tick) { prefs.coins }
    val saved = remember(refresh) { prefs.savedGame()?.let { runCatching { GameEngine.restore(it) }.getOrNull() } }
    var showWheel by remember { mutableStateOf(false) }
    var showMissions by remember { mutableStateOf(false) }
    var showChest by remember { mutableStateOf(false) }
    var burstKey by remember { mutableIntStateOf(0) }
    var treasure by remember { mutableStateOf<com.vardheon.gridglow.data.GemChest.Treasure?>(null) }
    val badgeMissions = remember(refresh, tick) { Missions.unclaimedCount(prefs) }
    val wheelReady = remember(refresh, tick) { LuckyWheel.freeSpinReady(prefs) }
    val chestReady = remember(refresh, tick) { com.vardheon.gridglow.data.GemChest.ready(prefs) }
    var soundOn by remember { mutableStateOf(prefs.sound) }

    MenuBackground {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            // ---- Top bar: profile, coins, sound, settings
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp).enter(0), verticalAlignment = Alignment.CenterVertically) {
                ProfileChip(profile?.name ?: stringResource(R.string.guest), PlayerLevel.level(prefs.xp), PlayerLevel.progress(prefs.xp), Modifier.weight(1f)) { onNav("settings") }
                Spacer(Modifier.width(8.dp))
                CoinChip(coins, p) { onNav("shop") }
                Spacer(Modifier.width(8.dp))
                GlassIconButton(if (soundOn) GameIcon.SOUND_ON else GameIcon.SOUND_OFF, 42.dp) {
                    soundOn = !soundOn; prefs.sound = soundOn; prefs.music = soundOn
                    app.sound.sfxEnabled = soundOn; app.sound.musicEnabled = soundOn
                }
            }

            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                // ---- Hero row: left orbs | logo | right orbs
                Box(Modifier.fillMaxWidth().height(262.dp)) {
                    Column(Modifier.align(Alignment.TopStart).enter(1), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        JewelOrb(stringResource(R.string.orb_daily), GameIcon.GIFT, Jewel.RUBY, size = 60.dp, badge = if (pending != null) -1 else 0,
                            motion = if (pending != null) OrbMotion.WIGGLE else OrbMotion.NONE) { showDaily = true }
                        JewelOrb(stringResource(R.string.orb_spin), GameIcon.WHEEL, Jewel.AMETHYST, size = 60.dp, badge = if (wheelReady) -1 else 0,
                            motion = if (wheelReady) OrbMotion.SPIN else OrbMotion.NONE) { showWheel = true }
                        JewelOrb(stringResource(R.string.orb_chest), GameIcon.CHEST, Jewel.AMBER, size = 60.dp, badge = if (chestReady) -1 else 0,
                            motion = if (chestReady) OrbMotion.BOUNCE else OrbMotion.NONE) { showChest = true }
                    }
                    Column(Modifier.align(Alignment.TopEnd).enter(1), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        JewelOrb(stringResource(R.string.orb_missions), GameIcon.TARGET, Jewel.SAPPHIRE, size = 60.dp, badge = badgeMissions,
                            motion = if (badgeMissions > 0) OrbMotion.PULSE else OrbMotion.NONE) { showMissions = true }
                        JewelOrb(stringResource(R.string.orb_ranks), GameIcon.TROPHY, Jewel.EMERALD, size = 60.dp) { onNav("leaderboard") }
                        JewelOrb(stringResource(R.string.orb_awards), GameIcon.MEDAL, Jewel.TEAL, size = 60.dp) { onNav("achievements") }
                    }
                    Column(Modifier.align(Alignment.Center).enter(2), horizontalAlignment = Alignment.CenterHorizontally) {
                        HeroCube(theme, 150)
                    }
                }
                Box(Modifier.offset(y = (-6).dp).enter(3)) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Logo3D("GRID GLOW", 50)
                        Ribbon(stringResource(R.string.block_puzzle), Modifier.padding(top = 4.dp))
                    }
                }
                Column(Modifier.padding(top = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    // ---- Primary action
                    if (saved != null) {
                        RoyalBanner(stringResource(R.string.continue_game), stringResource(R.string.score) + " " + "%,d".format(saved.score), GameIcon.PLAY, Jewel.RUBY,
                            modifier = Modifier.enter(4)) { onPlay(saved.mode, true) }
                    } else {
                        RoyalBanner(stringResource(R.string.play), stringResource(R.string.best, "%,d".format(prefs.best(GameMode.CLASSIC))), GameIcon.BLOCKS, Jewel.RUBY,
                            modifier = Modifier.enter(4)) { onPlay(GameMode.CLASSIC, false) }
                    }
                    VSpace(14)
                    // ---- Mode tiles
                    val next = prefs.unlockedLevel().coerceAtMost(com.vardheon.gridglow.game.Levels.COUNT)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.enter(5)) {
                        RoyalTile(stringResource(R.string.journey), stringResource(R.string.level_n, next), GameIcon.MAP, Jewel.EMERALD, modifier = Modifier.weight(1f), onClick = onLevels)
                        RoyalTile(stringResource(R.string.mode_blitz), stringResource(R.string.best, "%,d".format(prefs.best(GameMode.BLITZ))), GameIcon.BOLT, Jewel.SAPPHIRE, modifier = Modifier.weight(1f)) { onPlay(GameMode.BLITZ, false) }
                    }
                    VSpace(12)
                    val played = prefs.dailyKey == GameMode.todayKey()
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.enter(6)) {
                        RoyalTile(stringResource(R.string.mode_daily), if (played) stringResource(R.string.best, "%,d".format(prefs.dailyBest)) else stringResource(R.string.streak_days, prefs.dailyStreak),
                            GameIcon.CALENDAR, Jewel.TEAL, height = 112.dp, modifier = Modifier.weight(1f), badge = if (played) 0 else 1) { onPlay(GameMode.DAILY, false) }
                        RoyalTile(stringResource(R.string.weekly_event), stringResource(R.string.best, "%,d".format(if (prefs.weeklyKey == GameMode.weekKey()) prefs.weeklyBest else 0)),
                            GameIcon.CROWN, Jewel.AMBER, height = 112.dp, modifier = Modifier.weight(1f)) { onNav("leaderboard") }
                    }
                    VSpace(14)
                    // ---- Secondary pills
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.enter(7)) {
                        RoyalPill(stringResource(R.string.shop), GameIcon.SHOP, Jewel.AMETHYST, modifier = Modifier.weight(1f)) { onNav("shop") }
                        RoyalPill(stringResource(R.string.settings), GameIcon.GEAR, Jewel.AMBER, modifier = Modifier.weight(1f)) { onNav("settings") }
                    }
                }
            }
            BannerAd(app.ads)
        }

        if (showDaily) DailyRewardDialog(p, pending?.first ?: ((prefs.loginStreak - 1).coerceAtLeast(0) % 7), pending?.second ?: 0, app.ads.rewardedReady, claimed = pending == null,
            onClose = { showDaily = false },
            onClaim = { doubled ->
                if (doubled) {
                    app.ads.showRewarded(ctx as Activity, "daily_double", onReward = {
                        Economy.claimLoginReward(prefs, true); app.sound.play(Sfx.COIN); tick++; showDaily = false; burstKey++
                    }, onUnavailable = { Economy.claimLoginReward(prefs, false); tick++; showDaily = false; burstKey++ })
                } else {
                    Economy.claimLoginReward(prefs, false); app.sound.play(Sfx.COIN); tick++; showDaily = false; burstKey++
                }
            })
        if (showWheel) WheelDialog(p) { showWheel = false; tick++; burstKey++ }
        if (showMissions) MissionsDialog(p, onClaimed = { tick++; burstKey++ }) { showMissions = false; tick++ }
        if (showChest) ChestDialog(p, onOpened = { t -> showChest = false; treasure = t; tick++; burstKey++ }) { showChest = false }
        treasure?.let { t -> TreasureDialog(p, t) { treasure = null } }
        CoinBurst(burstKey)
    }
}

/** Avatar with gold ring, name, level medal and XP bar. */
@Composable
private fun ProfileChip(name: String, level: Int, progress: Float, modifier: Modifier, onClick: () -> Unit) {
    Row(modifier.clip(RoundedCornerShape(40.dp)).background(Brush.horizontalGradient(listOf(Color(0xFF2A1470), Color(0xFF3A1F8C))))
        .border(2.dp, Brush.horizontalGradient(listOf(Gold.light, Gold.dark)), RoundedCornerShape(40.dp))
        .clickable { click(); onClick() }.padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(Gold.rim).padding(2.5.dp).clip(CircleShape)
            .background(Brush.linearGradient(listOf(Color(0xFFB57BFF), Color(0xFFFF4FD8)))), contentAlignment = Alignment.Center) {
            Text(name.first().uppercase(), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Black, fontFamily = Display)
        }
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f).padding(end = 10.dp)) {
            Text(name, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically) {
                GameIconView(GameIcon.MEDAL, 14.dp, tint = Gold.mid)
                Text(" ${stringResource(R.string.player_level, level).uppercase()}", color = Gold.mid, fontSize = 12.sp, fontWeight = FontWeight.Black)
                Spacer(Modifier.width(6.dp))
                GlowBar(progress, p = Palette.from(com.vardheon.gridglow.render.Themes.NEON), modifier = Modifier.weight(1f), height = 6.dp, colors = listOf(Gold.light, Gold.mid))
            }
        }
    }
}

@Composable
private fun MissionsDialog(p: Palette, onClaimed: () -> Unit, onClose: () -> Unit) {
    val app = GridGlowApp.instance
    val prefs = app.prefs
    var tick by remember { mutableIntStateOf(0) }
    val missions = remember(tick) { Missions.today(prefs) }
    Dim(onClose) {
        ModalCard(p) {
            Medallion(GameIcon.TARGET, 64.dp, Jewel.SAPPHIRE)
            VSpace(8)
            GlowTitle(stringResource(R.string.missions), p, 28)
            VSpace(12)
            missions.forEach { m ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp).clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.07f)).padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        val targetText = if (m.type == MissionType.SCORE || m.type == MissionType.BLITZ) "%,d".format(m.target) else "${m.target}"
                        Text(stringResource(m.type.text, targetText), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 2)
                        VSpace(6)
                        GlowBar(m.progress / m.target.toFloat(), p, Modifier.fillMaxWidth(), height = 8.dp)
                    }
                    Spacer(Modifier.width(10.dp))
                    when {
                        m.claimed -> Box(Modifier.size(40.dp).clip(CircleShape).background(Color(0xFF2BAA6B)), contentAlignment = Alignment.Center) { GameIconView(GameIcon.CHECK, 22.dp) }
                        m.done -> NeonButton("+${m.reward}", p, Modifier.width(84.dp), height = 40.dp, colors = listOf(Color(0xFFFFE680), Color(0xFFFFA800))) {
                            Missions.claim(prefs, m.slot); app.sound.play(Sfx.COIN); tick++; onClaimed()
                        }
                        else -> Row(verticalAlignment = Alignment.CenterVertically) { StarCoin(18.dp); Text(" ${m.reward}", color = p.gold, fontWeight = FontWeight.Black) }
                    }
                }
            }
            VSpace(8)
            if (Missions.chestReady(prefs)) {
                NeonButton(stringResource(R.string.claim_chest), p, Modifier.fillMaxWidth(), height = 50.dp) {
                    Missions.claimChest(prefs); app.sound.play(Sfx.WIN); tick++; onClaimed()
                }
            } else Text(stringResource(R.string.chest_desc), color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp, textAlign = TextAlign.Center)
            Text(stringResource(R.string.close), color = Color.White.copy(alpha = 0.7f), modifier = Modifier.clickable { click(); onClose() }.padding(12.dp))
        }
    }
}

@Composable
private fun ChestDialog(p: Palette, onOpened: (com.vardheon.gridglow.data.GemChest.Treasure) -> Unit, onClose: () -> Unit) {
    val prefs = GridGlowApp.instance.prefs
    val ready = com.vardheon.gridglow.data.GemChest.ready(prefs)
    val wobble by rememberInfiniteTransition(label = "chest").animateFloat(-8f, 8f, infiniteRepeatable(tween(240), RepeatMode.Reverse), label = "w")
    Dim(onClose) {
        ModalCard(p) {
            Box(Modifier.graphicsLayer { rotationZ = if (ready) wobble else 0f }) { Medallion(GameIcon.CHEST, 96.dp, Jewel.AMBER) }
            VSpace(10)
            GlowTitle(stringResource(R.string.gem_chest), p, 28)
            VSpace(8)
            Text(stringResource(R.string.chest_info), color = Color.White.copy(alpha = 0.75f), textAlign = TextAlign.Center, fontSize = 14.sp)
            VSpace(14)
            Row(verticalAlignment = Alignment.CenterVertically) {
                GameIconView(GameIcon.GEM, 22.dp, tint = Color(0xFF8FF3FF))
                Spacer(Modifier.width(8.dp))
                GlowBar(com.vardheon.gridglow.data.GemChest.progress(prefs), p, Modifier.weight(1f), colors = listOf(Color(0xFF8FF3FF), Color(0xFF2B8CFF)), height = 14.dp)
                Text("  ${prefs.gemChest.coerceAtMost(com.vardheon.gridglow.data.GemChest.SIZE)}/${com.vardheon.gridglow.data.GemChest.SIZE}", color = Color.White, fontWeight = FontWeight.Black)
            }
            VSpace(18)
            if (ready) NeonButton(stringResource(R.string.tap_to_open), p, Modifier.fillMaxWidth(), icon = GameIcon.CHEST) {
                com.vardheon.gridglow.data.GemChest.open(prefs)?.let { GridGlowApp.instance.sound.play(Sfx.CHEST); onOpened(it) }
            } else NeonButton(stringResource(R.string.close), p, Modifier.fillMaxWidth(), primary = false, onClick = onClose)
        }
    }
}

@Composable
private fun DailyRewardDialog(p: Palette, day: Int, amount: Int, adReady: Boolean, claimed: Boolean = false, onClose: () -> Unit = {}, onClaim: (Boolean) -> Unit) {
    val rewards = Economy.loginRewards
    Dim(if (claimed) onClose else null) {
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
                        val past = i < day || (claimed && i == day); val today = i == day && !claimed
                        val shape = RoundedCornerShape(16.dp)
                        val glow by rememberInfiniteTransition(label = "d$i").animateFloat(0.9f, 1.06f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "g")
                        Column(
                            Modifier.weight(1f).aspectRatio(0.78f).graphicsLayer { if (today) { scaleX = glow; scaleY = glow } }.clip(shape)
                                .background(if (today) Brush.verticalGradient(listOf(p.accent, p.accent2)) else Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.1f), Color.White.copy(alpha = 0.04f))))
                                .border(if (today) 2.dp else 1.dp, if (today) Color.White else Color.White.copy(alpha = 0.12f), shape).padding(4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                        ) {
                            Text(stringResource(R.string.daily_reward_day, i + 1), fontSize = 10.sp, color = if (today) p.ink else Color.White.copy(alpha = 0.7f), fontWeight = FontWeight.Bold)
                            when {
                                past -> GameIconView(GameIcon.CHECK, 22.dp, tint = Color(0xFF7CFF6B))
                                i == 6 -> GameIconView(GameIcon.GIFT, 24.dp, tint = if (today) p.ink else Color(0xFFFF7AA2))
                                else -> StarCoin(22.dp)
                            }
                            Text("${rewards[i]}", fontSize = 13.sp, fontWeight = FontWeight.Black, color = if (today) p.ink else p.gold)
                        }
                    }
                }
            }
            VSpace(18)
            if (claimed) {
                Text(stringResource(R.string.come_back_reward), color = Color.White.copy(alpha = 0.8f), textAlign = TextAlign.Center)
                VSpace(10)
                NeonButton(stringResource(R.string.close), p, Modifier.fillMaxWidth(), primary = false, onClick = onClose)
            } else NeonButton("${stringResource(R.string.claim)}  +$amount", p, Modifier.fillMaxWidth(), icon = GameIcon.GIFT) { onClaim(false) }
            if (adReady && !claimed) {
                VSpace(8)
                NeonButton(stringResource(R.string.claim_double), p, Modifier.fillMaxWidth(), primary = false, icon = GameIcon.VIDEO) { onClaim(true) }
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
                            val ic = when (pr) { WheelPrize.BOMB -> GameIcon.BOMB; WheelPrize.UNDO -> GameIcon.UNDO; WheelPrize.ROTATE -> GameIcon.ROTATE; else -> null }
                            if (ic == null) drawContext.canvas.nativeCanvas.drawText(pr.label, center.x, center.y - r * 0.62f, paint)
                            else {
                                val isz = r * 0.3f
                                drawContext.transform.translate(center.x - isz / 2, center.y - r * 0.72f - isz / 2)
                                drawContext.transform.scale(isz / size.width, isz / size.height, Offset.Zero)
                                drawIcon(ic, Color(0xFF1A0F3A))
                                drawContext.transform.scale(size.width / isz, size.height / isz, Offset.Zero)
                                drawContext.transform.translate(-(center.x - isz / 2), -(center.y - r * 0.72f - isz / 2))
                            }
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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${stringResource(R.string.you_won)}  ", color = p.gold, fontSize = 22.sp, fontWeight = FontWeight.Black, fontFamily = Display)
                    if (w.coins > 0) { Text(w.label, color = p.gold, fontSize = 22.sp, fontWeight = FontWeight.Black, fontFamily = Display); Spacer(Modifier.width(6.dp)); StarCoin(24.dp) }
                    else GameIconView(when (w) { WheelPrize.BOMB -> GameIcon.BOMB; WheelPrize.UNDO -> GameIcon.UNDO; else -> GameIcon.ROTATE }, 28.dp)
                }
                VSpace(8)
            }
            when {
                spinning -> Text("…", color = Color.White, fontSize = 22.sp)
                free -> NeonButton(stringResource(R.string.spin_free), p, Modifier.fillMaxWidth(), icon = GameIcon.WHEEL) { LuckyWheel.useFree(prefs); spin() }
                adLeft > 0 -> NeonButton(stringResource(R.string.spin_ad, adLeft), p, Modifier.fillMaxWidth(), primary = false, icon = GameIcon.VIDEO) {
                    app.ads.showRewarded(ctx as Activity, "wheel", onReward = { LuckyWheel.useAd(prefs); spin() },
                        onUnavailable = { Toast.makeText(ctx, R.string.ad_not_ready, Toast.LENGTH_SHORT).show() })
                }
                else -> Text(stringResource(R.string.come_back), color = Color.White.copy(alpha = 0.7f))
            }
            if (!spinning) Text(stringResource(R.string.close), color = Color.White.copy(alpha = 0.6f), modifier = Modifier.clickable { click(); onClose() }.padding(12.dp))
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
                Box(Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value }) { Medallion(GameIcon.CHEST, 100.dp, Jewel.AMBER) }
            }
            GlowTitle(stringResource(R.string.you_won), p, 30)
            VSpace(10)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                RewardPill(null, "+${t.coins}", p.gold)
                if (t.bombs > 0) RewardPill(GameIcon.BOMB, "+${t.bombs}", Color.White)
                if (t.undos > 0) RewardPill(GameIcon.UNDO, "+${t.undos}", Color.White)
                if (t.rotates > 0) RewardPill(GameIcon.ROTATE, "+${t.rotates}", Color.White)
            }
            VSpace(18)
            NeonButton(stringResource(R.string.claim), p, Modifier.fillMaxWidth(), onClick = onClose)
        }
    }
}

@Composable
private fun RewardPill(icon: GameIcon?, text: String, color: Color) {
    Row(Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.35f)).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon == null) StarCoin(20.dp) else GameIconView(icon, 20.dp); Spacer(Modifier.width(4.dp))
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
