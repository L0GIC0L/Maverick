package com.l0gic0l.maverick.film

import com.l0gic0l.maverick.gimbal.Head
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** The camera, as far as a shot needs it. */
interface Reel {
    /** Starts to record, and returns once pictures arrive. */
    suspend fun start()
    /** Ends the recording. Returns when its first picture was taken, on the clock of the [Director], in ms. */
    suspend fun stop(): Long
    /** Ends it and throws it away. */
    fun drop()
}

/** Something that spoils a shot, in words for the person. */
class Trouble(message: String, cause: Throwable? = null) : Exception(message, cause)

/** What is going on while a shot is taken. */
sealed interface Stage {
    data object Ready : Stage
    data class Count(val left: Int) : Stage
    /** The gimbal goes to where the shot begins. */
    data object Placing : Stage
    /** Recording. [at] is the time of the shot in seconds, below 0 before the cut. */
    data class Rolling(val at: Float) : Stage
    data object Finishing : Stage
}

/** Takes one shot: counts down, brings the gimbal to where it has to begin, records, and moves it in step with the clock. */
class Director(private val head: Head, private val clock: () -> Long) {
    /** The cut-in and cut-out points in the recording, in ms, and whether the gimbal turned. */
    data class Cut(val from: Long, val to: Long, val moved: Boolean)

    /** Why the gimbal cannot make this turn from where it is, or null if it can. */
    fun blocked(m: Motion): String? {
        val pan = head.now.pan ?: return null
        val most = maxOf(-(pan + m.left), pan + m.right)
        return if (head.now.ready && !m.still && most > REACH) "The gimbal would run into its end stop. Turn the handle towards what you film, then try again." else null
    }

    /**
     * @param late how long the gimbal takes to follow, in ms. Commands leave that much earlier.
     */
    suspend fun shoot(m: Motion, reel: Reel, countdown: Int, late: Int, on: (Stage) -> Unit): Cut {
        val gimbal = head.now.ready && !m.still
        if (gimbal) blocked(m)?.let { throw Trouble(it) }
        var rolling = false
        var out = Way.NONE
        try {
            for (left in countdown downTo 1) { on(Stage.Count(left)); delay(1_000) }
            val back = m.place(m.from)
            if (gimbal && maxOf(abs(back.yaw), abs(back.pitch)) > 0.5f) {
                on(Stage.Placing)
                val seconds = (maxOf(abs(back.yaw), abs(back.pitch)) / PLACING).coerceAtLeast(0.5f)
                head.turn(back, (seconds * 10).roundToInt() / 10f)
                out = back
                delay((seconds * 1000).toLong() + SETTLE)
            }
            on(Stage.Rolling(m.from - BEFORE))
            rolling = true
            reel.start()
            val zero = clock() + ((BEFORE - m.from) * 1000).roundToLong()
            fun at() = (clock() - zero) / 1000f
            if (gimbal) head.pace { head.move(m.rate(at() + late / 1000f)) }
            while (at() < m.to + AFTER) {
                delay(25)
                on(Stage.Rolling(at()))
                if (gimbal) { out = m.place(at()); if (!head.now.ready) throw Trouble(if (head.now.asleep) "The gimbal switched its motors off. Press M on the handle, then shoot this again." else "The gimbal lost its connection. Shoot this again.") }
            }
            on(Stage.Finishing)
            rolling = false
            val first = reel.stop()
            val from = (zero - first).coerceAtLeast(0)
            return Cut(from, from + (m.clip * 1000).roundToLong(), gimbal)
        } finally {
            if (rolling) reel.drop()
            withContext(NonCancellable) {
                head.pace(null)
                if (gimbal) {
                    head.move(Way.NONE)
                    // Back to what the person had framed, for another go.
                    val far = maxOf(abs(out.yaw), abs(out.pitch))
                    if (far > 0.5f && head.now.ready) { delay(150); head.turn(-out, ((far / PLACING).coerceAtLeast(0.5f) * 10).roundToInt() / 10f) }
                }
            }
            on(Stage.Ready)
        }
    }

    companion object {
        /** Seconds recorded before the gimbal starts and after it stops, so that a cut never lies at the very edge. */
        const val BEFORE = 0.4f
        const val AFTER = 0.3f
        /** Degrees per second on the way to where a shot begins. */
        const val PLACING = 45f
        const val SETTLE = 400L
        /** Degrees from the middle of the handle to which the gimbal may pan. DJI gives -162.5 to 170.3. */
        const val REACH = 155f
    }
}
