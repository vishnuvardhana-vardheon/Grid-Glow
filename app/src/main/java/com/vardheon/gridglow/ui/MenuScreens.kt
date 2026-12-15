package com.vardheon.gridglow.ui

import android.app.Activity
import android.app.LocaleManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.LocaleList
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vardheon.gridglow.BuildConfig
import com.vardheon.gridglow.GridGlowApp
import com.vardheon.gridglow.R
import com.vardheon.gridglow.ads.BannerAd
import com.vardheon.gridglow.audio.Sfx
import com.vardheon.gridglow.data.Achievements
import com.vardheon.gridglow.data.Catalog
import com.vardheon.gridglow.data.Economy
import com.vardheon.gridglow.data.Reminders
import com.vardheon.gridglow.game.Levels
import com.vardheon.gridglow.online.LeaderEntry
import com.vardheon.gridglow.online.PlayGamesBridge
import com.vardheon.gridglow.render.Themes
import kotlinx.coroutines.launch

// ------------------------------------------------------------------ levels

@Composable
fun LevelsScreen(p: Palette, onBack: () -> Unit, onPlay: (Int) -> Unit) {
    val prefs = GridGlowApp.instance.prefs
    val unlocked = prefs.unlockedLevel()
    val time = rememberTime()
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    LaunchedEffect(Unit) { listState.scrollToItem((Levels.COUNT - unlocked - 2).coerceAtLeast(0)) }
    ScreenScaffold(stringResource(R.string.journey), p, onBack, trailing = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (prefs.winStreak >= 2) { GameIconView(GameIcon.FIRE, 18.dp, tint = Color(0xFFFF9A3D)); Text("${prefs.winStreak}  ", color = Color(0xFFFF9A3D), fontWeight = FontWeight.Black, fontSize = 16.sp) }
            GameIconView(GameIcon.STAR, 20.dp, tint = Color(0xFFFFC93C)); Text(" ${prefs.totalStars()}", color = Color(0xFFFFC93C), fontWeight = FontWeight.Black, fontSize = 18.sp)
        }
    }) {
        // Highest level at the top; the path winds down to level 1.
        LazyColumn(state = listState, contentPadding = PaddingValues(vertical = 24.dp)) {
            items((Levels.COUNT downTo 1).toList()) { n ->
                val open = n <= unlocked
                val current = n == unlocked
                val stars = prefs.levelStars(n)
                val gem = Levels.goal(n) == com.vardheon.gridglow.game.LevelGoal.GEMS
                val hard = Levels.isHard(n)
                // Node x follows a sine path.
                val fx = 0.5f + 0.32f * kotlin.math.sin(n * 0.9f)
                val fxNext = 0.5f + 0.32f * kotlin.math.sin((n - 1) * 0.9f)
                Box(Modifier.fillMaxWidth().height(108.dp)) {
                    androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                        if (n > 1) {
                            val a = Offset(size.width * fx, size.height / 2)
                            val b = Offset(size.width * fxNext, size.height * 1.5f)
                            val done = n - 1 < unlocked
                            for (k in 0..10) {
                                val f = k / 10f
                                val pt = Offset(a.x + (b.x - a.x) * f, a.y + (b.y - a.y) * f)
                                drawCircle(if (done) p.accent.copy(alpha = 0.8f) else Color.White.copy(alpha = 0.18f), if (done) 4f else 3f, pt)
                            }
                        }
                    }
                    val nodeSize = if (current) 78.dp else 62.dp
                    val pulse = if (current) 1f + 0.06f * kotlin.math.sin(time.value * 4f) else 1f
                    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
                        val nodeX = maxWidth * fx - nodeSize / 2
                        Column(Modifier.offset(x = nodeX - 12.dp).width(nodeSize + 24.dp).align(Alignment.CenterStart), horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.graphicsLayer { scaleX = pulse; scaleY = pulse }, contentAlignment = Alignment.Center) {
                                val colors = when {
                                    current -> listOf(p.accent, p.accent2)
                                    !open -> listOf(Color(0xFF3A3560), Color(0xFF26223F))
                                    hard -> listOf(Color(0xFFFF6B6B), Color(0xFFB0233D))
                                    gem -> listOf(Color(0xFF8FF3FF), Color(0xFF2B8CFF))
                                    else -> listOf(Color(0xFF7CFF6B), Color(0xFF2BAA6B))
                                }
                                Box(Modifier.size(nodeSize).clip(CircleShape).background(Brush.verticalGradient(colors))
                                    .border(3.dp, if (open) Color.White else Color.White.copy(alpha = 0.15f), CircleShape)
                                    .clickable(enabled = open) { click(); onPlay(n) }, contentAlignment = Alignment.Center) {
                                    if (open) Text("$n", color = if (current) p.ink else Color.White, fontSize = if (current) 26.sp else 20.sp, fontWeight = FontWeight.Bold, fontFamily = Display)
                                    else GameIconView(GameIcon.LOCK, 22.dp, tint = Color.White.copy(alpha = 0.5f))
                                }
                                if (gem && open) GameIconView(GameIcon.GEM, 20.dp, Modifier.align(Alignment.TopEnd), tint = Color(0xFF8FF3FF))
                                if (hard && open) GameIconView(GameIcon.FIRE, 20.dp, Modifier.align(Alignment.TopStart), tint = Color(0xFFFF6B3D))
                            }
                            if (open && !current) Stars(stars, size = 13)
                            if (current) Text(stringResource(R.string.play).uppercase(), color = p.accent, fontSize = 12.sp, fontWeight = FontWeight.Black)
                        }
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------- leaderboard

@Composable
fun LeaderboardScreen(p: Palette, onBack: () -> Unit) {
    val app = GridGlowApp.instance
    val online = app.online
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by remember { mutableIntStateOf(0) }
    var entries by remember { mutableStateOf<List<LeaderEntry>?>(null) }
    var signedIn by remember { mutableStateOf(online.profile() != null) }
    val boards = listOf("classic" to R.string.lb_classic, "blitz" to R.string.lb_blitz, online.dailyBoard() to R.string.lb_daily, online.weeklyBoard() to R.string.lb_weekly)
    LaunchedEffect(tab, signedIn) { entries = null; entries = online.topScores(boards[tab].first) }

    ScreenScaffold(stringResource(R.string.leaderboard), p, onBack, trailing = {
        if (PlayGamesBridge.enabled) Text(stringResource(R.string.play_games), color = p.accent, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { click(); PlayGamesBridge.showAchievements() })
    }) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            boards.forEachIndexed { i, (_, label) ->
                val sel = i == tab
                Box(Modifier.weight(1f).clip(CircleShape)
                    .background(if (sel) Brush.horizontalGradient(listOf(p.accent, p.accent2)) else Brush.horizontalGradient(listOf(Color.White.copy(alpha = 0.08f), Color.White.copy(alpha = 0.08f))))
                    .clickable { click(); tab = i }.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                    Text(stringResource(label), color = if (sel) Color(0xFF0B0820) else Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black, maxLines = 1)
                }
            }
        }
        VSpace(12)
        if (!online.enabled || !signedIn) {
            Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Medallion(GameIcon.TROPHY, 96.dp, Jewel.EMERALD)
                VSpace(12)
                Text(stringResource(R.string.lb_offline), color = Color.White.copy(alpha = 0.8f), textAlign = TextAlign.Center)
                VSpace(16)
                if (online.signInAvailable) NeonButton(stringResource(R.string.sign_in_google), p, Modifier.fillMaxWidth(), leading = "G") {
                    scope.launch {
                        online.signInWithGoogle(ctx as Activity).onSuccess { signedIn = true }
                            .onFailure { Toast.makeText(ctx, R.string.sign_in_failed, Toast.LENGTH_SHORT).show() }
                    }
                }
            }
            return@ScreenScaffold
        }
        val list = entries
        when {
            list == null -> Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = p.accent) }
            list.isEmpty() -> Text(stringResource(R.string.lb_empty), color = Color.White.copy(alpha = 0.7f), modifier = Modifier.fillMaxWidth().padding(40.dp), textAlign = TextAlign.Center)
            else -> LazyColumn(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(list) { i, e ->
                    val medalColor = when (i) { 0 -> Gold.mid; 1 -> Color(0xFFD8DEE9); 2 -> Color(0xFFE0915A); else -> null }
                    val shape = RoundedCornerShape(16.dp)
                    Row(Modifier.fillMaxWidth().clip(shape)
                        .background(if (e.isMe) p.accent.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.06f))
                        .border(1.dp, if (e.isMe) p.accent else Color.Transparent, shape)
                        .padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.width(44.dp), contentAlignment = Alignment.CenterStart) {
                            if (medalColor != null) Box(Modifier.size(34.dp).clip(CircleShape).background(Brush.verticalGradient(listOf(medalColor.lighten(0.4f), medalColor))).border(2.dp, Color.White.copy(alpha = 0.7f), CircleShape),
                                contentAlignment = Alignment.Center) { Text("${i + 1}", color = Color(0xFF3A2A00), fontWeight = FontWeight.Black, fontSize = 16.sp) }
                            else Text("${i + 1}", color = Color.White, fontWeight = FontWeight.Black, fontSize = 18.sp)
                        }
                        Text(if (e.isMe) "${e.name} (${stringResource(R.string.you)})" else e.name, color = Color.White, modifier = Modifier.weight(1f), maxLines = 1)
                        Text("%,d".format(e.score), color = p.accent, fontWeight = FontWeight.Black)
                    }
                }
            }
        }
    }
}

