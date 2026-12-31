package com.l0gic0l.maverick

import android.graphics.Bitmap
import android.graphics.Color
import android.media.MediaMetadataRetriever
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
import org.junit.Test
import org.junit.runner.RunWith

internal fun <T> look(file: File, f: (MediaMetadataRetriever) -> T): T = MediaMetadataRetriever().let { m -> try { m.setDataSource(file.path); f(m) } finally { m.release() } }
internal fun MediaMetadataRetriever.number(key: Int) = extractMetadata(key)!!.toLong()

/** Whether a real Android's encoder makes a film out of the shots. No screen is open, as its moving previews would slow the work down. */
@RunWith(AndroidJUnit4::class)
class RenderTest {
    private val tools = InstrumentationRegistry.getInstrumentation()
    private val app = MaverickApp.of(tools.targetContext)
    private val clip = File(tools.targetContext.cacheDir, "clip.mp4")

    @Before fun unpack() { tools.context.assets.open("clip.mp4").use { from -> clip.outputStream().use { from.copyTo(it) } } }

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
            fun at(ms: Long) = m.getFrameAtTime(ms * 1000, MediaMetadataRetriever.OPTION_CLOSEST)?.let(::light)
            assertTrue("dark in the middle", at(length / 2)!! > 50)
            assertTrue("starts in the dark", at(0)!! < 25)
            // The sound can be a little longer than the picture, and Android 8 has no frame to show after the last one.
            val last = (60L..180L step 30).firstNotNullOfOrNull { at(length - it) }
            assertTrue("ends in the dark: $last", last != null && last < 40)
        }
    }

    @Test fun aWideFilmWithMusic() = make("out-there", Format.WIDE, Sound.MUSIC)
    @Test fun aTallFilmWithBothSoundsAndAFastShot() = make("on-the-road", Format.TALL, Sound.BOTH)
    @Test fun aFilmWithTheSoundOfTheScene() = make("portrait", Format.WIDE, Sound.SCENE)
}
