package com.l0gic0l.maverick.gimbal

import com.l0gic0l.maverick.film.Way
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GimbalTest {
    @Test fun namesOfGimbals() {
        for (n in listOf("OM3-A1B2C3", "Osmo Mobile 3", "OM 4", "Osmo_Mobile3")) assertTrue(n, Gimbal.isGimbal(n))
        for (n in listOf("OsmoPocket3-1234", "Osmo Action 4", "JBL Flip", "Galaxy Buds")) assertFalse(n, Gimbal.isGimbal(n))
    }

    /** The gimbal counts up as the screen leaning back, with which the lens on the back looks down. */
    @Test fun upIsUpForBothLenses() {
        assertEquals(Way(10f, -5f), Gimbal.bend(Way(10f, 5f), front = false, flipPan = false, flipTilt = false))
        assertEquals(Way(10f, 5f), Gimbal.bend(Way(10f, 5f), front = true, flipPan = false, flipTilt = false))
        assertEquals(Way(-10f, 5f), Gimbal.bend(Way(10f, 5f), front = false, flipPan = true, flipTilt = true))
    }

    private val turn = (30 * PI / 180).toFloat()
    @Test fun theGyroscopeTellsPanFromTilt() {
        // Upright: y points up. Seen from above, turning right is clockwise, which is less than nothing round y.
        val upright = floatArrayOf(0f, 9.8f, 0f)
        Checker.swing(floatArrayOf(0f, -turn, 0f), upright)!!.let { assertEquals(30f, it.yaw, 0.1f); assertEquals(0f, it.pitch, 0.1f) }
        // The top edge comes towards the person: the lens on the back looks up.
        Checker.swing(floatArrayOf(turn, 0f, 0f), upright)!!.let { assertEquals(0f, it.yaw, 0.1f); assertEquals(30f, it.pitch, 0.1f) }
        // On its side: x points up.
        val lying = floatArrayOf(9.8f, 0f, 0f)
        Checker.swing(floatArrayOf(-turn, 0f, 0f), lying)!!.let { assertEquals(30f, it.yaw, 0.1f); assertEquals(0f, it.pitch, 0.1f) }
        Checker.swing(floatArrayOf(0f, -turn, 0f), lying)!!.let { assertEquals(0f, it.yaw, 0.1f); assertEquals(30f, it.pitch, 0.1f) }
        // Leaning by 20 degrees, a turn round the true vertical is still all pan.
        val a = (20 * PI / 180).toFloat()
        Checker.swing(floatArrayOf(0f, -turn * cos(a), -turn * sin(a)), floatArrayOf(0f, 9.8f * cos(a), 9.8f * sin(a)))!!.let { assertEquals(30f, it.yaw, 0.1f); assertEquals(0f, it.pitch, 0.1f) }
        assertNull(Checker.swing(floatArrayOf(1f, 1f, 1f), floatArrayOf(0f, 0f, 0f)))
        assertNull(Checker.swing(floatArrayOf(1f, 1f, 1f), floatArrayOf(0f, 0f, 9.8f)))
    }

    @Test fun turnsAddUp() {
        val felt = (0..200).map { Swing(it * 0.005, Way(20f, -10f)) }
        Checker.turned(felt).let { assertEquals(20f, it.yaw, 0.1f); assertEquals(-10f, it.pitch, 0.1f) }
    }
}
