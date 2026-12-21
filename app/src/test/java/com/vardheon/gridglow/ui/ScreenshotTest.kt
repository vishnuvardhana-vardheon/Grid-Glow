package com.vardheon.gridglow.ui

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import com.vardheon.gridglow.GridGlowApp
import com.vardheon.gridglow.data.Economy
import com.vardheon.gridglow.game.GameEngine
import com.vardheon.gridglow.game.GameMode
import com.vardheon.gridglow.render.Themes
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Renders the real screens to PNGs (Play Store screenshots). Skipped unless run with -Pscreenshots:
 *   ./gradlew :app:testDebugUnitTest -Pscreenshots --tests '*ScreenshotTest*'
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [32], qualifiers = "w411dp-h891dp-xxhdpi")
class ScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private val app get() = ApplicationProvider.getApplicationContext<GridGlowApp>()

    private fun seed() {
        val prefs = app.prefs
        prefs.tutorialSeen = true
        prefs.guestChosen = true
        Economy.claimLoginReward(prefs, false)
        prefs.coins = 1250
        prefs.playerName = "Player"
        for (lv in 1..12) prefs.setLevelStars(lv, if (lv % 3 == 0) 2 else 3)
        prefs.setBest(GameMode.CLASSIC, 18450)
        prefs.setBest(GameMode.BLITZ, 9200)
    }

    /** A believable mid-game: a dozen pieces placed, then saved so GameScreen can resume it. */
    private fun midGame() {
        val e = GameEngine(GameMode.CLASSIC, 42L)
        var placed = 0
        var guard = 0
        while (placed < 10 && guard++ < 200) {
            if (e.tray.all { it == null }) e.refillTray()
            var done = false
            loop@ for (i in e.tray.indices) {
                val piece = e.tray[i] ?: continue
                for (r in GameEngine.SIZE - 1 downTo 0) for (c in 0 until GameEngine.SIZE) {
                    if (e.canPlace(piece, r, c) && e.previewClears(piece, r, c).let { it.first.isEmpty() && it.second.isEmpty() }) {
                        e.place(i, r, c); placed++; done = true; break@loop
                    }
                }
            }
            if (!done) break
        }
        if (e.tray.all { it == null }) e.refillTray()
        app.prefs.saveGame(e.save())
    }

    private fun shoot(name: String, waitMs: Long = 4000, content: @Composable () -> Unit) {
        assumeTrue(System.getProperty("screenshots") == "true")
        seed()
        rule.mainClock.autoAdvance = false
        rule.setContent { GridGlowTheme { content() } }
        var t = 0L
        while (t < waitMs) {
            // Advance both clocks: Compose animations and the View/Choreographer animators GameView uses.
            rule.mainClock.advanceTimeBy(250)
            org.robolectric.shadows.ShadowLooper.idleMainLooper(250, java.util.concurrent.TimeUnit.MILLISECONDS)
            t += 250
        }
        var bmp: Bitmap? = null
        rule.runOnIdle {
            val root = rule.onRoot().fetchSemanticsNode().root as ViewRootForTest
            val view = root.view.rootView
            bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also { view.draw(android.graphics.Canvas(it)) }
        }
        val dir = File(System.getProperty("screenshotDir") ?: "build/screenshots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bmp!!.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun theme() = Themes.byId(app.prefs.themeId)

    @Test fun login() = shoot("1_login") { val t = theme(); LoginScreen(Palette.from(t), t) {} }

    @Test fun home() = shoot("2_home") { val t = theme(); HomeScreen(Palette.from(t), t, 0, { _, _ -> }, {}, {}) }

    @Test fun game() {
        assumeTrue(System.getProperty("screenshots") == "true")
        midGame()
        shoot("3_game", 5000) {
            val t = theme()
            GameScreen(GameMode.CLASSIC, 0, true, t, Palette.from(t), {}, { _, _ -> })
        }
    }

    @Test fun journey() = shoot("4_journey") { val t = theme(); LevelsScreen(Palette.from(t), {}) {} }

    @Test fun shop() = shoot("5_shop") { val t = theme(); ShopScreen(Palette.from(t), {}) {} }

    @Test fun achievements() = shoot("6_achievements") { val t = theme(); AchievementsScreen(Palette.from(t)) {} }
}
