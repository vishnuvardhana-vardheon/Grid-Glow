package com.vardheon.gridglow.ui

import android.app.Activity
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.vardheon.gridglow.GridGlowApp
import com.vardheon.gridglow.R
import com.vardheon.gridglow.audio.Sfx
import com.vardheon.gridglow.data.Economy
import com.vardheon.gridglow.game.GameEngine
import com.vardheon.gridglow.game.GameMode
import com.vardheon.gridglow.game.Levels
import com.vardheon.gridglow.game.PlaceResult
import com.vardheon.gridglow.game.PowerUp
import com.vardheon.gridglow.render.GameTheme
import com.vardheon.gridglow.render.GameView
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class Overlay { NONE, PAUSE, REVIVE, RESULT, TUTORIAL }

@Composable
fun GameScreen(
    mode: GameMode,
    level: Int,
    resume: Boolean,
    theme: GameTheme,
    p: Palette,
    onHome: () -> Unit,
    onRestart: (GameMode, Int) -> Unit,
) {
    val app = GridGlowApp.instance
    val prefs = app.prefs
    val ctx = LocalContext.current
    val activity = ctx as Activity
    val scope = rememberCoroutineScope()
    var toast by remember { mutableStateOf<String?>(null) }
    var view by remember { mutableStateOf<GameView?>(null) }
    val controller = remember {
        GameController(scope) { title -> toast = ctx.getString(R.string.achievement_unlocked, title); view?.celebrate("★") }
    }
    val engine = remember(mode, level, resume) { controller.newEngine(mode, level, resume) }
    var tick by remember { mutableIntStateOf(0) }
    var overlay by remember { mutableStateOf(if (!prefs.tutorialSeen) Overlay.TUTORIAL else Overlay.NONE) }
    var result by remember { mutableStateOf<GameResult?>(null) }
    var armed by remember { mutableStateOf(GameView.Armed.NONE) }
    var rewardedReady by remember { mutableStateOf(app.ads.rewardedReady) }
    var lastCombo by remember { mutableIntStateOf(0) }

    DisposableEffect(Unit) {
        app.ads.onRewardedReadyChanged = { rewardedReady = it }
        onDispose { app.ads.onRewardedReadyChanged = null }
    }

    fun finishGame(timeUp: Boolean) {
        result = controller.finish(engine, timeUp)
        overlay = Overlay.RESULT
        tick++
    }

    fun onEnd(timeUp: Boolean) {
        val canRevive = !engine.revived && engine.mode != GameMode.DAILY && (rewardedReady || prefs.coins >= Economy.revivePrice)
        if (canRevive) overlay = Overlay.REVIVE else finishGame(timeUp)
    }

    val listener = remember {
        object : GameView.Listener {
            override fun onPickup() { app.sound.play(Sfx.PICK); app.haptics.tick() }
            override fun onPlaced(result: PlaceResult) {
                controller.onPlaced(engine, result)
                lastCombo = result.combo
                tick++
                if (engine.mode == GameMode.ADVENTURE) {
                    if (engine.isLevelWon()) scope.launch { view?.celebrate(ctx.getString(R.string.level_complete)); delay(900); finishGame(false) }
                    else if (engine.isOutOfMoves()) scope.launch { delay(500); onEnd(false) }
                }
            }
            override fun onInvalidDrop() { app.sound.play(Sfx.INVALID); app.haptics.error() }
            override fun onBomb(cleared: Int) { controller.onBomb(engine); armed = GameView.Armed.NONE; tick++ }
            override fun onRotated() { app.sound.play(Sfx.ROTATE); controller.syncPowers(engine); armed = GameView.Armed.NONE; tick++ }
            override fun onStateChanged() { tick++ }
            override fun onGameOver() { onEnd(engine.isTimeUp()) }
            override fun onTick() {
                tick++
                if (engine.timeLeft in 0.5f..10.5f) app.sound.play(Sfx.TICK, 0.6f, 1f + (10 - engine.timeLeft) * 0.03f)
            }
        }
    }

    // Pause on background, save progress.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, ev ->
            if (ev == Lifecycle.Event.ON_PAUSE) {
                controller.saveProgress(engine)
                if (overlay == Overlay.NONE) overlay = Overlay.PAUSE
            }
        }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs) }
    }

    LaunchedEffect(overlay) { view?.paused = overlay != Overlay.NONE }
    LaunchedEffect(armed) { view?.armed = armed }
    LaunchedEffect(toast) { if (toast != null) { delay(2600); toast = null } }

    BackHandler(enabled = overlay == Overlay.NONE) { overlay = Overlay.PAUSE }

    NeonBackground(p) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            tick.let { } // recompose on game changes
            Hud(engine, p, tick, lastCombo) { click(); overlay = Overlay.PAUSE }
            AndroidView(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                factory = { c ->
                    GameView(c).apply {
                        this.theme = theme
                        this.tiltEnabled = prefs.tilt3d
                        this.hapticsEnabled = prefs.haptics
                        this.listener = listener
                        this.engine = engine
                        view = this
                    }
                },
            )
            PowerBar(engine, p, tick, armed,
                onArm = { pw ->
                    val have = engine.powers[pw] ?: 0
                    if (have <= 0) {
                        if (!controller.buyPower(engine, pw)) Toast.makeText(ctx, R.string.not_enough_coins, Toast.LENGTH_SHORT).show()
                        tick++
                        return@PowerBar
                    }
                    when (pw) {
                        PowerUp.BOMB -> armed = if (armed == GameView.Armed.BOMB) GameView.Armed.NONE else GameView.Armed.BOMB
                        PowerUp.ROTATE -> armed = if (armed == GameView.Armed.ROTATE) GameView.Armed.NONE else GameView.Armed.ROTATE
                        PowerUp.SHUFFLE -> if (engine.shuffle()) {
                            app.sound.play(Sfx.POWER); controller.syncPowers(engine); view?.refresh(); tick++
                        }
                    }
                    if (armed != GameView.Armed.NONE) app.sound.play(Sfx.POWER, 0.6f)
                })
        }

        // Armed hint
        AnimatedVisibility(armed != GameView.Armed.NONE, Modifier.align(Alignment.TopCenter).padding(top = 150.dp), enter = fadeIn(), exit = fadeOut()) {
            Text(stringResource(if (armed == GameView.Armed.BOMB) R.string.power_bomb_hint else R.string.power_rotate_hint),
                color = Color.White, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.6f)).padding(horizontal = 16.dp, vertical = 8.dp))
        }

        // Achievement toast
        AnimatedVisibility(toast != null, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 8.dp),
            enter = slideInVertically { -it } + fadeIn(), exit = slideOutVertically { -it } + fadeOut()) {
            Row(Modifier.clip(RoundedCornerShape(16.dp)).background(Brush.horizontalGradient(listOf(p.accent, p.accent2))).padding(horizontal = 18.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text("🏆  ", fontSize = 18.sp)
                Text(toast ?: "", color = Color(0xFF0B0820), fontWeight = FontWeight.Black)
                Spacer(Modifier.width(8.dp)); CoinIcon(14.dp); Text(" +${Economy.achievementCoins()}", color = Color(0xFF0B0820), fontWeight = FontWeight.Black)
            }
        }

        when (overlay) {
            Overlay.TUTORIAL -> Tutorial(p) { prefs.tutorialSeen = true; overlay = Overlay.NONE }
            Overlay.PAUSE -> PauseMenu(p,
                onResume = { overlay = Overlay.NONE },
                onRestart = { prefs.saveGame(null); onRestart(engine.mode, engine.level) },
                onHome = { controller.saveProgress(engine); onHome() })
            Overlay.REVIVE -> ReviveDialog(p, rewardedReady, prefs.coins >= Economy.revivePrice,
                onAd = {
                    app.ads.showRewarded(activity, "revive", onReward = {
                        engine.revive(); view?.refresh(); overlay = Overlay.NONE; tick++
                    }, onUnavailable = { Toast.makeText(ctx, R.string.ad_not_ready, Toast.LENGTH_SHORT).show() })
                },
                onCoins = {
                    prefs.coins -= Economy.revivePrice
                    app.sound.play(Sfx.COIN)
                    engine.revive(); view?.refresh(); overlay = Overlay.NONE; tick++
                },
                onDecline = { finishGame(engine.isTimeUp()) })
            Overlay.RESULT -> result?.let { r ->
                ResultCard(r, p, rewardedReady,
                    onDouble = {
                        app.ads.showRewarded(activity, "double_coins", onReward = {
                            prefs.coins += r.coins; app.sound.play(Sfx.COIN); result = r.copy(coins = r.coins * 2)
                        }, onUnavailable = { Toast.makeText(ctx, R.string.ad_not_ready, Toast.LENGTH_SHORT).show() })
                    },
                    onAgain = { app.ads.maybeShowInterstitial(activity) { onRestart(r.mode, r.level) } },
                    onNext = { app.ads.maybeShowInterstitial(activity) { onRestart(GameMode.ADVENTURE, (r.level + 1).coerceAtMost(Levels.COUNT)) } },
                    onHome = { app.ads.maybeShowInterstitial(activity) { onHome() } })
            }
            Overlay.NONE -> {}
        }
    }
}

