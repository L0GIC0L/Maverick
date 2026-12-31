package com.l0gic0l.maverick.film

import com.l0gic0l.maverick.data.AppJson
import com.l0gic0l.maverick.data.Journal
import com.l0gic0l.maverick.data.replaceText
import java.io.File
import java.util.UUID
import kotlin.math.abs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.builtins.ListSerializer

private const val OWN = "own-"

/** Whether somebody put this together, and it did not come with the app. */
val Preset.own: Boolean get() = id.startsWith(OWN)

/** Where the picture goes during a shot. */
enum class Heading(val label: String, val x: Int, val y: Int) { STILL("Still", 0, 0), RIGHT("Right", 1, 0), LEFT("Left", -1, 0), UP("Up", 0, 1), DOWN("Down", 0, -1) }

val Shot.heading: Heading get() = when {
    abs(yaw) < 1 && abs(pitch) < 1 -> Heading.STILL
    abs(yaw) >= abs(pitch) -> if (yaw > 0) Heading.RIGHT else Heading.LEFT
    else -> if (pitch > 0) Heading.UP else Heading.DOWN
}
/** Whether the turn is wide enough to uncover something that was not in the picture before. */
val Shot.far: Boolean get() = maxOf(abs(yaw), abs(pitch)) > 22

fun Shot.heading(to: Heading, far: Boolean): Shot { val d = if (far) 32f else if (to.x != 0) 12f else 8f; return copy(yaw = to.x * d, pitch = to.y * d) }

/** Whether the gimbal can do this without coming near its end stops or the most its motors are allowed. */
val Motion.safe: Boolean get() {
    if (right >= 125 || left <= -125 || high >= 90 || low <= -90) return false
    var t = from
    while (t < to) { val r = rate(t); if (abs(r.yaw) > 120 || abs(r.pitch) > 120) return false; t += 0.02f }
    return true
}

/** The preset as it can be filmed: nothing without a name, no way out of the last shot, and turns only as wide as the gimbal can go. */
fun Preset.tidy(): Preset {
    var p = copy(title = title.trim().ifEmpty { "My preset" }, shots = shots.mapIndexed { i, s -> s.copy(title = s.title.trim().ifEmpty { "Shot ${i + 1}" }, hint = s.hint.trim(), exit = s.exit.takeIf { i < shots.lastIndex }) })
    for (i in p.shots.indices) {
        var tries = 0
        while (!p.motion(i).safe && tries++ < 20) p = p.copy(shots = p.shots.mapIndexed { k, s -> if (k == i) s.copy(yaw = s.yaw * 0.85f, pitch = s.pitch * 0.85f) else s })
    }
    return p
}

/** The presets that somebody put together, all in one [file]. */
class OwnPresets(private val file: File) {
    private val all = MutableStateFlow(read())
    val state: StateFlow<List<Preset>> = all.asStateFlow()

    private fun read(): List<Preset> = if (!file.exists()) emptyList() else runCatching { AppJson.decodeFromString(LIST, file.readText()) }
        .onFailure { Journal.note("Presets", "Not read: $it") }.getOrDefault(emptyList()).filter { it.own && it.shots.isNotEmpty() }.map { it.tidy() }

    fun copyOf(p: Preset): Preset = p.copy(id = newId(), title = "My ${p.title}").also(::save)

    /** Something to begin with. */
    fun blank(): Preset = Preset(newId(), "My preset", "", 112, Mood.BRIGHT, Look.NATURAL, 45f + 70f * (all.value.size % 5), listOf(
        Shot("The beginning", "Where it is, from further away", 6, yaw = 12f, exit = Whip.RIGHT),
        Shot("Up close", "Something small", 4, yaw = 12f, exit = Whip.RIGHT),
        Shot("The end", "What you want to be remembered", 8, yaw = 12f, frame = Frame.END),
    )).also(::save)

    fun save(p: Preset) { val t = p.tidy(); all.value = if (all.value.any { it.id == t.id }) all.value.map { if (it.id == t.id) t else it } else listOf(t) + all.value; write() }
    fun delete(id: String) { all.value = all.value.filter { it.id != id }; write() }

    private fun newId() = OWN + UUID.randomUUID().toString().take(8)
    private fun write() { runCatching { file.replaceText(AppJson.encodeToString(LIST, all.value)) }.onFailure { Journal.note("Presets", "Not saved: $it") } }

    private companion object { val LIST = ListSerializer(Preset.serializer()) }
}
