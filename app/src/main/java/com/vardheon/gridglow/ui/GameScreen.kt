package com.vardheon.gridglow.ui

import android.app.Activity
import android.graphics.Typeface
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.res.ResourcesCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.vardheon.gridglow.GridGlowApp
import com.vardheon.gridglow.R
import com.vardheon.gridglow.audio.MusicMood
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
    val density = LocalDensity.current.density
    val scope = rememberCoroutineScope()
    var toast by remember { mutableStateOf<String?>(null) }
    var view by remember { mutableStateOf<GameView?>(null) }
    val controller = remember {
        GameController(scope) { title -> toast = ctx.getString(R.string.achievement_unlocked, title); view?.celebrate("★") }
    }
    val engine = remember(mode, level, resume) { controller.newEngine(mode, level, resume) }
    var tick by remember { mutableIntStateOf(0) }
    var overlay by remember { mutableStateOf(Overlay.NONE) }
    // Hands-on coaching for first-time players (no text walls): 1 drag, 2 clear tip, 3 combo tip.
    var coach by remember { mutableIntStateOf(if (!prefs.tutorialSeen && mode == GameMode.CLASSIC) 1 else 0) }
    var result by remember { mutableStateOf<GameResult?>(null) }
    var armed by remember { mutableStateOf(GameView.Armed.NONE) }
    var rewardedReady by remember { mutableStateOf(app.ads.rewardedReady) }
    var lastInteraction by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val startBest = remember { when (engine.mode) { GameMode.DAILY -> prefs.dailyBest; GameMode.ADVENTURE -> 0; else -> prefs.best(engine.mode) } }
    var bestCelebrated by remember { mutableStateOf(startBest == 0) }
    val freeHints = prefs.gamesPlayed < 5

    DisposableEffect(Unit) {
        app.ads.onRewardedReadyChanged = { rewardedReady = it }
        app.sound.mood = MusicMood.GAME
        onDispose { app.ads.onRewardedReadyChanged = null; app.sound.mood = MusicMood.MENU }
    }

    fun finishGame(timeUp: Boolean) {
        result = controller.finish(engine, timeUp)
        if (result?.newBest == true || (result?.won == true && engine.mode == GameMode.ADVENTURE)) view?.celebrate("", confetti = true)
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
            override fun onPlaced(result: PlaceResult, panOf: (Int) -> Float) {
                val pan = panOf(result.placed.map { it.c }.average().toInt())
                if (coach == 1) { coach = 2; view?.startGuide(null) }
                else if (coach == 2 && result.lines > 0) coach = 3
                controller.onPlaced(engine, result, pan)
                tick++
                if (!bestCelebrated && engine.mode != GameMode.ADVENTURE && engine.score > startBest) {
                    bestCelebrated = true
                    view?.celebrate(ctx.getString(R.string.new_best).uppercase(), confetti = true)
                    app.sound.play(Sfx.NEW_BEST)
                }
                if (engine.mode == GameMode.ADVENTURE) {
                    if (engine.isLevelWon()) scope.launch { view?.celebrate(ctx.getString(R.string.level_complete)); delay(1000); finishGame(false) }
                    else if (engine.isOutOfMoves()) scope.launch { delay(500); onEnd(false) }
                }
            }
            override fun onInvalidDrop() { app.sound.play(Sfx.INVALID); app.haptics.error() }
            override fun onBomb(cleared: Int) { controller.onBomb(engine); armed = GameView.Armed.NONE; tick++ }
            override fun onRotated() { app.sound.play(Sfx.ROTATE); controller.syncPowers(engine); controller.powerUsed(); armed = GameView.Armed.NONE; tick++ }
            override fun onStateChanged() { tick++ }
            override fun onGameOver() { onEnd(engine.isTimeUp()) }
            override fun onInteraction() { lastInteraction = System.currentTimeMillis() }
            override fun onTick() {
                tick++
                if (engine.timeLeft in 0.5f..10.5f) app.sound.play(Sfx.TICK, 0.6f, 1f + (10 - engine.timeLeft) * 0.03f)
            }
        }
    }

    // Auto-hint for new players after 12s idle.
    LaunchedEffect(overlay, freeHints) {
        if (!freeHints) return@LaunchedEffect
        while (true) {
            delay(1000)
            if (overlay == Overlay.NONE && System.currentTimeMillis() - lastInteraction > 12_000) {
                view?.showHint(engine.bestMove()); app.sound.play(Sfx.HINT, 0.5f)
                lastInteraction = System.currentTimeMillis()
            }
        }
    }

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
    LaunchedEffect(coach) {
        when (coach) {
            1 -> { delay(900); view?.startGuide(engine.bestMove()) }
            2 -> { delay(9000); if (coach == 2) coach = 3 }
            3 -> { delay(4500); coach = 0; prefs.tutorialSeen = true }
        }
    }
    LaunchedEffect(Unit) { if (controller.streakBonus) { delay(1200); toast = ctx.getString(R.string.streak_bonus, prefs.winStreak) } }

    BackHandler(enabled = overlay == Overlay.NONE) { overlay = Overlay.PAUSE }

    NeonBackground(p) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Hud(engine, p, tick, startBest) { click(); overlay = Overlay.PAUSE }
            AndroidView(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                factory = { c ->
                    GameView(c).apply {
                        this.theme = theme
                        this.tiltEnabled = prefs.tilt3d
                        this.hapticsEnabled = prefs.haptics
                        ResourcesCompat.getFont(c, R.font.fredoka)?.let { base ->
                            this.typeface = if (Build.VERSION.SDK_INT >= 28) Typeface.create(base, 700, false) else Typeface.create(base, Typeface.BOLD)
                        }
                        this.scoreTarget = floatArrayOf(resources.displayMetrics.widthPixels * 0.22f, -40f * density)
                        this.gemTarget = floatArrayOf(resources.displayMetrics.widthPixels * 0.85f, -40f * density)
                        this.blockStyle = prefs.blockStyle
                        this.listener = listener
                        this.engine = engine
                        view = this
                    }
                },
            )
            PowerBar(engine, p, tick, armed, controller, freeHints,
                onPower = { pw ->
                    lastInteraction = System.currentTimeMillis()
                    val have = engine.powers[pw] ?: 0
                    if (pw == PowerUp.UNDO && !engine.canUndo && have > 0) return@PowerBar
                    if (have <= 0) {
                        if (!controller.buyPower(engine, pw)) Toast.makeText(ctx, R.string.not_enough_coins, Toast.LENGTH_SHORT).show()
                        tick++
                        return@PowerBar
                    }
                    when (pw) {
                        PowerUp.BOMB -> armed = if (armed == GameView.Armed.BOMB) GameView.Armed.NONE else GameView.Armed.BOMB
                        PowerUp.ROTATE -> armed = if (armed == GameView.Armed.ROTATE) GameView.Armed.NONE else GameView.Armed.ROTATE
                        PowerUp.SHUFFLE -> if (engine.shuffle()) {
                            app.sound.play(Sfx.POWER); controller.syncPowers(engine); controller.powerUsed(); view?.refresh(); tick++
                        }
                        PowerUp.UNDO -> if (engine.undo()) {
                            app.sound.play(Sfx.UNDO); controller.syncPowers(engine); controller.powerUsed(); view?.refresh(burst = false); tick++
                        }
                    }
                    if (armed != GameView.Armed.NONE) app.sound.play(Sfx.POWER, 0.6f)
                },
                onHint = {
                    lastInteraction = System.currentTimeMillis()
                    if (!freeHints) {
                        if (prefs.coins < Economy.hintPrice) { Toast.makeText(ctx, R.string.not_enough_coins, Toast.LENGTH_SHORT).show(); return@PowerBar }
                        prefs.coins -= Economy.hintPrice
                    }
                    view?.showHint(engine.bestMove()); app.sound.play(Sfx.HINT); tick++
                })
        }

        AnimatedVisibility(coach in 1..3, Modifier.align(Alignment.BottomCenter).padding(bottom = 150.dp, start = 24.dp, end = 24.dp),
            enter = slideInVertically { it } + fadeIn(), exit = fadeOut()) {
            val txt = when (coach) { 1 -> R.string.tutorial_1; 2 -> R.string.tutorial_2; else -> R.string.tutorial_3 }
            Row(Modifier.clip(RoundedCornerShape(20.dp)).background(Color.Black.copy(alpha = 0.78f)).border(2.dp, Brush.horizontalGradient(listOf(p.accent, p.accent2)), RoundedCornerShape(20.dp))
                .padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                GameIconView(when (coach) { 1 -> GameIcon.PLAY; 2 -> GameIcon.STAR; else -> GameIcon.FIRE }, 24.dp, tint = Gold.mid)
                Spacer(Modifier.width(10.dp))
                Text(stringResource(txt), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        AnimatedVisibility(armed != GameView.Armed.NONE, Modifier.align(Alignment.TopCenter).padding(top = 160.dp), enter = scaleIn() + fadeIn(), exit = scaleOut() + fadeOut()) {
            Text(stringResource(if (armed == GameView.Armed.BOMB) R.string.power_bomb_hint else R.string.power_rotate_hint),
                color = Color.White, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.7f)).border(1.dp, p.accent, CircleShape).padding(horizontal = 18.dp, vertical = 9.dp))
        }

        AnimatedVisibility(toast != null, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 8.dp),
            enter = slideInVertically { -it } + fadeIn(), exit = slideOutVertically { -it } + fadeOut()) {
            Row(Modifier.clip(RoundedCornerShape(18.dp)).background(Brush.horizontalGradient(listOf(p.accent, p.accent2))).border(2.dp, Color.White.copy(alpha = 0.6f), RoundedCornerShape(18.dp))
                .padding(horizontal = 18.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                GameIconView(GameIcon.TROPHY, 20.dp, tint = p.ink, shadow = false); Spacer(Modifier.width(8.dp))
                Text(toast ?: "", color = p.ink, fontWeight = FontWeight.Black)
                Spacer(Modifier.width(8.dp)); CoinIcon(16.dp); Text(" +${Economy.achievementCoins()}", color = p.ink, fontWeight = FontWeight.Black)
            }
        }

        when (overlay) {
            Overlay.TUTORIAL -> {}
            Overlay.PAUSE -> PauseMenu(p,
                onResume = { overlay = Overlay.NONE },
                onRestart = { prefs.saveGame(null); onRestart(engine.mode, engine.level) },
                onHome = { controller.saveProgress(engine); onHome() })
            Overlay.REVIVE -> ReviveDialog(p, rewardedReady, prefs.coins >= Economy.revivePrice,
                onAd = {
                    app.ads.showRewarded(activity, "revive", onReward = {
                        engine.revive(); view?.refresh(); overlay = Overlay.NONE; app.sound.play(Sfx.POWER); tick++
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
private fun Hud(e: GameEngine, p: Palette, tick: Int, startBest: Int, onPause: () -> Unit) {
    val prefs = GridGlowApp.instance.prefs
    val animScore by animateIntAsState(e.score + tick * 0, tween(500), label = "score")
    val bump = remember { Animatable(1f) }
    LaunchedEffect(e.score) { bump.snapTo(1.12f); bump.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium)) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GlassIconButton(GameIcon.PAUSE, 44.dp, onClick = onPause)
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
                Row(verticalAlignment = Alignment.CenterVertically) {
                if (e.mode != GameMode.ADVENTURE) { GameIconView(GameIcon.CROWN, 16.dp, tint = p.gold); Spacer(Modifier.width(4.dp)) }
                Text(if (e.mode == GameMode.ADVENTURE) (if (e.goal == com.vardheon.gridglow.game.LevelGoal.GEMS) stringResource(R.string.goal_gems, e.gemTarget) else stringResource(R.string.target, "%,d".format(best))) else "%,d".format(maxOf(best, e.score)),
                    color = p.gold, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }
            CoinChip(prefs.coins, p)
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("%,d".format(animScore), fontSize = 50.sp, fontWeight = FontWeight.Bold, fontFamily = Display,
                style = TextStyle(brush = Brush.verticalGradient(listOf(Color.White, p.accent.lighten(0.5f))), shadow = Shadow(p.accent.copy(alpha = 0.7f), blurRadius = 24f)),
                modifier = Modifier.weight(1f).graphicsLayer { scaleX = bump.value; scaleY = bump.value; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f) })
            AnimatedVisibility(e.inFever, enter = scaleIn(spring(Spring.DampingRatioHighBouncy)) + fadeIn(), exit = scaleOut() + fadeOut()) {
                val flick by rememberInfiniteTransition(label = "fev").animateFloat(0.9f, 1.1f, infiniteRepeatable(tween(160), RepeatMode.Reverse), label = "f")
                Row(Modifier.padding(end = 6.dp).graphicsLayer { scaleX = flick; scaleY = flick }.clip(CircleShape)
                    .background(Brush.horizontalGradient(listOf(Color(0xFFFFE680), Color(0xFFFF9A3D), Color(0xFFFF4FD8))))
                    .border(2.dp, Color.White, CircleShape).padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("FEVER ×2 · ${e.feverMoves}", color = p.ink, fontWeight = FontWeight.Black, fontSize = 14.sp, fontFamily = Display)
                }
            }
            AnimatedVisibility(e.combo >= 2 && !e.inFever, enter = scaleIn(spring(Spring.DampingRatioHighBouncy)) + fadeIn(), exit = scaleOut() + fadeOut()) {
                val flicker by rememberInfiniteTransition(label = "fire").animateFloat(0.92f, 1.08f, infiniteRepeatable(tween(220), RepeatMode.Reverse), label = "f")
                val hot = e.combo >= 5
                Row(Modifier.graphicsLayer { scaleX = flicker; scaleY = flicker }.clip(CircleShape)
                    .background(Brush.horizontalGradient(if (hot) listOf(Color(0xFFFFD23D), Color(0xFFFF5A2E)) else listOf(p.accent2, p.accent)))
                    .border(2.dp, Color.White.copy(alpha = 0.7f), CircleShape).padding(horizontal = 14.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    GameIconView(if (hot) GameIcon.FIRE else GameIcon.BOLT, 18.dp, tint = p.ink, shadow = false)
                    Text(" ×${e.combo}", color = p.ink, fontWeight = FontWeight.Black, fontSize = 20.sp, fontFamily = Display)
                }
            }
            if (e.mode == GameMode.ADVENTURE) {
                Spacer(Modifier.width(10.dp))
                Column(horizontalAlignment = Alignment.End) {
                    Text(stringResource(R.string.moves_left), color = Color.White.copy(alpha = 0.6f), fontSize = 11.sp)
                    Text("${e.movesLeft()}", color = if (e.movesLeft() <= 5) Color(0xFFFF6B6B) else Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold, fontFamily = Display)
                }
            }
        }
        // Goal-gradient chips: distance to best, gems this game.
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (e.mode != GameMode.ADVENTURE && startBest > 0) {
                val left = startBest - e.score
                Row(Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.3f)).padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    GameIconView(if (left > 0) GameIcon.TARGET else GameIcon.CROWN, 14.dp, tint = if (left > 0) Color.White else p.gold)
                    Spacer(Modifier.width(5.dp))
                    Text(if (left > 0) stringResource(R.string.to_beat_best, "%,d".format(left)) else stringResource(R.string.new_best),
                        color = if (left > 0) Color.White.copy(alpha = 0.85f) else p.gold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
            if (e.mode == GameMode.ADVENTURE && e.goal == com.vardheon.gridglow.game.LevelGoal.GEMS)
                Row(Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.3f)).padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    GameIconView(GameIcon.GEM, 16.dp, tint = Color(0xFF8FF3FF)); Text(" ${e.gemsCollected}/${e.gemTarget}", color = Color(0xFF8FF3FF), fontSize = 14.sp, fontWeight = FontWeight.Black)
                }
            else if (e.gemsCollected > 0)
                Row(Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.3f)).padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    GameIconView(GameIcon.GEM, 14.dp, tint = Color(0xFF8FF3FF)); Text(" ${e.gemsCollected}", color = Color(0xFF8FF3FF), fontSize = 12.sp, fontWeight = FontWeight.Black)
                }
        }
        VSpace(4)
        val frac = when (e.mode) {
            GameMode.BLITZ -> (e.timeLeft / GameEngine.BLITZ_SECONDS).coerceIn(0f, 1f)
            GameMode.ADVENTURE -> e.goalProgress()
            else -> -1f
        }
        if (frac >= 0f) {
            val danger = e.mode == GameMode.BLITZ && e.timeLeft < 15f
            Row(verticalAlignment = Alignment.CenterVertically) {
                GlowBar(frac, p, Modifier.weight(1f), colors = if (danger) listOf(Color(0xFFFF4D4D), Color(0xFFFF9A3D)) else null, height = 12.dp)
                if (e.mode == GameMode.BLITZ) Text("  ${e.timeLeft.toInt()}s", color = if (danger) Color(0xFFFF6B6B) else Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = Display)
            }
        }
    }
}