@Composable
private fun Hud(e: GameEngine, p: Palette, tick: Int, combo: Int, onPause: () -> Unit) {
    val prefs = GridGlowApp.instance.prefs
    val animScore by animateIntAsState(e.score + tick * 0, tween(450), label = "score")
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.1f)).clickable(onClick = onPause), contentAlignment = Alignment.Center) {
                Text("❚❚", color = Color.White, fontWeight = FontWeight.Black)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                val label = when (e.mode) {
                    GameMode.CLASSIC -> stringResource(R.string.mode_classic)
                    GameMode.BLITZ -> stringResource(R.string.mode_blitz)
                    GameMode.DAILY -> stringResource(R.string.mode_daily)
                    GameMode.ADVENTURE -> stringResource(R.string.level_n, e.level)
                }
                Text(label.uppercase(), color = p.accent, fontSize = 12.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                val best = when (e.mode) { GameMode.ADVENTURE -> e.targetScore; GameMode.DAILY -> prefs.dailyBest; else -> prefs.best(e.mode) }
                Text(if (e.mode == GameMode.ADVENTURE) stringResource(R.string.target, "%,d".format(best)) else stringResource(R.string.best, "%,d".format(maxOf(best, e.score))),
                    color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp)
            }
            CoinChip(prefs.coins, p)
        }
        Row(Modifier.fillMaxWidth().padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("%,d".format(animScore), color = Color.White, fontSize = 44.sp, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
            if (e.combo >= 2) {
                Text("${stringResource(R.string.combo).uppercase()} x${e.combo}", color = Color(0xFF0B0820), fontWeight = FontWeight.Black,
                    modifier = Modifier.clip(CircleShape).background(Brush.horizontalGradient(listOf(p.accent2, p.accent))).padding(horizontal = 12.dp, vertical = 6.dp))
            }
            if (e.mode == GameMode.ADVENTURE) {
                Spacer(Modifier.width(10.dp))
                Column(horizontalAlignment = Alignment.End) {
                    Text(stringResource(R.string.moves_left), color = Color.White.copy(alpha = 0.6f), fontSize = 11.sp)
                    Text("${e.movesLeft()}", color = if (e.movesLeft() <= 5) Color(0xFFFF6B6B) else Color.White, fontSize = 24.sp, fontWeight = FontWeight.Black)
                }
            }
        }
        // Progress bars: blitz time or adventure target.
        val frac = when (e.mode) {
            GameMode.BLITZ -> (e.timeLeft / GameEngine.BLITZ_SECONDS).coerceIn(0f, 1f)
            GameMode.ADVENTURE -> (e.score / e.targetScore.toFloat()).coerceIn(0f, 1f)
            else -> -1f
        }
        if (frac >= 0f) {
            val anim by animateFloatAsState(frac, tween(300), label = "bar")
            val danger = e.mode == GameMode.BLITZ && e.timeLeft < 15f
            Box(Modifier.fillMaxWidth().height(10.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.1f))) {
                Box(Modifier.fillMaxWidth(anim).height(10.dp).clip(CircleShape)
                    .background(Brush.horizontalGradient(if (danger) listOf(Color(0xFFFF4D4D), Color(0xFFFF9A3D)) else listOf(p.accent, p.accent2))))
            }
            if (e.mode == GameMode.BLITZ) Text("${e.timeLeft.toInt()}s", color = if (danger) Color(0xFFFF6B6B) else Color.White.copy(alpha = 0.7f), fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun PowerBar(e: GameEngine, p: Palette, tick: Int, armed: GameView.Armed, onArm: (PowerUp) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf(
            Triple(PowerUp.BOMB, "💣", R.string.power_bomb),
            Triple(PowerUp.ROTATE, "🔄", R.string.power_rotate),
            Triple(PowerUp.SHUFFLE, "🔀", R.string.power_shuffle),
        ).forEach { (pw, icon, label) ->
            val n = (e.powers[pw] ?: 0) + tick * 0
            val active = (pw == PowerUp.BOMB && armed == GameView.Armed.BOMB) || (pw == PowerUp.ROTATE && armed == GameView.Armed.ROTATE)
            val shape = RoundedCornerShape(16.dp)
            Row(
                Modifier.weight(1f).height(52.dp).clip(shape)
                    .background(if (active) Brush.horizontalGradient(listOf(p.accent, p.accent2)) else Brush.horizontalGradient(listOf(Color.White.copy(alpha = 0.1f), Color.White.copy(alpha = 0.05f))))
                    .border(1.dp, if (active) Color.White else Color.White.copy(alpha = 0.15f), shape)
                    .clickable { click(); onArm(pw) }
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(icon, fontSize = 20.sp)
                Spacer(Modifier.width(6.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(label), color = if (active) Color(0xFF0B0820) else Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    if (n > 0) Text("x$n", color = if (active) Color(0xFF0B0820) else p.accent, fontSize = 13.sp, fontWeight = FontWeight.Black)
                    else Row(verticalAlignment = Alignment.CenterVertically) {
                        CoinIcon(11.dp)
                        val price = when (pw) { PowerUp.BOMB -> Economy.bombPrice; PowerUp.ROTATE -> Economy.rotatePrice; PowerUp.SHUFFLE -> Economy.shufflePrice }
                        Text(" $price", color = p.gold, fontSize = 12.sp, fontWeight = FontWeight.Black)
                    }
                }
            }
        }
    }
}

@Composable
private fun Tutorial(p: Palette, onDone: () -> Unit) {
    var step by remember { mutableIntStateOf(0) }
    val texts = listOf(R.string.tutorial_1, R.string.tutorial_2, R.string.tutorial_3)
    val icons = listOf("👆", "✨", "🔥")
    Dim(null) {
        ModalCard(p) {
            Text(stringResource(R.string.how_to_play), color = p.accent, fontWeight = FontWeight.Black, fontSize = 14.sp, letterSpacing = 2.sp)
            VSpace(16)
            Text(icons[step], fontSize = 56.sp)
            VSpace(12)
            Text(stringResource(texts[step]), color = Color.White, fontSize = 18.sp, textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold)
            VSpace(20)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(3) { i -> Box(Modifier.size(if (i == step) 22.dp else 8.dp, 8.dp).clip(CircleShape).background(if (i == step) p.accent else Color.White.copy(alpha = 0.3f))) }
            }
            VSpace(20)
            NeonButton(stringResource(if (step < 2) R.string.next else R.string.got_it), p, Modifier.fillMaxWidth()) {
                if (step < 2) step++ else onDone()
            }
        }
    }
}

@Composable
private fun PauseMenu(p: Palette, onResume: () -> Unit, onRestart: () -> Unit, onHome: () -> Unit) {
    val prefs = GridGlowApp.instance.prefs
    var sound by remember { mutableStateOf(prefs.sound) }
    var music by remember { mutableStateOf(prefs.music) }
    Dim(onResume) {
        ModalCard(p) {
            GlowTitle(stringResource(R.string.paused), p, 34)
            VSpace(20)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                NeonButton(if (sound) "🔊" else "🔇", p, Modifier.weight(1f), primary = false) {
                    sound = !sound; prefs.sound = sound; GridGlowApp.instance.sound.sfxEnabled = sound
                }
                NeonButton(if (music) "🎵" else "🚫", p, Modifier.weight(1f), primary = false) {
                    music = !music; prefs.music = music; GridGlowApp.instance.sound.musicEnabled = music
                }
            }
            VSpace(12)
            NeonButton(stringResource(R.string.resume), p, Modifier.fillMaxWidth(), onClick = onResume)
            VSpace(10)
            NeonButton(stringResource(R.string.restart), p, Modifier.fillMaxWidth(), primary = false, onClick = onRestart)
            VSpace(10)
            NeonButton(stringResource(R.string.home), p, Modifier.fillMaxWidth(), primary = false, onClick = onHome)
        }
    }
}

