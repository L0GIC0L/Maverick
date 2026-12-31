package com.l0gic0l.maverick.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.l0gic0l.maverick.MaverickApp
import com.l0gic0l.maverick.data.Journal
import com.l0gic0l.maverick.data.UiPrefs
import com.l0gic0l.maverick.film.*
import com.l0gic0l.maverick.gimbal.Checker
import com.l0gic0l.maverick.gimbal.GimbalState
import com.l0gic0l.maverick.gimbal.Report
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What all pages share. */
class AppModel(application: Application) : AndroidViewModel(application) {
    val app = application as MaverickApp
    val prefs: StateFlow<UiPrefs> = app.prefs.state
    val films: StateFlow<List<Film>> = app.films.state
    val own: StateFlow<List<Preset>> = app.presets.state
    val gimbal: StateFlow<GimbalState> = app.gimbal.state

    private val telling = MutableSharedFlow<String>(extraBufferCapacity = 8)
    /** Short messages for the foot of the screen. */
    val told: SharedFlow<String> = telling.asSharedFlow()
    fun tell(words: String) { telling.tryEmit(words) }

    fun change(f: UiPrefs.() -> UiPrefs) = app.prefs.change(f)

    // Films

    fun begin(preset: Preset, title: String, format: Format): Film {
        change { copy(format = format) }
        return Film(UUID.randomUUID().toString().take(8), preset.id, title.trim(), format, prefs.value.sound, made = System.currentTimeMillis(), own = preset.takeIf { it.own }).also(app.films::add)
    }

    // Shooting

    val camera by lazy { Camera(app) }
    private val going = MutableStateFlow<Stage>(Stage.Ready)
    val stage: StateFlow<Stage> = going.asStateFlow()
    private var shooting: Job? = null

    /** Shoots shot [i] of a film. What comes out is not in the film before somebody keeps it. */
    fun shoot(film: Film, i: Int, onTake: (Take) -> Unit) {
        if (shooting?.isActive == true) return
        val name = "shot-$i-${System.currentTimeMillis()}.mp4"
        val file = app.films.file(film, name)
        shooting = viewModelScope.launch {
            try {
                val p = prefs.value
                val cut = Director(app.gimbal, SystemClock::elapsedRealtime).shoot(film.plan.motion(i), camera.reel(file, film.sound != Sound.MUSIC), p.countdown, p.late) { going.value = it }
                Journal.note("Shoot", "${film.preset} $i, ${cut.from} to ${cut.to} ms, gimbal ${cut.moved}")
                onTake(Take(name, cut.from, cut.to, cut.moved))
            } catch (e: Trouble) { tell(e.message.orEmpty()) }
        }
    }
    fun stopShooting() { shooting?.cancel() }

    fun keep(film: Film, i: Int, take: Take) { app.films.change(film.id) { copy(takes = takes + (i to take)) } }
    fun throwAway(film: Film, take: Take) { app.films.file(film, take.file).delete() }

    private val copying = MutableStateFlow<Pair<String, Int>?>(null)
    /** The film and the shot that a clip is being copied for. */
    val bringing: StateFlow<Pair<String, Int>?> = copying.asStateFlow()

    /** Takes a clip from elsewhere on the phone for shot [i]. */
    fun bring(film: Film, i: Int, uri: Uri, onDone: () -> Unit = {}) {
        if (copying.value != null) return
        copying.value = film.id to i
        app.scope.launch {
            try {
                keep(film, i, app.studio.bring(uri, app.films.file(film, "clip-$i-${System.currentTimeMillis()}.mp4"), film.need(i)))
                // The film may have been deleted while its clip was copied.
                if (app.films.find(film.id) != null) onDone() else app.films.delete(film.id)
            }
            catch (e: Trouble) { tell(e.message.orEmpty()) } finally { copying.value = null }
        }
    }
    fun remove(film: Film, i: Int) { app.films.change(film.id) { copy(takes = takes - i) } }

    // Making

