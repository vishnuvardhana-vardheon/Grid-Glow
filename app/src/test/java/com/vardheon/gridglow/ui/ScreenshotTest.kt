package com.vardheon.gridglow.ui

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import com.vardheon.gridglow.GridGlowApp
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
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class ScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private val app get() = ApplicationProvider.getApplicationContext<GridGlowApp>()

    private fun seed() {
        val prefs = app.prefs
        prefs.tutorialSeen = true
        prefs.guestChosen = true
        prefs.coins = 1250
        prefs.playerName = "Player"
        for (lv in 1..12) prefs.setLevelStars(lv, if (lv % 3 == 0) 2 else 3)
        prefs.setBest(GameMode.CLASSIC, 18450)
        prefs.setBest(GameMode.BLITZ, 9200)
    }

    private fun shoot(name: String, waitMs: Long = 4000, content: @Composable () -> Unit) {
        assumeTrue(System.getProperty("screenshots") == "true")
        seed()
        rule.mainClock.autoAdvance = false
        rule.setContent { GridGlowTheme { content() } }
        var t = 0L
        while (t < waitMs) { rule.mainClock.advanceTimeBy(250); t += 250 }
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

    @Test fun game() = shoot("3_game", 5000) {
        val t = theme()
        GameScreen(GameMode.CLASSIC, 0, false, t, Palette.from(t), {}, { _, _ -> })
    }

    @Test fun journey() = shoot("4_journey") { val t = theme(); LevelsScreen(Palette.from(t), {}) {} }

    @Test fun shop() = shoot("5_shop") { val t = theme(); ShopScreen(Palette.from(t), {}) {} }

    @Test fun achievements() = shoot("6_achievements") { val t = theme(); AchievementsScreen(Palette.from(t)) {} }
}