@Composable
private fun ReviveDialog(p: Palette, adReady: Boolean, canPay: Boolean, onAd: () -> Unit, onCoins: () -> Unit, onDecline: () -> Unit) {
    var seconds by remember { mutableIntStateOf(8) }
    LaunchedEffect(Unit) { while (seconds > 0) { delay(1000); seconds-- }; onDecline() }
    Dim(null) {
        ModalCard(p) {
            Box(Modifier.size(84.dp).clip(CircleShape).border(4.dp, Brush.sweepGradient(listOf(p.accent, p.accent2, p.accent)), CircleShape), contentAlignment = Alignment.Center) {
                Text("$seconds", color = Color.White, fontSize = 36.sp, fontWeight = FontWeight.Black)
            }
            VSpace(14)
            Text(stringResource(R.string.revive_title), color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Black)
            VSpace(6)
            Text(stringResource(R.string.revive_desc), color = Color.White.copy(alpha = 0.75f), textAlign = TextAlign.Center)
            VSpace(20)
            if (adReady) { NeonButton(stringResource(R.string.revive_ad), p, Modifier.fillMaxWidth(), leading = "▶", onClick = onAd); VSpace(10) }
            if (canPay) { NeonButton(stringResource(R.string.revive_coins, Economy.revivePrice), p, Modifier.fillMaxWidth(), primary = !adReady, leading = "🪙", onClick = onCoins); VSpace(10) }
            Text(stringResource(R.string.no_thanks), color = Color.White.copy(alpha = 0.6f), modifier = Modifier.clickable { click(); onDecline() }.padding(10.dp))
        }
    }
}

