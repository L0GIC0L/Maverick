package com.l0gic0l.maverick.film

import com.l0gic0l.maverick.data.AppJson
import com.l0gic0l.maverick.data.Journal
import com.l0gic0l.maverick.data.replaceText
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable

/** The shape of a film. */
enum class Format(val label: String, val width: Int, val height: Int) { WIDE("Wide 16:9", 1920, 1080), TALL("Tall 9:16", 1080, 1920); val wide get() = this == WIDE }

/** What is heard. */
enum class Sound(val label: String) { MUSIC("Music"), BOTH("Both"), SCENE("Scene") }

/** One recorded shot: the piece of [file] from [from] to [to], in ms. [moved] says whether the gimbal did the turning. */
@Serializable
data class Take(val file: String, val from: Long, val to: Long, val moved: Boolean = false)

/** A film that somebody makes from a preset. [takes] has the shots so far by their number, and [done] the finished file. */
@Serializable
data class Film(val id: String, val preset: String, val title: String, val format: Format = Format.WIDE, val sound: Sound = Sound.MUSIC, val takes: Map<Int, Take> = emptyMap(), val made: Long = 0, val done: String? = null) {
    val plan: Preset get() = preset(preset) ?: PRESETS[0]
    val complete get() = plan.shots.indices.all { it in takes }
    /** The first shot that is still missing. */
    val next: Int? get() = plan.shots.indices.firstOrNull { it !in takes }
}

/** All films, each in a folder of its own in [root]. */
class Films(private val root: File) {
    private val all = MutableStateFlow(read())
    val state: StateFlow<List<Film>> = all.asStateFlow()

    private fun read(): List<Film> = root.listFiles().orEmpty()
        .mapNotNull { f -> runCatching { AppJson.decodeFromString(Film.serializer(), File(f, NAME).readText()) }.getOrNull()?.takeIf { it.id == f.name && preset(it.preset) != null } }
        // A take whose file is gone has to be shot again.
        .map { film -> film.copy(takes = film.takes.filterValues { File(folder(film.id), it.file).exists() }, done = film.done?.takeIf { File(folder(film.id), it).exists() }) }
        .sortedByDescending { it.made }

    fun folder(id: String) = File(root, id)
    fun file(film: Film, name: String) = File(folder(film.id), name)
    fun find(id: String): Film? = all.value.firstOrNull { it.id == id }

    fun add(film: Film) { folder(film.id).mkdirs(); all.update { listOf(film) + it }; save(film) }

    /** Changes a film. What was rendered before no longer shows what the film is now, unless [keeps]. */
    fun change(id: String, keeps: Boolean = false, f: Film.() -> Film): Film? {
        val old = find(id) ?: return null
        val new = old.f().let { if (keeps) it else it.copy(done = null) }
        if (new == old) return old
        all.update { list -> list.map { if (it.id == id) new else it } }
        save(new)
        // Whatever the film no longer needs.
        val used = new.takes.values.map { it.file } + listOfNotNull(new.done)
        for (name in old.takes.values.map { it.file } + listOfNotNull(old.done)) if (name !in used) file(new, name).delete()
        return new
    }

    fun delete(id: String) { all.update { list -> list.filter { it.id != id } }; folder(id).deleteRecursively() }

    private fun save(film: Film) { runCatching { File(folder(film.id), NAME).replaceText(AppJson.encodeToString(Film.serializer(), film)) }.onFailure { Journal.note("Films", "Not saved: $it") } }

    private companion object { const val NAME = "film.json" }
}