@Composable
private fun PowerBar(e: GameEngine, p: Palette, tick: Int, armed: GameView.Armed, controller: GameController, freeHints: Boolean,
                     onPower: (PowerUp) -> Unit, onHint: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(PowerUp.UNDO to GameIcon.UNDO, PowerUp.BOMB to GameIcon.BOMB, PowerUp.ROTATE to GameIcon.ROTATE, PowerUp.SHUFFLE to GameIcon.SHUFFLE).forEach { (pw, icon) ->
            val n = (e.powers[pw] ?: 0) + tick * 0
            val active = (pw == PowerUp.BOMB && armed == GameView.Armed.BOMB) || (pw == PowerUp.ROTATE && armed == GameView.Armed.ROTATE)
            val disabled = pw == PowerUp.UNDO && n > 0 && !e.canUndo
            PowerButton(icon, if (n > 0) "$n" else null, if (n > 0) null else controller.priceOf(pw), active, disabled, p, Modifier.weight(1f)) { onPower(pw) }
        }
        PowerButton(GameIcon.BULB, if (freeHints) "FREE" else null, if (freeHints) null else Economy.hintPrice, false, false, p, Modifier.weight(1f), onHint)
    }
}

@Composable
private fun PowerButton(icon: GameIcon, count: String?, price: Int?, active: Boolean, disabled: Boolean, p: Palette, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    val glow by rememberInfiniteTransition(label = "pw").animateFloat(0.6f, 1f, infiniteRepeatable(tween(500), RepeatMode.Reverse), label = "g")
    Box(modifier.height(62.dp)) {
        Box(Modifier.fillMaxWidth().height(56.dp).padding(top = 0.dp).graphicsLayer { translationY = 6f * density }.clip(shape).background(Color.Black.copy(alpha = 0.35f)))
        Column(
            Modifier.fillMaxWidth().height(56.dp).graphicsLayer { alpha = if (disabled) 0.4f else 1f }.clip(shape)
                .background(if (active) Brush.verticalGradient(listOf(p.accent.lighten(0.2f), p.accent2)) else Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.06f))))
                .border(if (active) 2.dp else 1.dp, if (active) Color.White.copy(alpha = glow) else Color.White.copy(alpha = 0.18f), shape)
                .clickable(enabled = !disabled) { click(); onClick() },
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
        ) {
            GameIconView(icon, 26.dp)
            if (count != null) Text(count, color = if (active) p.ink else p.accent, fontSize = 11.sp, fontWeight = FontWeight.Black)
            else if (price != null) Row(verticalAlignment = Alignment.CenterVertically) { CoinIcon(10.dp); Text(" $price", color = p.gold, fontSize = 11.sp, fontWeight = FontWeight.Black) }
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
            Text(stringResource(R.string.how_to_play).uppercase(), color = p.accent, fontWeight = FontWeight.Black, fontSize = 14.sp, letterSpacing = 2.sp)
            VSpace(16)
            val bounce by rememberInfiniteTransition(label = "tut").animateFloat(0f, 1f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "b")
            Text(icons[step], fontSize = 64.sp, modifier = Modifier.graphicsLayer { translationY = -bounce * 18f })
            VSpace(12)
            Text(stringResource(texts[step]), color = Color.White, fontSize = 18.sp, textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold)
            VSpace(20)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(3) { i -> Box(Modifier.size(if (i == step) 24.dp else 8.dp, 8.dp).clip(CircleShape).background(if (i == step) p.accent else Color.White.copy(alpha = 0.3f))) }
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
            GlowTitle(stringResource(R.string.paused), p, 36)
            VSpace(20)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                NeonButton("", p, Modifier.weight(1f), primary = false, icon = if (sound) GameIcon.SOUND_ON else GameIcon.SOUND_OFF) {
                    sound = !sound; prefs.sound = sound; GridGlowApp.instance.sound.sfxEnabled = sound
                }
                NeonButton("", p, Modifier.weight(1f), primary = false, icon = GameIcon.MUSIC, textColor = if (music) Color.White else Color.White.copy(alpha = 0.35f)) {
                    music = !music; prefs.music = music; GridGlowApp.instance.sound.musicEnabled = music
                }
            }
            VSpace(12)
            NeonButton(stringResource(R.string.resume), p, Modifier.fillMaxWidth(), icon = GameIcon.PLAY, onClick = onResume)
            VSpace(10)
            NeonButton(stringResource(R.string.restart), p, Modifier.fillMaxWidth(), primary = false, icon = GameIcon.RESTART, onClick = onRestart)
            VSpace(10)
            NeonButton(stringResource(R.string.home), p, Modifier.fillMaxWidth(), primary = false, icon = GameIcon.HOME, onClick = onHome)
        }
    }
}