@Composable
private fun ResultCard(r: GameResult, p: Palette, adReady: Boolean, onDouble: () -> Unit, onAgain: () -> Unit, onNext: () -> Unit, onHome: () -> Unit) {
    var doubled by remember { mutableStateOf(false) }
    val shownScore by animateIntAsState(r.score, tween(1200), label = "res")
    var started by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { started = true }
    Dim(null) {
        AnimatedVisibility(started, enter = scaleIn(initialScale = 0.7f) + fadeIn()) {
            ModalCard(p) {
                val title = when {
                    r.mode == GameMode.ADVENTURE && r.won -> stringResource(R.string.level_complete)
                    r.mode == GameMode.ADVENTURE -> stringResource(R.string.level_failed)
                    r.newBest -> stringResource(R.string.new_best)
                    r.timeUp -> stringResource(R.string.times_up)
                    else -> stringResource(R.string.game_over)
                }
                GlowTitle(title, p, 30)
                if (r.mode == GameMode.ADVENTURE) { VSpace(8); Stars(r.stars, size = 40) }
                VSpace(10)
                Text(stringResource(R.string.score).uppercase(), color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp, letterSpacing = 2.sp)
                Text("%,d".format(if (started) shownScore else 0), color = Color.White, fontSize = 52.sp, fontWeight = FontWeight.Black)
                if (r.mode != GameMode.ADVENTURE) Text(stringResource(R.string.best, "%,d".format(r.best)), color = p.accent)
                VSpace(14)
                Row(Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.3f)).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    CoinIcon(20.dp); Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.coins_earned, r.coins), color = p.gold, fontWeight = FontWeight.Black, fontSize = 18.sp)
                }
                VSpace(16)
                if (adReady && !doubled && r.coins > 0) {
                    NeonButton(stringResource(R.string.double_coins_ad), p, Modifier.fillMaxWidth(), primary = false, leading = "▶") { doubled = true; onDouble() }
                    VSpace(10)
                }
                if (r.mode == GameMode.ADVENTURE && r.won && r.level < Levels.COUNT) {
                    NeonButton(stringResource(R.string.next_level), p, Modifier.fillMaxWidth(), onClick = onNext)
                    VSpace(10)
                    NeonButton(stringResource(R.string.retry), p, Modifier.fillMaxWidth(), primary = false, onClick = onAgain)
                } else {
                    NeonButton(stringResource(if (r.mode == GameMode.ADVENTURE) R.string.retry else R.string.play_again), p, Modifier.fillMaxWidth(), onClick = onAgain)
                }
                VSpace(10)
                NeonButton(stringResource(R.string.home), p, Modifier.fillMaxWidth(), primary = false, onClick = onHome)
            }
        }
    }
}
