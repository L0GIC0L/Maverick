package com.l0gic0l.maverick.gimbal

import com.l0gic0l.maverick.film.Way

enum class Link { OFF, SEARCHING, CONNECTING, READY }

/** What is known of the gimbal. [pan] is in degrees from the middle of the handle, to the right. */
data class GimbalState(
    val link: Link = Link.OFF, val name: String? = null, val pan: Float? = null, val tilt: Float? = null, val landscape: Boolean? = null,
    val battery: Int? = null,
    /** The motors are off, and every command is ignored until somebody presses M on the handle. */
    val asleep: Boolean = false,
    val trouble: String? = null,
) {
    val ready get() = link == Link.READY && !asleep
}

/** Something that turns the phone. Right and up are positive, as the lens in use sees them. */
interface Head {
    val now: GimbalState
    /** Turns this fast, in degrees per second, until told otherwise. */
    fun move(speed: Way)
    /** Turns by this much within [seconds]. */
    fun turn(by: Way, seconds: Float)
    /** While this is set, it is called just before each command leaves, about 40 times a second. */
    fun pace(each: (() -> Unit)?)
}