@Composable
private fun ReviveDialog(p: Palette, adReady: Boolean, canPay: Boolean, onAd: () -> Unit, onCoins: () -> Unit, onDecline: () -> Unit) {
    var seconds by remember { mutableIntStateOf(8) }
    val ring = remember { Animatable(1f) }
    LaunchedEffect(Unit) { launch { ring.animateTo(0f, tween(8000)) }; while (seconds > 0) { delay(1000); seconds--; GridGlowApp.instance.sound.play(Sfx.TICK, 0.5f) }; onDecline() }
    Dim(null) {
        ModalCard(p) {
            Box(Modifier.size(96.dp), contentAlignment = Alignment.Center) {
                androidx.compose.foundation.Canvas(Modifier.size(96.dp)) {
                    drawCircle(Color.White.copy(alpha = 0.1f), style = androidx.compose.ui.graphics.drawscope.Stroke(10f))
                    drawArc(Brush.sweepGradient(listOf(p.accent, p.accent2, p.accent)), -90f, 360f * ring.value, false,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(10f, cap = androidx.compose.ui.graphics.StrokeCap.Round))
                }
                Text("$seconds", color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.Bold, fontFamily = Display)
            }
            VSpace(14)
            Text(stringResource(R.string.revive_title), color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold, fontFamily = Display)
            VSpace(6)
            Text(stringResource(R.string.revive_desc), color = Color.White.copy(alpha = 0.75f), textAlign = TextAlign.Center)
            VSpace(20)
            if (adReady) { NeonButton(stringResource(R.string.revive_ad), p, Modifier.fillMaxWidth(), icon = GameIcon.VIDEO, colors = listOf(Color(0xFF7CFF6B), Color(0xFF2BD9A0)), onClick = onAd); VSpace(10) }
            if (canPay) { NeonButton(stringResource(R.string.revive_coins, Economy.revivePrice), p, Modifier.fillMaxWidth(), primary = !adReady, icon = GameIcon.STAR, onClick = onCoins); VSpace(10) }
            Text(stringResource(R.string.no_thanks), color = Color.White.copy(alpha = 0.6f), modifier = Modifier.clickable { click(); onDecline() }.padding(10.dp))
        }
    }
}