// -------------------------------------------------------------------- shop

@Composable
fun ShopScreen(p: Palette, onBack: () -> Unit, onThemeChanged: (String) -> Unit) {
    val app = GridGlowApp.instance
    val prefs = app.prefs
    val ctx = LocalContext.current
    val activity = ctx as Activity
    var coins by remember { mutableIntStateOf(prefs.coins) }
    var themeId by remember { mutableStateOf(prefs.themeId) }
    var refresh by remember { mutableIntStateOf(0) }
    val prices by app.billing.prices.collectAsState()
    LaunchedEffect(Unit) {
        app.purchaseEvents.collect { coins = prefs.coins; refresh++; app.sound.play(Sfx.NEW_BEST); Toast.makeText(ctx, R.string.thanks_purchase, Toast.LENGTH_LONG).show() }
    }
    fun spend(price: Int, action: () -> Unit) {
        if (prefs.coins < price) { Toast.makeText(ctx, R.string.not_enough_coins, Toast.LENGTH_SHORT).show(); app.sound.play(Sfx.INVALID); return }
        prefs.coins -= price; coins = prefs.coins; action(); app.sound.play(Sfx.COIN); refresh++
    }

    ScreenScaffold(stringResource(R.string.shop), p, onBack, trailing = { CoinChip(coins, p) }) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            refresh.let { }
            // Free coins
            GlassCard(p, Modifier.fillMaxWidth(), highlight = true, onClick = {
                app.ads.showRewarded(activity, "shop_coins", onReward = {
                    prefs.coins += Economy.rewardedCoins; coins = prefs.coins; app.sound.play(Sfx.COIN)
                }, onUnavailable = { Toast.makeText(ctx, R.string.ad_not_ready, Toast.LENGTH_SHORT).show() })
            }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Medallion(GameIcon.VIDEO, 48.dp, Jewel.EMERALD); Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.free_coins), color = Color.White, fontWeight = FontWeight.Black, fontSize = 18.sp)
                        Text(stringResource(R.string.watch_ad_coins, Economy.rewardedCoins), color = p.gold, fontWeight = FontWeight.Bold)
                    }
                    Text("▶", color = p.accent, fontSize = 24.sp)
                }
            }

            SectionLabel(stringResource(R.string.themes), p)
            Themes.all.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(bottom = 10.dp)) {
                    row.forEach { t ->
                        val owned = prefs.ownsTheme(t.id)
                        val equipped = themeId == t.id
                        val price = Economy.themePrice(t.id)
                        GlassCard(Palette.from(t), Modifier.weight(1f), highlight = equipped, onClick = {
                            when {
                                equipped -> {}
                                owned -> { prefs.themeId = t.id; themeId = t.id; onThemeChanged(t.id) }
                                else -> spend(price) { prefs.grantTheme(t.id); prefs.themeId = t.id; themeId = t.id; onThemeChanged(t.id) }
                            }
                        }) {
                            ThemePreview(t.blocks, Color(t.bgTop), Color(t.bgBottom), Color(t.slot))
                            VSpace(8)
                            Text(t.name, color = Color.White, fontWeight = FontWeight.Black, maxLines = 1)
                            when {
                                equipped -> Text(stringResource(R.string.equipped), color = Color(t.accent), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                owned -> Text(stringResource(R.string.equip), color = Color.White.copy(alpha = 0.8f), fontSize = 13.sp)
                                else -> Row(verticalAlignment = Alignment.CenterVertically) { CoinIcon(14.dp); Text(" ${"%,d".format(price)}", color = Color(0xFFFFC93C), fontWeight = FontWeight.Black) }
                            }
                        }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }

            SectionLabel(stringResource(R.string.block_styles), p)
            var styleId by remember { mutableStateOf(prefs.blockStyle) }
            Economy.styles.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(bottom = 10.dp)) {
                    row.forEach { id ->
                        val owned = prefs.ownsStyle(id)
                        val equipped = styleId == id
                        val price = Economy.stylePrice(id)
                        GlassCard(p, Modifier.weight(1f), highlight = equipped, onClick = {
                            when {
                                equipped -> {}
                                owned -> { prefs.blockStyle = id; styleId = id }
                                else -> spend(price) { prefs.grantStyle(id); prefs.blockStyle = id; styleId = id }
                            }
                        }) {
                            androidx.compose.ui.viewinterop.AndroidView(
                                factory = { c -> StylePreview(c, id, Themes.byId(themeId)) },
                                update = { it.themeRef = Themes.byId(themeId); it.invalidate() },
                                modifier = Modifier.fillMaxWidth().height(64.dp))
                            VSpace(6)
                            Text(styleName(id), color = Color.White, fontWeight = FontWeight.Black)
                            when {
                                equipped -> Text(stringResource(R.string.equipped), color = p.accent, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                owned -> Text(stringResource(R.string.equip), color = Color.White.copy(alpha = 0.8f), fontSize = 13.sp)
                                else -> Row(verticalAlignment = Alignment.CenterVertically) { CoinIcon(14.dp); Text(" ${"%,d".format(price)}", color = Color(0xFFFFC93C), fontWeight = FontWeight.Black) }
                            }
                        }
                    }
                }
            }

            SectionLabel(stringResource(R.string.power_ups), p)
            listOf(
                Triple(GameIcon.BOMB, R.string.power_bomb, Economy.bombPrice) to { prefs.stockBomb += 1 },
                Triple(GameIcon.ROTATE, R.string.power_rotate, Economy.rotatePrice) to { prefs.stockRotate += 1 },
                Triple(GameIcon.SHUFFLE, R.string.power_shuffle, Economy.shufflePrice) to { prefs.stockShuffle += 1 },
                Triple(GameIcon.UNDO, R.string.power_undo, Economy.undoPrice) to { prefs.stockUndo += 1 },
            ).forEach { (info, grant) ->
                val (icon, label, price) = info
                val have = when (label) { R.string.power_bomb -> prefs.stockBomb; R.string.power_rotate -> prefs.stockRotate; R.string.power_undo -> prefs.stockUndo; else -> prefs.stockShuffle }
                GlassCard(p, Modifier.fillMaxWidth().padding(bottom = 8.dp), onClick = { spend(price) { grant() } }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Medallion(icon, 46.dp, Jewel.SAPPHIRE); Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(label), color = Color.White, fontWeight = FontWeight.Black)
                            Text(stringResource(R.string.in_stock, have), color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp)
                        }
                        CoinIcon(16.dp); Text(" $price", color = Color(0xFFFFC93C), fontWeight = FontWeight.Black)
                    }
                }
            }

            SectionLabel(stringResource(R.string.coin_packs), p)
            Catalog.items.forEach { item ->
                val ownedOnce = !item.consumable && prefs.isUnlocked("owned_${item.id}")
                val price = prices[item.id]
                val title = when (item.id) {
                    "remove_ads" -> stringResource(R.string.remove_ads)
                    "starter_bundle" -> item.title
                    else -> stringResource(R.string.pack_coins, item.coins)
                }
                val desc = when (item.id) {
                    "remove_ads" -> stringResource(R.string.remove_ads_desc)
                    "starter_bundle" -> stringResource(R.string.starter_desc)
                    else -> if (item.bombs > 0) stringResource(R.string.pack_bonus, item.bombs) else item.title
                }
                val icon = when (item.id) { "remove_ads" -> GameIcon.CLOSE; "starter_bundle" -> GameIcon.GIFT; "coins_small" -> GameIcon.STAR; "coins_medium" -> GameIcon.CHEST; else -> GameIcon.CROWN }
                val jewel = when (item.id) { "remove_ads" -> Jewel.RUBY; "starter_bundle" -> Jewel.AMETHYST; "coins_small" -> Jewel.AMBER; "coins_medium" -> Jewel.SAPPHIRE; else -> Jewel.EMERALD }
                GlassCard(p, Modifier.fillMaxWidth().padding(bottom = 8.dp), highlight = item.id == "starter_bundle" && !ownedOnce, onClick = {
                    if (ownedOnce) return@GlassCard
                    if (!app.billing.buy(activity, item.id)) Toast.makeText(ctx, R.string.store_unavailable, Toast.LENGTH_SHORT).show()
                }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Medallion(icon, 48.dp, jewel); Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(title, color = Color.White, fontWeight = FontWeight.Black)
                            Text(desc, color = Color.White.copy(alpha = 0.65f), fontSize = 12.sp)
                        }
                        Text(if (ownedOnce) stringResource(R.string.owned) else price ?: "—", color = p.accent, fontWeight = FontWeight.Black)
                    }
                }
            }
            Text(stringResource(R.string.restore_purchases), color = Color.White.copy(alpha = 0.6f), modifier = Modifier.fillMaxWidth().clickable { click(); app.billing.restore() }.padding(16.dp), textAlign = TextAlign.Center)
            VSpace(12)
        }
        BannerAd(app.ads)
    }
}

