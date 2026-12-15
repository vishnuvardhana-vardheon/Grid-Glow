package com.vardheon.gridglow

import android.Manifest
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import com.google.android.play.core.review.ReviewManagerFactory
import com.vardheon.gridglow.game.GameMode
import com.vardheon.gridglow.online.PlayGamesBridge
import com.vardheon.gridglow.render.Themes
import com.vardheon.gridglow.ui.AchievementsScreen
import com.vardheon.gridglow.ui.GameScreen
import com.vardheon.gridglow.ui.GridGlowTheme
import com.vardheon.gridglow.ui.HomeScreen
import com.vardheon.gridglow.ui.LeaderboardScreen
import com.vardheon.gridglow.ui.LevelsScreen
import com.vardheon.gridglow.ui.LoginScreen
import com.vardheon.gridglow.ui.Palette
import com.vardheon.gridglow.ui.SettingsScreen
import com.vardheon.gridglow.ui.ShopScreen
import kotlinx.coroutines.launch
import java.util.Locale

sealed interface Route {
    data object Login : Route
    data object Home : Route
    data class Game(val mode: GameMode, val level: Int, val resume: Boolean, val nonce: Long = System.nanoTime()) : Route
    data object Levels : Route
    data object Leaderboard : Route
    data object Shop : Route
    data object Settings : Route
    data object Achievements : Route
}

class MainActivity : ComponentActivity() {

    private val notifPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun attachBaseContext(base: Context) {
        // Android 13+ handles per-app language natively; older versions get a wrapped context.
        val lang = base.getSharedPreferences("gridglow", MODE_PRIVATE).getString("lang", "") ?: ""
        if (Build.VERSION.SDK_INT < 33 && lang.isNotEmpty()) {
            val cfg = Configuration(base.resources.configuration)
            cfg.setLocale(Locale.forLanguageTag(lang))
            super.attachBaseContext(base.createConfigurationContext(cfg))
        } else super.attachBaseContext(base)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(0), navigationBarStyle = SystemBarStyle.dark(0))
        super.onCreate(savedInstanceState)
        val app = GridGlowApp.instance
        app.ads.gatherConsent(this)
        PlayGamesBridge.attach(this)
        lifecycleScope.launch { app.online.syncCloud() }

        setContent {
            GridGlowTheme {
                var themeId by remember { mutableStateOf(app.prefs.themeId) }
                val theme = Themes.byId(themeId)
                val p = Palette.from(theme)
                val needsLogin = app.online.profile() == null && !app.prefs.guestChosen
                var route by remember { mutableStateOf<Route>(if (needsLogin) Route.Login else Route.Home) }
                var homeRefresh by remember { mutableIntStateOf(0) }
                fun go(r: Route) { route = r; if (r == Route.Home) { homeRefresh++; maybeAskExtras() } }

                BackHandler(enabled = route != Route.Home && route != Route.Login && route !is Route.Game) { go(Route.Home) }

                AnimatedContent(route, transitionSpec = { (fadeIn() + scaleIn(initialScale = 0.96f)) togetherWith fadeOut() }, label = "nav") { r ->
                    when (r) {
                        Route.Login -> LoginScreen(p, theme) { go(Route.Home) }
                        Route.Home -> HomeScreen(p, theme, homeRefresh,
                            onPlay = { mode, resume -> go(Route.Game(mode, 0, resume)) },
                            onLevels = { go(Route.Levels) },
                            onNav = { dest ->
                                go(when (dest) {
                                    "shop" -> Route.Shop; "leaderboard" -> Route.Leaderboard
                                    "achievements" -> Route.Achievements; else -> Route.Settings
                                })
                            })
                        is Route.Game -> GameScreen(r.mode, r.level, r.resume, theme, p,
                            onHome = { go(Route.Home) },
                            onRestart = { mode, level -> go(Route.Game(mode, level, false)) })
                        Route.Levels -> LevelsScreen(p, { go(Route.Home) }) { n -> go(Route.Game(GameMode.ADVENTURE, n, false)) }
                        Route.Leaderboard -> LeaderboardScreen(p) { go(Route.Home) }
                        Route.Shop -> ShopScreen(p, { go(Route.Home) }) { themeId = it }
                        Route.Achievements -> AchievementsScreen(p) { go(Route.Home) }
                        Route.Settings -> SettingsScreen(p, { go(Route.Home) }, onSignedOut = { app.prefs.guestChosen = false; go(Route.Login) }) {
                            app.prefs.tutorialSeen = false; go(Route.Game(GameMode.CLASSIC, 0, false))
                        }
                    }
                }
            }
        }
    }

    /** Asks for notifications after the first game, and for a Play review once players are hooked. */
    private fun maybeAskExtras() {
        val prefs = GridGlowApp.instance.prefs
        if (Build.VERSION.SDK_INT >= 33 && !prefs.notificationsAsked && prefs.gamesPlayed >= 1) {
            prefs.notificationsAsked = true
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        if (!prefs.reviewAsked && prefs.gamesPlayed >= 8 && prefs.highestBest() >= 2000) {
            prefs.reviewAsked = true
            val rm = ReviewManagerFactory.create(this)
            rm.requestReviewFlow().addOnSuccessListener { info -> rm.launchReviewFlow(this, info) }
        }
    }

    override fun onDestroy() {
        PlayGamesBridge.detach(this)
        super.onDestroy()
    }
}
