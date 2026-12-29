package com.l0gic0l.maverick.film

import java.io.DataOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

/**
 * The music of a film, made by the app itself, so that it belongs to nobody else and ends exactly with the last picture.
 * Four chords go round, with a bass, a tune of plucked notes and, depending on the mood, drums.
 */
object Tune {
    const val RATE = 44_100
    private const val TAU = 2 * PI

    /** What a mood is made of. [root] is a MIDI note, [chords] are steps of the scale, and [drums] is how loud they are. */
    private class Style(val root: Int, val minor: Boolean, val chords: IntArray, val drums: Float, val everyBeat: Boolean, val plucks: Int, val pad: Float)
    private fun style(m: Mood) = when (m) {
        Mood.BRIGHT -> Style(48, false, intArrayOf(0, 4, 5, 3), 0.75f, false, 2, 0.5f)
        Mood.DRIVING -> Style(45, true, intArrayOf(0, 5, 2, 6), 1f, true, 4, 0.4f)
        Mood.CALM -> Style(53, false, intArrayOf(0, 3, 5, 3), 0f, false, 1, 0.8f)
        Mood.WIDE -> Style(50, true, intArrayOf(0, 5, 3, 4), 0.35f, false, 1, 1f)
    }
    private val MAJOR = intArrayOf(0, 2, 4, 5, 7, 9, 11)
    private val MINOR = intArrayOf(0, 2, 3, 5, 7, 8, 10)

    // Inline, as each of the million samples of a film would otherwise be an object of its own.
    private inline fun FloatArray.add(from: Double, seconds: Double, side: Double, sound: (Double) -> Double) {
        val a = from.toInt()
        for (i in 0 until minOf((seconds * RATE).toInt(), size / 2 - a)) {
            val v = sound(i / RATE.toDouble())
            this[2 * (a + i)] += (v * (1 - side)).toFloat()
            this[2 * (a + i) + 1] += (v * (1 + side)).toFloat()
        }
    }

    /** [beats] beats at [bpm], left and right in turn, between -1 and 1. */
    fun make(mood: Mood, bpm: Int, beats: Int, seed: Int = 7): FloatArray {
        val s = style(mood)
        val scale = if (s.minor) MINOR else MAJOR
        val beat = RATE * 60.0 / bpm
        val n = (beat * beats).toInt()
        val out = FloatArray(n * 2)
        val luck = Random(seed)
        fun hz(step: Int, octave: Int = 0) = 440 * 2.0.pow((s.root + scale[Math.floorMod(step, 7)] + 12 * (Math.floorDiv(step, 7) + octave) - 69) / 12.0)
        val span = beat / RATE
        for (bar in 0..(beats - 1) / 4) {
            val chord = s.chords[bar % 4]
            val start = bar * 4 * beat
            // Swells in and out over its bar, and a little into the next.
            for ((k, tone) in intArrayOf(0, 2, 4).withIndex()) for (off in doubleArrayOf(0.997, 1.003)) {
                val f = hz(chord + tone, 1) * off
                val long = span * 4.6
                out.add(start, long, (off - 1) * 130 * (if (k == 1) -1 else 1)) { t -> 0.035 * s.pad * minOf(1.0, t / 0.5, (long - t) / 0.8) * (sin(TAU * f * t) + 0.35 * sin(TAU * 2 * f * t) + 0.12 * sin(TAU * 3 * f * t)) }
            }
            val low = hz(chord, -1).let { if (it < 50) it * 2 else it }
            for (q in if (s.everyBeat) doubleArrayOf(0.5, 1.5, 2.5, 3.5) else doubleArrayOf(0.0, 2.5)) out.add(start + q * beat, span * 1.2, 0.0) { t -> 0.17 * minOf(1.0, t / 0.008) * exp(-t * 3.2) * (sin(TAU * low * t) + 0.4 * sin(TAU * 2 * low * t)) }
            // The tune: notes of the chord mostly, never the same one twice in a row.
            var last = -1
            for (i in 0 until 4 * s.plucks) {
                if (i % (2 * s.plucks) != 0 && luck.nextFloat() < 0.3f) continue
                var tone = intArrayOf(0, 2, 4, 7, 9)[luck.nextInt(5)]
                if (tone == last) tone += 2
                last = tone
                val f = hz(chord + tone, 2)
                val side = (luck.nextDouble() - 0.5) * 0.7
                for (echo in 0..2) out.add(start + i * beat / s.plucks + echo * beat * 0.75, 1.1, if (echo % 2 == 0) side else -side) { t -> 0.075 * 0.4.pow(echo) * minOf(1.0, t / 0.004) * exp(-t * 5.5) * (sin(TAU * f * t) + 0.5 * exp(-t * 9) * sin(TAU * 2 * f * t) + 0.25 * exp(-t * 14) * sin(TAU * 4 * f * t)) }
            }
            if (s.drums > 0) for (q in 0 until 4) {
                val at = start + q * beat
                if (s.everyBeat || q % 2 == 0) out.add(at, 0.35, 0.0) { t -> 0.42 * s.drums * exp(-t * 11) * sin(TAU * (46 * t + 4.2 * (1 - exp(-t * 28)))) }
                if (q % 2 == 1 && s.drums > 0.5f) { val hiss = Random(bar * 4 + q); out.add(at, 0.2, 0.0) { t -> s.drums * exp(-t * 24) * (0.13 * (hiss.nextDouble() * 2 - 1) + 0.09 * sin(TAU * 185 * t)) } }
                for (h in 0..1) { val hiss = Random(bar * 8 + q * 2 + h); var before = 0.0; out.add(at + h * beat / 2, 0.06, 0.25) { t -> val w = hiss.nextDouble() * 2 - 1; val v = w - before; before = w; 0.035 * s.drums * (if (h == 1) 1.0 else 0.6) * exp(-t * 60) * v } }
            }
        }
        // Rounds off peaks, then dies away with the last beat and a half.
        val fade = (beat * 1.5).toInt().coerceIn(1, n)
        for (i in 0 until n) {
            val end = minOf(1f, (n - i).toFloat() / fade) * minOf(1f, i / 200f)
            out[2 * i] = tanh(out[2 * i] * 1.4f) * 0.85f * end
            out[2 * i + 1] = tanh(out[2 * i + 1] * 1.4f) * 0.85f * end
        }
        return out
    }

    fun peak(sound: FloatArray): Float = sound.maxOf { abs(it) }

    /** Writes [sound], which is left and right in turn, as a WAV file. */
    fun write(sound: FloatArray, to: File, loud: Float = 1f) {
        val bytes = sound.size * 2
        val b = ByteBuffer.allocate(44 + bytes).order(ByteOrder.LITTLE_ENDIAN)
        b.put("RIFF".toByteArray()).putInt(36 + bytes).put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(2).putInt(RATE).putInt(RATE * 4).putShort(4).putShort(16).put("data".toByteArray()).putInt(bytes)
        for (v in sound) b.putShort((v * loud * 32_767).toInt().coerceIn(-32_768, 32_767).toShort())
        to.parentFile?.mkdirs()
        DataOutputStream(to.outputStream()).use { it.write(b.array()) }
    }
}
