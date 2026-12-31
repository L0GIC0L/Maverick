package com.l0gic0l.maverick.film

import com.l0gic0l.maverick.gimbal.GimbalState
import com.l0gic0l.maverick.gimbal.Head
import com.l0gic0l.maverick.gimbal.Link
import java.io.File
import kotlin.math.abs
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MotionTest {
    private val every = PRESETS.flatMap { p -> p.shots.indices.map { Triple(p, it, p.motion(it)) } }

    @Test fun aGlideCoversItsDegreesBetweenTheCuts() {
        val m = Motion(4f, Way(20f, -8f), null, null, Frame.START)
        val way = m.place(4f) - m.place(0f)
        assertEquals(20f, way.yaw, 0.1f)
        assertEquals(-8f, way.pitch, 0.1f)
        assertEquals(0f, m.place(0f).yaw, 0.1f)
    }

    @Test fun whatIsFramedIsWhereTheShotRests() {
        assertEquals(0f, Motion(3f, Way(30f, 0f), null, null, Frame.END).run { place(3f).yaw }, 0.1f)
        // After the whip has died out, not at the cut.
        val m = Motion(3f, Way.NONE, Whip.RIGHT, null, Frame.START)
        assertEquals(0f, m.place(m.whip).yaw, 0.1f)
        assertTrue(m.place(m.from).yaw < -40)
    }

    /** This is what makes the transitions seamless. */
    @Test fun aShotComesInAsFastAsTheOneBeforeWentOut() {
        for (p in PRESETS) for (i in 1..p.shots.lastIndex) {
            val whip = p.shots[i - 1].exit ?: continue
            val out = p.motion(i - 1).let { it.rate(it.clip) }
            val into = p.motion(i).rate(0f)
            for (r in listOf(out, into)) assertTrue("${p.id} $i", r.yaw * whip.x + r.pitch * whip.y > 75)
            assertTrue("${p.id} $i: $out, then $into", abs(out.yaw - into.yaw) < 25 && abs(out.pitch - into.pitch) < 25)
        }
    }

    @Test fun nothingAsksTheGimbalForMoreThanItCanDo() {
        for ((p, i, m) in every) {
            var t = m.from
            while (t < m.to) { val r = m.rate(t); assertTrue("${p.id} $i at $t: $r", abs(r.yaw) <= 120 && abs(r.pitch) <= 120); t += 0.02f }
            assertEquals(Way.NONE, m.rate(m.from))
            assertEquals(Way.NONE, m.rate(m.to))
            // Room on both sides, so that the handle does not have to point exactly at the subject.
            assertTrue("${p.id} $i", m.right < 125 && m.left > -125)
            assertTrue("${p.id} $i: ${m.low} to ${m.high}", m.high < 90 && m.low > -90)
        }
    }

    @Test fun presetsAreWhole() {
        assertEquals(PRESETS.size, PRESETS.map { it.id }.toSet().size)
        for (p in PRESETS) {
            assertNull("${p.id} leaves into nothing", p.shots.last().exit)
            assertTrue(p.id, p.seconds in 10f..30f)
            // Bars of four beats, so that the music comes to its end.
            assertEquals(p.id, 0, p.shots.sumOf { it.beats } % 2)
        }
    }
}

class TuneTest {
    @Test fun everyMoodIsHeardAndDoesNotClip() {
        for (p in PRESETS) {
            val s = Tune.make(p.mood, p.bpm, p.shots.sumOf { it.beats })
            assertEquals(p.seconds, s.size / 2f / Tune.RATE, 0.01f)
            assertTrue("${p.id} ${Tune.peak(s)}", Tune.peak(s) in 0.25f..0.95f)
            assertTrue("ends in silence", Tune.peak(s.copyOfRange(s.size - 400, s.size)) < 0.02f)
        }
    }

    @get:Rule val folder = TemporaryFolder()
    @Test fun theFileIsAWav() {
        val f = File(folder.root, "a.wav")
        Tune.write(floatArrayOf(0f, 1f, -1f, 0.5f), f)
        assertEquals(44 + 8, f.length().toInt())
        assertEquals("RIFF", String(f.readBytes(), 0, 4))
    }
}

class FilmsTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun filmsComeBackAndLoseWhatIsGone() {
        val films = Films(folder.root)
        films.add(Film("a", "reveal", "Hello", Format.TALL, made = 3))
        films.file(films.find("a")!!, "one.mp4").writeText("x")
        films.file(films.find("a")!!, "two.mp4").writeText("x")
        films.change("a") { copy(takes = mapOf(0 to Take("one.mp4", 10, 20), 1 to Take("two.mp4", 10, 20))) }
        assertEquals(2, films.find("a")!!.next)
        File(films.folder("a"), "one.mp4").delete()
        val again = Films(folder.root).find("a")!!
        assertEquals(setOf(1), again.takes.keys)
        assertEquals(Format.TALL, again.format)
        assertEquals(0, again.next)
    }

    @Test fun aPieceOfALongerClipStaysInsideIt() {
        val t = Take.middle("a.mp4", 10_000, 3_000)
        assertEquals(3_500L to 6_500L, t.from to t.to); assertEquals(7_000L, t.spare)
        assertEquals(7_000L to 10_000L, t.startingAt(9_000).let { it.from to it.to }); assertEquals(0L, t.startingAt(-5).from)
        assertEquals("a shot of the camera is cut where the gimbal turned", 0L, Take("b.mp4", 400, 3_400, true).spare)
    }

    @Test fun choosingWhatIsAlreadyChosenKeepsTheFinishedFilm() {
        val root = java.nio.file.Files.createTempDirectory("films").toFile()
        val films = Films(root)
        films.add(Film("a", PRESETS[0].id, "One", done = "film.mp4"))
        assertEquals("film.mp4", films.change("a") { copy(sound = Sound.MUSIC) }!!.done)
        assertEquals(null, films.change("a") { copy(look = Look.MONO) }!!.done)
        root.deleteRecursively()
    }

    @Test fun aNewTakeReplacesTheOldFileAndTheFinishedFilm() {
        val films = Films(folder.root)
        films.add(Film("a", "reveal", ""))
        fun put(name: String) = File(films.folder("a"), name).also { it.writeText("x") }
        val old = put("one.mp4"); val done = put("done.mp4"); val new = put("new.mp4")
        films.change("a") { copy(takes = mapOf(0 to Take("one.mp4", 0, 1))) }
        films.change("a", keeps = true) { copy(done = "done.mp4") }
        assertTrue(done.exists())
        films.change("a") { copy(takes = takes + (0 to Take("new.mp4", 0, 1))) }
        assertNull(films.find("a")!!.done)
        assertFalse(old.exists() || done.exists())
        assertTrue(new.exists())
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class DirectorTest {
    /** A gimbal that does what it is told, on the clock of the test. */
    private class Fake(val scope: TestScope, override var now: GimbalState = GimbalState(Link.READY, pan = 0f)) : Head {
        var at = Way.NONE
        var speed = Way.NONE
        private var each: (() -> Unit)? = null
        val seen = ArrayList<Pair<Long, Way>>()
        override fun move(speed: Way) { this.speed = speed }
        override fun turn(by: Way, seconds: Float) { at += by }
        override fun pace(each: (() -> Unit)?) { this.each = each }
        suspend fun run() { while (true) { each?.invoke(); delay(5); at += speed * 0.005f; seen += scope.currentTime to at } }
    }
    private class FakeReel(val scope: TestScope, val warm: Long = 300) : Reel {
        var first = 0L; var dropped = false; var stopped = false
        override suspend fun start() { delay(warm); first = scope.currentTime - 40 }
        override suspend fun stop(): Long { stopped = true; return first }
        override fun drop() { dropped = true }
    }

    @Test fun theGimbalIsWhereTheShotNeedsItAtEveryCut() = runTest {
        for (p in PRESETS) for (i in p.shots.indices) {
            val m = p.motion(i)
            val head = Fake(this); val reel = FakeReel(this)
            val runs = launch { head.run() }
            val cut = Director(head) { currentTime }.shoot(m, reel, 3, 0) {}
            assertEquals((m.clip * 1000).toLong().toFloat(), (cut.to - cut.from).toFloat(), 1f)
            assertTrue(cut.from > 500)
            for ((ms, t) in listOf(cut.from to 0f, cut.to to m.clip)) {
                val real = head.seen.first { it.first >= reel.first + ms }.second
                assertEquals("${p.id} $i", m.place(t).yaw, real.yaw, 2f)
                assertEquals("${p.id} $i", m.place(t).pitch, real.pitch, 2f)
            }
            delay(50)
            // Back at what was framed.
            assertEquals("${p.id} $i", 0f, head.at.yaw, 2f)
            assertEquals("${p.id} $i", 0f, head.at.pitch, 2f)
            assertEquals(Way.NONE, head.speed)
            runs.cancel()
        }
    }

    @Test fun commandsLeaveEarlierForAGimbalThatIsLate() = runTest {
        val m = preset("out-there")!!.motion(0)
        val head = Fake(this); val reel = FakeReel(this)
        val runs = launch { head.run() }
        val cut = Director(head) { currentTime }.shoot(m, reel, 0, 200) {}
        val real = head.seen.first { it.first >= reel.first + cut.to - 200 }.second
        assertEquals(m.place(m.clip).yaw, real.yaw, 2f)
        runs.cancel()
    }

    @Test fun withoutAGimbalItOnlyRecords() = runTest {
        val head = Fake(this, GimbalState())
        val cut = Director(head) { currentTime }.shoot(preset("reveal")!!.motion(0), FakeReel(this), 0, 0) {}
        assertFalse(cut.moved)
        assertEquals(Way.NONE, head.at)
    }

    @Test fun aStopEndsEverything() = runTest {
        val head = Fake(this); val reel = FakeReel(this)
        val runs = launch { head.run() }
        val stages = ArrayList<Stage>()
        val job = launch { Director(head) { currentTime }.shoot(preset("out-there")!!.motion(1), reel, 0, 0) { stages += it } }
        while (stages.none { it is Stage.Rolling && it.at > 1f }) delay(20)
        job.cancelAndJoin()
        assertTrue(reel.dropped && !reel.stopped)
        assertEquals(Way.NONE, head.speed)
        assertEquals(Stage.Ready, stages.last())
        delay(50)
        assertEquals(0f, head.at.yaw, 3f)
        runs.cancel()
    }

    @Test fun aGimbalThatDropsOutSpoilsTheShot() = runTest {
        val head = Fake(this); val reel = FakeReel(this)
        launch { delay(2_500); head.now = GimbalState(Link.CONNECTING) }
        try { Director(head) { currentTime }.shoot(preset("out-there")!!.motion(1), reel, 0, 0) {}; fail() } catch (e: Trouble) { assertTrue("connection" in e.message!!) }
        assertTrue(reel.dropped)
    }

    @Test fun itDoesNotRunIntoTheEndStop() = runTest {
        val m = preset("out-there")!!.motion(1)
        val d = Director(Fake(this, GimbalState(Link.READY, pan = 120f))) { currentTime }
        assertNotNull(d.blocked(m))
        assertNull(Director(Fake(this)) { currentTime }.blocked(m))
    }
}

class OwnPresetsTest {
    @get:Rule val folder = TemporaryFolder()

    /** Whatever is chosen in the app, the gimbal must be able to do. */
    @Test fun everyChoiceIsSafeForTheGimbal() {
        val exits = listOf(null) + Whip.entries
        for (bpm in listOf(72, 128)) for (beats in listOf(4, 8)) for (h in Heading.entries) for (far in listOf(false, true)) for (into in exits) for (out in exits) for (frame in Frame.entries) for (pace in listOf(1f, 4f)) {
            val p = Preset("own-x", "", "", bpm, Mood.CALM, Look.WARM, 0f, listOf(Shot("", "", 4, exit = into), Shot("", "", beats, exit = out, frame = frame, pace = pace).heading(h, far), Shot("", "", 4))).tidy()
            assertTrue("$bpm $beats $h $far $into $out $frame $pace", p.motion(1).safe)
            assertEquals("$h, $into, $out", h, p.shots[1].heading)
        }
    }

    @Test fun aWideTurnOfAPresetIsTamedWhenItGetsAWhip() {
        val p = preset("reveal")!!.let { it.copy(shots = it.shots.map { s -> s.copy(exit = Whip.UP) }) }.tidy()
        for (i in p.shots.indices) assertTrue("$i", p.motion(i).safe)
        assertNull(p.shots.last().exit)
        // What fits stays as it was.
        assertEquals(PRESETS, PRESETS.map { it.tidy() })
    }

    @Test fun theyComeBackAndAFilmKeepsItsOwn() {
        val file = File(folder.root, "presets.json")
        val mine = OwnPresets(file)
        val p = mine.copyOf(preset("cheers")!!)
        assertTrue(p.own)
        mine.save(p.copy(title = " ", bpm = 72))
        assertEquals(listOf("My preset" to 72), OwnPresets(file).state.value.map { it.title to it.bpm })
        assertEquals(p.shots, OwnPresets(file).state.value.single().shots)

        val films = Films(File(folder.root, "films"))
        films.add(Film("a", p.id, "", own = p))
        mine.delete(p.id)
        assertTrue(OwnPresets(file).state.value.isEmpty())
        val again = Films(File(folder.root, "films")).find("a")!!
        assertEquals(p, again.plan)
        assertEquals(p.seconds, again.plan.seconds)
    }
}
