package com.l0gic0l.maverick.film

import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.serialization.Serializable

/** A way for the picture to rush out of one shot and into the next. [x] is right, [y] is up, both as the lens in use sees it. */
@Serializable
enum class Whip(val x: Int, val y: Int, val label: String) { RIGHT(1, 0, "right"), LEFT(-1, 0, "left"), UP(0, 1, "up"), DOWN(0, -1, "down") }

/** Which moment of the shot the person frames. The gimbal works out where it has to begin for that. */
enum class Frame(val label: String) { START("Frame how it begins"), MIDDLE("Frame the middle"), END("Frame how it ends") }

/** Degrees, or degrees per second. Right and up are positive. */
data class Way(val yaw: Float, val pitch: Float) {
    operator fun plus(o: Way) = Way(yaw + o.yaw, pitch + o.pitch)
    operator fun minus(o: Way) = Way(yaw - o.yaw, pitch - o.pitch)
    operator fun unaryMinus() = Way(-yaw, -pitch)
    operator fun times(f: Float) = Way(yaw * f, pitch * f)
    companion object { val NONE = Way(0f, 0f) }
}

/**
 * How the gimbal turns during one shot. Zero is where the clip will be cut in, and [clip] seconds later it is cut out.
 *
 * The transitions need no tricks in the edit: a shot leaves while the gimbal is at full speed, and the next one comes in at the same
 * speed in the same direction. So the turn begins [LEAD] before the cut and dies out as long after the last one. Between the cuts the
 * gimbal glides by [glide] at an even pace, already moving at the first picture and still moving at the last.
 */
class Motion(val clip: Float, val glide: Way, val enter: Whip?, val exit: Whip?, val frame: Frame) {
    /** How long a whip takes up inside the clip. Short shots have shorter ones, so that there is something to see between them. */
    val whip = minOf(WHIP, clip / 3)
    val from = -LEAD
    val to = clip + LEAD
    private val calmFrom = if (enter != null) whip else 0f
    private val calmTo = if (exit != null) clip - whip else clip

    /** The moment that the person frames. */
    val framed = when (frame) { Frame.START -> calmFrom; Frame.MIDDLE -> (calmFrom + calmTo) / 2; Frame.END -> calmTo }

    private val places = Array(((to - from) * STEPS).roundToInt() + 1) { Way.NONE }.also { p ->
        for (i in 1 until p.size) p[i] = p[i - 1] + rate(from + (i - 0.5f) / STEPS) * (1f / STEPS)
        val home = p[index(framed, p.size)]
        for (i in p.indices) p[i] = p[i] - home
    }

    /** How fast the gimbal turns at [t]. */
    fun rate(t: Float): Way {
        if (t <= from || t >= to) return Way.NONE
        val even = if (t < 0) rise(1 + t / LEAD) else if (t > clip) rise(1 - (t - clip) / LEAD) else 1f
        var way = glide * (even / clip)
        if (enter != null) { val p = PEAK * if (t < 0) rise(1 + t / LEAD) else rise(1 - t / whip); way += Way(enter.x * p, enter.y * p) }
        if (exit != null) { val p = PEAK * if (t > clip) rise(1 - (t - clip) / LEAD) else rise(1 - (clip - t) / whip); way += Way(exit.x * p, exit.y * p) }
        return way
    }

    /** Where the gimbal is at [t], counted from what was framed. */
    fun place(t: Float): Way = places[index(t, places.size)]

    /** How far it goes to each side of what was framed. */
    val left = places.minOf { it.yaw }
    val right = places.maxOf { it.yaw }
    val low = places.minOf { it.pitch }
    val high = places.maxOf { it.pitch }

    val still get() = abs(right - left) < 0.5f && abs(high - low) < 0.5f

    private fun index(t: Float, size: Int) = ((t - from) * STEPS).roundToInt().coerceIn(0, size - 1)

    companion object {
        /** Seconds in which the gimbal gets up to speed before the first cut, and comes to rest after the last. */
        const val LEAD = 0.6f
        const val WHIP = 0.45f
        /** Degrees per second at a cut. DJI gives 120 as the most the gimbal can do. */
        const val PEAK = 100f
        private const val STEPS = 200

        /** From 0 to 1 without a jerk at either end. */
        private fun rise(x: Float): Float { val v = x.coerceIn(0f, 1f); return v * v * (3 - 2 * v) }
    }
}
