package com.l0gic0l.maverick.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.l0gic0l.maverick.MaverickApp
import com.l0gic0l.maverick.data.AccentColor
import com.l0gic0l.maverick.data.ThemeMode
import com.l0gic0l.maverick.data.UiPrefs
import com.l0gic0l.maverick.film.*
import com.l0gic0l.maverick.gimbal.GimbalState
import com.l0gic0l.maverick.gimbal.Link
import com.l0gic0l.maverick.ui.shoot.FinderFace
import com.l0gic0l.maverick.ui.theme.MaverickTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Walks through the app and takes a picture of every page. */
@RunWith(RobolectricTestRunner::class)
class ScreensTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val app get() = ApplicationProvider.getApplicationContext<MaverickApp>()
    private val model by lazy { AppModel(app) }

    private fun shot(name: String) = captureScreenRoboImage("src/test/screenshots/$name.png")
    private fun look(theme: ThemeMode = ThemeMode.LIGHT) = model.change { copy(theme = theme, dynamicColor = false, accent = AccentColor.PURPLE) }

    private fun open(theme: ThemeMode = ThemeMode.LIGHT) {
        look(theme)
        rule.setContent { Shell(model) }
        rule.waitForIdle()
    }

    /** A film with [n] shots, whose files are empty. */
    private fun film(n: Int): Film {
        val f = model.begin(preset("out-there")!!, "Our Sunday", Format.WIDE)
        for (i in 0 until n) { app.films.file(f, "$i.mp4").writeText("x"); model.keep(f, i, Take("$i.mp4", 1_000, 4_000)) }
        return f
    }

    @Test fun fromAPresetToAFilm() {
        open()
        shot("films")
        rule.onNodeWithText("City Rush").performScrollTo().performClick()
        rule.waitForIdle()
        shot("preset")
        rule.onNodeWithText("Tall 9:16").performScrollTo().performClick()
        rule.onNodeWithText("Start this film").performClick()
        rule.waitForIdle()
        shot("film-new")
        val f = model.films.value.single()
        assertEquals("city-rush", f.preset)
        assertEquals(Format.TALL, f.format)
        rule.onNodeWithText("Shoot \u201CThe street\u201D").assertExists()
    }

    @Test fun aPresetOfOnesOwn() {
        open()
        rule.onNodeWithText("City Rush").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Make your own from this").performClick()
        rule.waitForIdle()
        shot("edit")
        rule.onNodeWithText("Slow").performScrollTo().performClick()
        rule.onNodeWithText("Traffic").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Whip up").performScrollTo().performClick()
        rule.onNodeWithText("Far").performScrollTo().performClick()
        shot("edit-shot")
        rule.onNodeWithContentDescription("Move Traffic up").performScrollTo().performClick()
        rule.waitForIdle()
        val p = model.own.value.single()
        assertEquals(72, p.bpm)
        assertEquals("Traffic", p.shots[0].title)
        assertEquals(Whip.UP, p.shots[0].exit)
        assertTrue(p.shots[0].far)
        rule.onNodeWithContentDescription("Remove Traffic").performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals(7, model.own.value.single().shots.size)
        rule.onNodeWithContentDescription("Back").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Start this film").performClick()
        rule.waitForIdle()
        assertEquals("My City Rush", model.films.value.single().plan.title)
        rule.onNodeWithContentDescription("Back").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Your presets").assertExists()
        shot("films-own")
    }

    @Test fun aHalfFinishedFilm() {
        film(3)
        open(ThemeMode.DARK)
        shot("films-dark")
        rule.onAllNodesWithText("Our Sunday").onFirst().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Shoot \u201CLook up\u201D").assertExists()
        shot("film-dark")
        rule.onNodeWithContentDescription("Delete the film").performClick()
        rule.onNodeWithText("Delete").performClick()
        rule.waitForIdle()
        assertTrue(model.films.value.isEmpty())
        rule.onNodeWithText("Short films that move").assertExists()
    }

    @Test fun aFilmWithAllShotsCanBeMade() {
        film(6)
        open()
        rule.onAllNodesWithText("Our Sunday").onFirst().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Make the film").assertExists()
        shot("film-complete")
        // Other colors and other music than the preset has, and the preset's own again.
        rule.onNodeWithText("Warm").performScrollTo().performClick()
        rule.onNodeWithText("Calm").performScrollTo().performClick()
        rule.waitForIdle()
        shot("film-colors")
        model.films.value.single().let { assertEquals(Look.WARM, it.colors); assertEquals(Mood.CALM, it.music) }
        rule.onNodeWithText("Vivid").performScrollTo().performClick()
        assertEquals(null, model.films.value.single().look)
    }

    @Test fun aShotCanBeTakenOut() {
        film(2)
        open()
        rule.onAllNodesWithText("Our Sunday").onFirst().performClick()
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Use a clip for Up close").assertExists()
        rule.onNodeWithText("On the way").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Use a clip from this phone").assertExists()
        shot("film-shot")
        rule.onNodeWithText("Take it out").performClick()
        rule.waitForIdle()
        assertEquals(setOf(0), model.films.value.single().takes.keys)
    }

    @Test fun gimbalAndSettings() {
        open()
        rule.onAllNodesWithText("Gimbal").onLast().performClick()
        rule.waitForIdle()
        shot("gimbal")
        rule.onAllNodesWithText("Settings").onLast().performClick()
        rule.waitForIdle()
        shot("settings")
        for (page in listOf("Filming", "Look", "Motion and touch", "About")) {
            rule.onNodeWithText(page).performScrollTo().performClick()
            rule.waitForIdle()
            shot("settings-${page.lowercase().replace(' ', '-')}")
            rule.onNodeWithContentDescription("Back").performClick()
            rule.waitForIdle()
        }
    }

    @Test @Config(qualifiers = "w841dp-h701dp-xhdpi") fun unfolded() { film(3); open(); shot("films-unfolded"); rule.onAllNodesWithText("Gimbal").onLast().performClick(); rule.waitForIdle(); shot("gimbal-unfolded") }

    private fun face(stage: Stage, gimbal: GimbalState, i: Int = 0, format: Format = Format.WIDE) {
        rule.setContent {
            MaverickTheme(UiPrefs(dynamicColor = false)) {
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF9CC7E8), Color(0xFFE9D3B0), Color(0xFF5E7A4E))))) {
                    CompositionLocalProvider(LocalContentColor provides Color.White) { FinderFace(Film("a", "out-there", "", format), i, stage, gimbal, UiPrefs(), false, {}, {}, {}, {}, {}, {}) }
                }
            }
        }
        rule.waitForIdle()
    }
    private val ready = GimbalState(Link.READY, "OM3", 0f, 0f, true, 80)
    @Test @Config(qualifiers = "w891dp-h411dp-land-xxhdpi") fun shootReady() { face(Stage.Ready, ready); rule.onNodeWithText("Gimbal ready").assertExists(); shot("shoot-ready") }
    @Test @Config(qualifiers = "w891dp-h411dp-land-xxhdpi") fun shootCount() { face(Stage.Count(3), ready); shot("shoot-count") }
    @Test @Config(qualifiers = "w891dp-h411dp-land-xxhdpi") fun shootByHand() { val m = preset("out-there")!!.motion(0); face(Stage.Rolling(m.clip - 0.1f), GimbalState()); rule.onNodeWithText("Quickly right").assertExists(); shot("shoot-by-hand") }
    @Test fun shootTall() { face(Stage.Ready, ready, 3, Format.TALL); rule.onNodeWithText("Stand the phone up").assertExists(); shot("shoot-tall") }
}
