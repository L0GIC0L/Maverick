package com.l0gic0l.maverick.gimbal

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper
import com.l0gic0l.maverick.film.Way
import kotlin.math.abs
import kotlin.math.sqrt
import kotlinx.coroutines.delay

/** How fast the phone turned at a moment, in seconds and degrees per second. */
data class Swing(val at: Double, val speed: Way)

/** What a check found: how far the phone turned when told to, and how long it took to get going. */
data class Report(val asked: Float, val pan: Float, val tilt: Float, val delay: Int?) {
    val moves get() = abs(pan) > asked / 4 && abs(tilt) > asked / 4
    /** It went the wrong way. */
    val panBackwards get() = pan < 0
    val tiltBackwards get() = tilt < 0
}

/**
 * Measures what the gimbal really does. The phone sits on it, so the phone's own gyroscope feels every turn, which tells whether a
 * command arrives, in which direction it goes, and how late.
 */
class Checker(context: Context) {
    private val sensors = context.getSystemService(SensorManager::class.java)
    private val gyro: Sensor? = sensors?.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
    private val weight: Sensor? = sensors?.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: sensors?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    val works get() = gyro != null && weight != null

    /** Turns right and back, then up and back. [move] takes speeds that no setting has bent yet, for the lens on the back. */
    suspend fun run(move: (Way) -> Unit): Report {
        val felt = ArrayList<Swing>()
        val up = FloatArray(3)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) { if (e.sensor === gyro) swing(e.values, up)?.let { felt += Swing(e.timestamp / 1e9, it) } else e.values.copyInto(up, 0, 0, 3) }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        val main = Handler(Looper.getMainLooper())
        sensors?.registerListener(listener, weight, SensorManager.SENSOR_DELAY_GAME, main)
        sensors?.registerListener(listener, gyro, 5_000, main)
        try {
            delay(700)
            suspend fun go(w: Way): Pair<Way, Int?> {
                felt.clear()
                // The clock of the sensors is the one that also counts while the phone sleeps.
                val from = android.os.SystemClock.elapsedRealtimeNanos() / 1e9
                move(w); delay(TIME); move(Way.NONE); delay(700)
                val sum = turned(felt)
                val half = SPEED / 2
                val first = felt.firstOrNull { abs(if (w.yaw != 0f) it.speed.yaw else it.speed.pitch) > half }
                val late = first?.let { ((it.at - from) * 1000).toInt() }?.takeIf { it in 0..900 }
                move(w * -1f); delay(TIME); move(Way.NONE); delay(700)
                return sum to late
            }
            val (pan, a) = go(Way(SPEED, 0f))
            val (tilt, b) = go(Way(0f, SPEED))
            return Report(SPEED * TIME / 1000, pan.yaw, tilt.pitch, listOfNotNull(a, b).takeIf { it.isNotEmpty() }?.average()?.toInt())
        } finally { sensors?.unregisterListener(listener); move(Way.NONE) }
    }

    companion object {
        const val SPEED = 20f
        const val TIME = 1_000L

        /**
         * What the lens on the back sees when the phone turns by [gyro], in radians per second round its axes, while [up] points
         * away from the ground. Null as long as that is unknown, or the lens looks straight up or down.
         */
        fun swing(gyro: FloatArray, up: FloatArray): Way? {
            val g = sqrt(up[0] * up[0] + up[1] * up[1] + up[2] * up[2])
            if (g < 1) return null
            val ux = up[0] / g; val uy = up[1] / g
            // The lens looks along minus z. Forward times up is right.
            val side = sqrt(ux * ux + uy * uy)
            if (side < 0.2f) return null
            val rx = uy / side; val ry = -ux / side
            val deg = 57.29578f
            // Turns count anticlockwise, and from above that is to the left.
            return Way(-(gyro[0] * ux + gyro[1] * uy + gyro[2] * up[2] / g) * deg, (gyro[0] * rx + gyro[1] * ry) * deg)
        }

        fun turned(felt: List<Swing>): Way = felt.zipWithNext().fold(Way.NONE) { sum, (a, b) -> sum + (a.speed + b.speed) * ((b.at - a.at) / 2).toFloat() }
    }
}