@Composable
private fun ResultCard(r: GameResult, p: Palette, adReady: Boolean, onDouble: () -> Unit, onAgain: () -> Unit, onNext: () -> Unit, onHome: () -> Unit) {
    var doubled by remember { mutableStateOf(false) }
    var started by remember { mutableStateOf(false) }
    val shownScore by animateIntAsState(if (started) r.score else 0, tween(1400), label = "res")
    LaunchedEffect(Unit) { delay(150); started = true }
    Dim(null) {
        ModalCard(p) {
            val title = when {
                r.mode == GameMode.ADVENTURE && r.won -> stringResource(R.string.level_complete)
                r.mode == GameMode.ADVENTURE -> stringResource(R.string.level_failed)
                r.newBest -> stringResource(R.string.new_best)
                r.timeUp -> stringResource(R.string.times_up)
                else -> stringResource(R.string.game_over)
            }
            if (r.newBest) GameIconView(GameIcon.CROWN, 52.dp, tint = Gold.mid)
            GlowTitle(title, p, 32)
            if (r.mode == GameMode.ADVENTURE) { VSpace(8); Stars(r.stars, size = 44) }
            VSpace(10)
            Text(stringResource(R.string.score).uppercase(), color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp, letterSpacing = 2.sp)
            Text("%,d".format(shownScore), color = Color.White, fontSize = 58.sp, fontWeight = FontWeight.Bold, fontFamily = Display,
                style = TextStyle(shadow = Shadow(p.accent, blurRadius = 30f)))
            if (r.mode != GameMode.ADVENTURE) Text(stringResource(R.string.best, "%,d".format(r.best)), color = p.accent, fontWeight = FontWeight.Bold)
            VSpace(14)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.35f)).padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    CoinIcon(20.dp); Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.coins_earned, r.coins), color = p.gold, fontWeight = FontWeight.Black, fontSize = 16.sp)
                }
                Row(Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.35f)).padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("✦ +${r.xp} XP", color = Color(0xFF9BE8FF), fontWeight = FontWeight.Black, fontSize = 16.sp)
                }
            }
            if (r.nearMiss > 0) {
                VSpace(10)
                Text(stringResource(R.string.near_miss, "%,d".format(r.nearMiss)), color = Color(0xFFFFB4B4), fontWeight = FontWeight.Bold, fontSize = 15.sp, textAlign = TextAlign.Center)
            }
            if (r.gems > 0) { VSpace(6); Row(verticalAlignment = Alignment.CenterVertically) { GameIconView(GameIcon.GEM, 20.dp, tint = Color(0xFF8FF3FF)); Text(" +${r.gems}", color = Color(0xFF8FF3FF), fontWeight = FontWeight.Black, fontSize = 16.sp) } }
            if (r.mode == GameMode.ADVENTURE && r.won && r.winStreak >= 2) {
                VSpace(6); Text(stringResource(R.string.win_streak, r.winStreak), color = p.gold, fontWeight = FontWeight.Black, fontSize = 15.sp)
            }
            if (r.levelsGained.isNotEmpty()) {
                VSpace(10)
                Text("⬆ ${stringResource(R.string.level_up)}  ${stringResource(R.string.player_level, r.levelsGained.last())}", color = p.gold, fontWeight = FontWeight.Black, fontSize = 18.sp)
            }
            VSpace(16)
            if (adReady && !doubled && r.coins > 0) {
                NeonButton(stringResource(R.string.double_coins_ad), p, Modifier.fillMaxWidth(), icon = GameIcon.VIDEO, colors = listOf(Color(0xFFFFE680), Color(0xFFFFA800))) { doubled = true; onDouble() }
                VSpace(10)
            }
            if (r.mode == GameMode.ADVENTURE && r.won && r.level < Levels.COUNT) {
                NeonButton(stringResource(R.string.next_level), p, Modifier.fillMaxWidth(), icon = GameIcon.PLAY, onClick = onNext)
                VSpace(10)
                NeonButton(stringResource(R.string.retry), p, Modifier.fillMaxWidth(), primary = false, onClick = onAgain)
            } else {
                NeonButton(stringResource(if (r.mode == GameMode.ADVENTURE) R.string.retry else R.string.play_again), p, Modifier.fillMaxWidth(), icon = GameIcon.RESTART, onClick = onAgain)
            }
            VSpace(10)
            NeonButton(stringResource(R.string.home), p, Modifier.fillMaxWidth(), primary = false, icon = GameIcon.HOME, onClick = onHome)
        }
    }
}