    /** How far each film is that is being put together. */
    private val busy = MutableStateFlow<Map<String, Float>>(emptyMap())
    val making: StateFlow<Map<String, Float>> = busy.asStateFlow()
    private val makers = HashMap<String, Job>()

    /** Puts a film together. It goes on while the person looks at other pages. */
    fun make(film: Film) {
        if (makers[film.id]?.isActive == true) return
        busy.update { it + (film.id to 0f) }
        makers[film.id] = app.scope.launch {
            val name = "film-${System.currentTimeMillis()}.mp4"
            try {
                app.studio.make(film, { app.films.file(film, it) }, app.films.file(film, name)) { part -> busy.update { it + (film.id to part) } }
                app.films.change(film.id, keeps = true) { copy(done = name) }
                if (prefs.value.export && Build.VERSION.SDK_INT >= 29) { app.studio.publish(app.films.file(film, name), film.shownTitle); tell("Saved to Movies/Maverick") }
            } catch (e: CancellationException) { app.films.file(film, name).delete(); throw e } catch (e: Trouble) { tell(e.message.orEmpty()) } finally { busy.update { it - film.id } }
        }
    }
    fun stopMaking(film: Film) { makers.remove(film.id)?.cancel() }
    fun delete(film: Film) { stopMaking(film); app.films.delete(film.id) }

    fun publish(film: Film) = viewModelScope.launch { try { film.done?.let { app.studio.publish(app.films.file(film, it), film.shownTitle); tell("Saved to Movies/Maverick") } } catch (e: Trouble) { tell(e.message.orEmpty()) } }
    fun share(film: Film) { film.done?.let { hand(app.films.file(film, it), "${film.shownTitle}.mp4", "video/mp4") } }
    fun shareLog() { viewModelScope.launch { val f = File(app.cacheDir, "log.txt"); withContext(Dispatchers.IO) { f.writeText(Journal.text()) }; hand(f, "Maverick log.txt", "text/plain") } }

    private fun hand(file: File, name: String, type: String) {
        viewModelScope.launch {
            try {
                val copy = withContext(Dispatchers.IO) { val dir = File(app.cacheDir, "shared").apply { deleteRecursively(); mkdirs() }; file.copyTo(File(dir, name.replace(Regex("[/\\\\:*?\"<>|]"), " ")), true) }
                val uri = FileProvider.getUriForFile(app, "${app.packageName}.files", copy)
                app.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType(type).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (e: Exception) { if (e is CancellationException) throw e; Journal.note("App", "Sharing failed: $e"); tell("Sharing did not work") }
        }
    }

    // The gimbal

    private val report = MutableStateFlow<Report?>(null)
    val checked: StateFlow<Report?> = report.asStateFlow()
    private val measuring = MutableStateFlow(false)
    val checking: StateFlow<Boolean> = measuring.asStateFlow()

    /** Has the gimbal turn a little, measures what it does, and sets the directions and the delay by that. */
    fun check() {
        val checker = Checker(app)
        if (!checker.works) return tell("This phone has no gyroscope to measure with")
        if (measuring.value || !gimbal.value.ready) return
        measuring.value = true
        report.value = null
        viewModelScope.launch {
            val front = app.gimbal.front
            // As it comes, so that what is measured does not depend on what was set before.
            val old = prefs.value
            try {
                app.gimbal.front = false
                change { copy(flipPan = false, flipTilt = false) }
                val r = checker.run(app.gimbal::move)
                Journal.note("Check", "asked ${r.asked}, pan ${r.pan}, tilt ${r.tilt}, delay ${r.delay} ms")
                report.value = r
                if (r.moves) change { copy(flipPan = r.panBackwards, flipTilt = r.tiltBackwards, late = r.delay ?: late, checked = true) } else change { copy(flipPan = old.flipPan, flipTilt = old.flipTilt, checked = false) }
            } catch (e: CancellationException) { change { copy(flipPan = old.flipPan, flipTilt = old.flipTilt) }; throw e } finally { app.gimbal.front = front; measuring.value = false }
        }
    }
}

/** What a film is called where it has no title of its own. */
val Film.shownTitle: String get() = title.ifBlank { plan.title }