@Composable
private fun ThemePreview(blocks: IntArray, top: Color, bottom: Color, slot: Color) {
    androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(70.dp).clip(RoundedCornerShape(12.dp)).background(Brush.verticalGradient(listOf(top, bottom)))) {
        val s = size.height / 3.4f
        val cols = (size.width / (s * 1.1f)).toInt()
        for (r in 0 until 3) for (c in 0 until cols) {
            val filled = (r * 7 + c * 3) % 5 != 0
            val color = if (filled) Color(blocks[(r + c) % blocks.size]) else slot
            drawRoundRect(color, Offset(c * s * 1.1f + s * 0.25f, r * s * 1.1f + s * 0.15f), Size(s, s), CornerRadius(s * 0.2f))
            if (filled) drawRoundRect(Color.White.copy(alpha = 0.35f), Offset(c * s * 1.1f + s * 0.35f, r * s * 1.1f + s * 0.22f), Size(s * 0.8f, s * 0.25f), CornerRadius(s * 0.1f))
        }
    }
}

// ------------------------------------------------------------ achievements

@Composable
fun AchievementsScreen(p: Palette, onBack: () -> Unit) {
    val prefs = GridGlowApp.instance.prefs
    ScreenScaffold(stringResource(R.string.achievements), p, onBack) {
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                SectionLabel(stringResource(R.string.stats), p)
                GlassCard(p, Modifier.fillMaxWidth()) {
                    listOf(
                        R.string.games_played to "%,d".format(prefs.gamesPlayed),
                        R.string.lines_cleared to "%,d".format(prefs.totalLines),
                        R.string.best_combo to "x${prefs.bestCombo}",
                        R.string.all_clears to "%,d".format(prefs.allClears),
                        R.string.total_score to "%,d".format(prefs.totalScore),
                    ).forEach { (l, v) ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                            Text(stringResource(l), color = Color.White.copy(alpha = 0.75f), modifier = Modifier.weight(1f))
                            Text(v, color = Color.White, fontWeight = FontWeight.Black)
                        }
                    }
                }
                SectionLabel("${stringResource(R.string.achievements)}  ${Achievements.all.count { prefs.isUnlocked(it.id) }}/${Achievements.all.size}", p)
            }
            items(Achievements.all) { a ->
                val got = prefs.isUnlocked(a.id)
                GlassCard(p, Modifier.fillMaxWidth(), highlight = got) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Medallion(if (got) GameIcon.MEDAL else GameIcon.LOCK, 48.dp, if (got) Jewel.AMBER else Jewel.AMETHYST)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(a.title, color = if (got) Color.White else Color.White.copy(alpha = 0.6f), fontWeight = FontWeight.Black)
                            Text(a.description, color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp)
                        }
                        if (!got) { CoinIcon(14.dp); Text(" ${Economy.achievementCoins()}", color = Color(0xFFFFC93C), fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- settings

@Composable
fun SettingsScreen(p: Palette, onBack: () -> Unit, onSignedOut: () -> Unit = {}, onTutorial: () -> Unit) {
    val app = GridGlowApp.instance
    val prefs = app.prefs
    val ctx = LocalContext.current
    val activity = ctx as Activity
    val scope = rememberCoroutineScope()
    var profile by remember { mutableStateOf(app.online.profile()) }
    var confirmDelete by remember { mutableStateOf(false) }

    @Composable
    fun Toggle(label: Int, initial: Boolean, onChange: (Boolean) -> Unit) {
        var v by remember { mutableStateOf(initial) }
        Row(Modifier.fillMaxWidth().clickable { v = !v; onChange(v); click() }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(label), color = Color.White, modifier = Modifier.weight(1f), fontSize = 16.sp)
            Switch(v, { v = it; onChange(it); click() }, colors = SwitchDefaults.colors(checkedTrackColor = p.accent, checkedThumbColor = Color.White))
        }
    }

    @Composable
    fun Link(label: String, onClick: () -> Unit) {
        Text(label, color = Color.White, fontSize = 16.sp, modifier = Modifier.fillMaxWidth().clickable { click(); onClick() }.padding(vertical = 12.dp))
    }

    ScreenScaffold(stringResource(R.string.settings), p, onBack) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            SectionLabel(stringResource(R.string.general), p)
            GlassCard(p, Modifier.fillMaxWidth()) {
                Toggle(R.string.sound, prefs.sound) { prefs.sound = it; app.sound.sfxEnabled = it }
                Toggle(R.string.music, prefs.music) { prefs.music = it; app.sound.musicEnabled = it }
                Toggle(R.string.haptics, prefs.haptics) { prefs.haptics = it; app.haptics.enabled = it }
                Toggle(R.string.tilt_3d, prefs.tilt3d) { prefs.tilt3d = it }
                Toggle(R.string.reminders, prefs.reminders) { prefs.reminders = it; Reminders.schedule(ctx, it) }
            }

            SectionLabel(stringResource(R.string.language), p)
            GlassCard(p, Modifier.fillMaxWidth()) {
                val langs = listOf("" to stringResource(R.string.language_system), "en" to "English", "hi" to "हिन्दी", "te" to "తెలుగు")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    langs.forEach { (code, name) ->
                        val sel = prefs.language == code
                        Box(Modifier.weight(1f).clip(CircleShape).background(if (sel) p.accent else Color.White.copy(alpha = 0.08f))
                            .clickable {
                                click(); prefs.language = code
                                if (Build.VERSION.SDK_INT >= 33) {
                                    ctx.getSystemService(LocaleManager::class.java).applicationLocales =
                                        if (code.isEmpty()) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(code)
                                } else activity.recreate()
                            }.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                            Text(name, color = if (sel) Color(0xFF0B0820) else Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }
            }

            SectionLabel(stringResource(R.string.account), p)
            GlassCard(p, Modifier.fillMaxWidth()) {
                val pr = profile
                if (pr != null) {
                    Text(stringResource(R.string.signed_in_as, pr.name), color = Color.White, fontWeight = FontWeight.Bold)
                    VSpace(6)
                    Link(stringResource(R.string.sign_out)) { scope.launch { app.online.signOut(); profile = null; onSignedOut() } }
                    Text(stringResource(R.string.delete_account), color = Color(0xFFFF6B6B), fontSize = 16.sp,
                        modifier = Modifier.fillMaxWidth().clickable { click(); confirmDelete = true }.padding(vertical = 12.dp))
                } else if (app.online.signInAvailable) {
                    Text(stringResource(R.string.sign_in_desc), color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp)
                    VSpace(10)
                    NeonButton(stringResource(R.string.sign_in_google), p, Modifier.fillMaxWidth(), leading = "G") {
                        scope.launch {
                            app.online.signInWithGoogle(activity).onSuccess { profile = it }
                                .onFailure { Toast.makeText(ctx, R.string.sign_in_failed, Toast.LENGTH_SHORT).show() }
                        }
                    }
                } else {
                    Text(stringResource(R.string.lb_offline), color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp)
                }
                if (PlayGamesBridge.enabled) Link(stringResource(R.string.play_games)) { if (PlayGamesBridge.signedIn) PlayGamesBridge.showAchievements() else PlayGamesBridge.signIn() }
            }

            SectionLabel(stringResource(R.string.how_to_play), p)
            GlassCard(p, Modifier.fillMaxWidth()) {
                Link(stringResource(R.string.how_to_play), onTutorial)
                Link(stringResource(R.string.privacy_policy)) { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(BuildConfig.PRIVACY_POLICY_URL))) }
                if (app.ads.privacyOptionsRequired) Link(stringResource(R.string.privacy_options)) { app.ads.showPrivacyOptions(activity) }
                Link(stringResource(R.string.restore_purchases)) { app.billing.restore() }
            }
            Text(stringResource(R.string.version, BuildConfig.VERSION_NAME), color = Color.White.copy(alpha = 0.4f), fontSize = 12.sp,
                modifier = Modifier.fillMaxWidth().padding(20.dp), textAlign = TextAlign.Center)
        }
    }

    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text(stringResource(R.string.delete_account)) },
        text = { Text(stringResource(R.string.delete_account_confirm)) },
        confirmButton = {
            TextButton(onClick = {
                confirmDelete = false
                scope.launch {
                    app.online.deleteAccount()
                        .onSuccess { profile = null; Toast.makeText(ctx, R.string.account_deleted, Toast.LENGTH_SHORT).show(); onSignedOut() }
                        .onFailure { Toast.makeText(ctx, it.message ?: "Error", Toast.LENGTH_LONG).show() }
                }
            }) { Text(stringResource(R.string.delete), color = Color(0xFFFF6B6B)) }
        },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) } },
    )
}


@Composable
private fun styleName(id: String) = stringResource(when (id) { "jelly" -> R.string.style_jelly; "neon" -> R.string.style_neon; "crystal" -> R.string.style_crystal; else -> R.string.style_gloss })

/** Tiny native view rendering real blocks in a given style for the shop. */
private class StylePreview(context: android.content.Context, style: String, var themeRef: com.vardheon.gridglow.render.GameTheme) : android.view.View(context) {
    private val painter = com.vardheon.gridglow.render.BlockPainter().apply { this.style = style }
    private var t = 0f
    override fun onDraw(canvas: android.graphics.Canvas) {
        val s = height * 0.62f
        val gap = s * 0.15f
        val total = 3 * s + 2 * gap
        val x0 = (width - total) / 2
        for (i in 0 until 3) {
            val bob = kotlin.math.sin(t * 2f + i) * s * 0.05f
            painter.draw(canvas, themeRef.blocks[i * 2], x0 + i * (s + gap), (height - s) / 2 + bob, s)
        }
        if (i0 == 0) painter.drawGem(canvas, x0 + s / 2, height / 2f, s * 0.6f, t)
        t += 0.016f
        postInvalidateOnAnimation()
    }
    private val i0 = 0
}
