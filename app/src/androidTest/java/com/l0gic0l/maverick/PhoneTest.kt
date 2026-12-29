package com.l0gic0l.maverick

import android.Manifest
import android.graphics.Bitmap
import android.graphics.Color
import android.media.MediaMetadataRetriever
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.l0gic0l.maverick.film.*
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToLong
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** What only a real Android can tell: whether the camera records, and whether the encoder makes a film out of it. */
@RunWith(AndroidJUnit4::class)
class PhoneTest {
    private val tools = InstrumentationRegistry.getInstrumentation()
    private val app = MaverickApp.of(tools.targetContext)
    private val clip = File(tools.targetContext.cacheDir, "clip.mp4")

    init { tools.uiAutomation.grantRuntimePermission(tools.targetContext.packageName, Manifest.permission.CAMERA) }
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Before fun unpack() { tools.context.assets.open("clip.mp4").use { from -> clip.outputStream().use { from.copyTo(it) } } }

    private fun <T> look(file: File, f: (MediaMetadataRetriever) -> T): T = MediaMetadataRetriever().let { m -> try { m.setDataSource(file.path); f(m) } finally { m.release() } }
    private fun MediaMetadataRetriever.number(key: Int) = extractMetadata(key)!!.toLong()
    private fun light(b: Bitmap): Int { var sum = 0; for (x in 1..9) for (y in 1..9) b.getPixel(b.width * x / 10, b.height * y / 10).let { sum += (Color.red(it) + Color.green(it) + Color.blue(it)) / 3 }; return sum / 81 }

    private fun make(id: String, format: Format, sound: Sound) {
        val p = preset(id)!!
        val film = Film("t", id, "A Title", format, sound, p.shots.indices.associateWith { i -> Take("clip.mp4", 700, 700 + (p.motion(i).clip * 1000).roundToLong()) })
        val to = File(tools.targetContext.cacheDir, "$id.mp4")
        var part = 0f
        runBlocking { app.studio.make(film, { clip }, to) { part = it } }
        look(to) { m ->
            val length = m.number(MediaMetadataRetriever.METADATA_KEY_DURATION)
            assertTrue("$length ms instead of ${p.seconds} s", abs(length - p.seconds * 1000) < 400)
            assertEquals("yes", m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO))
            // Some encoders write a tall film as a wide one that is turned.
            val sides = listOf(m.number(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH), m.number(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT))
            val turned = m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION).let { it == "90" || it == "270" }
            assertEquals(listOf(format.width.toLong(), format.height.toLong()), if (turned) sides.reversed() else sides)
            fun at(ms: Long) = light(m.getFrameAtTime(ms * 1000, MediaMetadataRetriever.OPTION_CLOSEST)!!)
            assertTrue("dark in the middle", at(length / 2) > 50)
            assertTrue("starts in the dark", at(0) < 25)
            assertTrue("ends in the dark", at(length - 60) < 40)
        }
    }

    @Test fun aWideFilmWithMusic() = make("out-there", Format.WIDE, Sound.MUSIC)
    @Test fun aTallFilmWithBothSoundsAndAFastShot() = make("on-the-road", Format.TALL, Sound.BOTH)
    @Test fun aFilmWithTheSoundOfTheScene() = make("portrait", Format.WIDE, Sound.SCENE)

    @Test fun theCameraShootsAShot() {
        rule.onNodeWithText("Out There").performScrollTo().performClick()
        rule.waitUntil(20_000) { rule.onAllNodes(hasText("Start this film")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("Start this film").performClick()
        val start = hasText("Shoot \u201CThe view\u201D")
        rule.waitUntil(20_000) { rule.onAllNodes(start).fetchSemanticsNodes().isNotEmpty() }
        rule.onNode(start).performClick()
        rule.waitUntil(30_000) { rule.onAllNodes(hasContentDescription("Shoot")).fetchSemanticsNodes().isNotEmpty() }
        // The camera takes a while to open, and a slow machine longer.
        Thread.sleep(10_000)
        rule.onNodeWithContentDescription("Shoot").performClick()
        rule.waitUntil(90_000) { rule.onAllNodes(hasText("Keep it")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("Keep it").performClick()
        rule.waitUntil(20_000) { app.films.state.value.firstOrNull()?.takes?.isNotEmpty() == true }
        val film = app.films.state.value.first()
        val take = film.takes.getValue(0)
        assertEquals((film.plan.motion(0).clip * 1000).toDouble(), (take.to - take.from).toDouble(), 2.0)
        val length = look(app.films.file(film, take.file)) { it.number(MediaMetadataRetriever.METADATA_KEY_DURATION) }
        assertTrue("the cut at ${take.to} ms lies in a recording of $length ms", length >= take.to - 100)
        rule.waitUntil(20_000) { rule.onAllNodes(hasText("On the way")).fetchSemanticsNodes().isNotEmpty() }
    }
}
