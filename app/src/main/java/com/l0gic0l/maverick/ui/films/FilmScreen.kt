package com.l0gic0l.maverick.ui.films

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.l0gic0l.maverick.data.*
import kotlin.math.roundToLong
import com.l0gic0l.maverick.film.*
import com.l0gic0l.maverick.gimbal.*
import com.l0gic0l.maverick.ui.*
import com.l0gic0l.maverick.ui.adaptive.*
import com.l0gic0l.maverick.ui.components.*
import com.l0gic0l.maverick.ui.expressive.*
import com.l0gic0l.maverick.ui.motion.*
import com.l0gic0l.maverick.ui.theme.*
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts

/** One film: its shots, and what came of them. */
@Composable
fun FilmScreen(model: AppModel, id: String, onBack: () -> Unit, onShoot: (Film, Int) -> Unit) {
    val films by model.films.collectAsStateWithLifecycle()
    val making by model.making.collectAsStateWithLifecycle()
    val film = films.firstOrNull { it.id == id }
    LaunchedEffect(film == null) { if (film == null) onBack() }
    if (film == null) return
    val p = film.plan
    val part = making[id]
    val bringing by model.bringing.collectAsStateWithLifecycle()
    // The shot that a clip is picked for, the one that was touched, and the one whose piece is being chosen.
    var picking by rememberSaveable { mutableIntStateOf(-1) }
    var touched by rememberSaveable { mutableIntStateOf(-1) }
    var cutting by rememberSaveable { mutableIntStateOf(-1) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> val i = picking; if (uri != null && i >= 0) model.bring(film, i, uri) { cutting = i } }
    fun choose(i: Int) { picking = i; pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) }
    var naming by rememberSaveable { mutableStateOf(false) }
    if (naming) Naming(film.title, { naming = false }) { t -> naming = false; model.app.films.change(id) { copy(title = t.trim()) } }
    if (touched in film.takes) ShotSheet(p.shots[touched], film.takes.getValue(touched), { touched = -1 }, { onShoot(film, touched) }, { choose(touched) }, { cutting = touched }) { model.remove(film, touched) }
    film.takes[cutting]?.takeIf { it.spare > 0 }?.let { t -> val i = cutting; Cutting(model, film, i, t, { cutting = -1 }) { cutting = -1; model.keep(film, i, it) } }
    var deleting by rememberSaveable { mutableStateOf(false) }
    if (deleting) AlertDialog({ deleting = false }, { TextButton({ deleting = false; model.delete(film) }) { Text("Delete") } }, dismissButton = { TextButton({ deleting = false }) { Text("Keep") } }, title = { Text("Delete this film?") }, text = { Text("Its shots go too. A copy in the gallery stays.") })
    PageScaffold(film.shownTitle, onBack, subtitle = if (film.complete) "${p.title}, ${clock(p.seconds)}" else "${film.takes.size} of ${p.shots.size} shots", actions = { if (part == null) IconButton({ naming = true }) { Icon(Icons.Rounded.Edit, "Change the title") }; IconButton({ deleting = true }) { Icon(Icons.Rounded.Delete, "Delete the film") } }, bottomBar = {
        if (part == null && film.done == null) Box(Modifier.fillMaxWidth().windowInsetsPadding(bottomInsets).padding(16.dp), contentAlignment = Alignment.Center) {
            val next = film.next
            Button({ if (next != null) onShoot(film, next) else model.make(film) }, modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth().heightIn(min = 60.dp), shapes = ButtonDefaults.shapes()) {
                Icon(if (next != null) Icons.Rounded.Videocam else Icons.Rounded.AutoAwesome, null); Spacer(Modifier.width(10.dp))
                Text(if (next != null) "Shoot \u201C${p.shots[next].title}\u201D" else "Make the film", style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }) { m ->
        PageColumns(m, {
            val done = film.done
            if (part != null) Panel {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularWavyProgressIndicator({ part }, Modifier.size(52.dp))
                    Column(Modifier.weight(1f)) { Text("Putting it together", style = MaterialTheme.typography.titleMedium); Text("Stay in the app until it is done", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    TextButton({ model.stopMaking(film) }) { Text("Stop") }
                }
            }
            if (done != null) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { Screening(rememberPlayer(model.app.films.file(film, done)), film.format, if (film.format.wide) Modifier.fillMaxWidth() else Modifier.heightIn(max = 460.dp)) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button({ model.share(film) }, modifier = Modifier.weight(1f).heightIn(min = 52.dp), shapes = ButtonDefaults.shapes()) { Icon(Icons.Rounded.Share, null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)); Text("Share") }
                    if (Build.VERSION.SDK_INT >= 29) FilledTonalButton({ model.publish(film) }, modifier = Modifier.weight(1f).heightIn(min = 52.dp), shapes = ButtonDefaults.shapes()) { Icon(Icons.Rounded.SaveAlt, null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)); Text("To gallery") }
                }
            } else if (part == null) MotionView(p, Modifier.fillMaxWidth().aspectRatio(16f / 9).clip(corner(28.dp)))
            Panel {
                Text("What is heard", style = MaterialTheme.typography.titleMedium)
                ConnectedChoice(Sound.entries.map { it.label }, film.sound.ordinal, icons = listOf(Icons.Rounded.MusicNote, Icons.Rounded.LibraryMusic, Icons.Rounded.Mic)) { i -> if (part == null) { model.app.films.change(id) { copy(sound = Sound.entries[i]) }; model.change { copy(sound = Sound.entries[i]) } } }
                AnimatedVisibility(film.sound != Sound.SCENE) { ConnectedChoice(Mood.entries.map { it.label }, film.music.ordinal) { i -> if (part == null) model.app.films.change(id) { copy(mood = Mood.entries[i].takeIf { it != p.mood }) } } }
                if (film.sound != Sound.MUSIC && film.takes.isNotEmpty()) Text("Shots that were filmed for music alone have no sound.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Panel {
                Text("Colors", style = MaterialTheme.typography.titleMedium)
                ConnectedChoice(Look.entries.map { it.label }, film.colors.ordinal, perRow = 3) { i -> if (part == null) model.app.films.change(id) { copy(look = Look.entries[i].takeIf { it != p.look }) } }
                if (film.done != null) Text("A change here, to the sound or to the title means that the film is made again. A copy in the gallery stays.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }, {
            SectionTitle("Shots")
            Stack(p.shots.withIndex().toList()) { (i, shot), shape ->
                Surface({ if (i in film.takes) touched = i else onShoot(film, i) }, Modifier.fillMaxWidth(), enabled = part == null, shape = shape, color = if (i == film.next) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer) {
                    ShotLine(p, i, shot) { if (i in film.takes) Still(model, film, i, Modifier.size(72.dp, 48.dp).clip(corner(12.dp))) else if (bringing == film.id to i) CircularWavyProgressIndicator(Modifier.size(32.dp))
                        else IconButton({ choose(i) }, enabled = part == null && bringing == null) { Icon(Icons.Rounded.VideoLibrary, "Use a clip for ${shot.title}", tint = MaterialTheme.colorScheme.onSurfaceVariant) } }
                }
            }
        })
    }
}

/** What can be done with a shot that is there. */
@Composable
private fun ShotSheet(shot: Shot, take: Take, onDismiss: () -> Unit, onAgain: () -> Unit, onClip: () -> Unit, onCut: () -> Unit, onRemove: () -> Unit) = ModalBottomSheet(onDismiss) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp), Arrangement.spacedBy(2.dp)) {
        Text(shot.title, Modifier.padding(start = 8.dp, bottom = 12.dp), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        val all = listOfNotNull(
            Triple(Icons.Rounded.Videocam, "Film it again", onAgain),
            Triple(Icons.Rounded.VideoLibrary, "Use a clip from this phone", onClip),
            if (take.spare > 0) Triple(Icons.Rounded.ContentCut, "Choose another part of the clip", onCut) else null,
            Triple(Icons.Rounded.Delete, "Take it out", onRemove),
        )
        Stack(all) { (icon, words, act), shape ->
            Surface({ act(); onDismiss() }, Modifier.fillMaxWidth(), shape = shape, color = MaterialTheme.colorScheme.surfaceContainerHighest) {
                Row(Modifier.padding(18.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) { Icon(icon, null); Text(words, style = MaterialTheme.typography.titleMedium) }
            }
        }
    }
}

/** Moves the piece of a clip that is the shot, and plays it. */
@Composable
private fun Cutting(model: AppModel, film: Film, i: Int, take: Take, onDismiss: () -> Unit, onTake: (Take) -> Unit) {
    var at by rememberSaveable(take.file) { mutableFloatStateOf(take.from.toFloat()) }
    // The player begins anew only once the finger lets go.
    var shown by remember(take.file) { mutableStateOf(take) }
    AlertDialog(onDismiss, { TextButton({ onTake(take.startingAt(at.roundToLong())) }) { Text("Use this part") } }, dismissButton = { TextButton(onDismiss) { Text("Cancel") } }, title = { Text("Which part?") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
            val player = rememberPlayer(model.app.films.file(film, take.file), shown.from, shown.to, silent = true)
            LaunchedEffect(player) { player.setPlaybackSpeed(film.plan.shots[i].pace) }
            Screening(player, film.format, if (film.format.wide) Modifier.fillMaxWidth() else Modifier.heightIn(max = 320.dp))
            Slider(at, { at = it }, Modifier.semantics { contentDescription = "Where the shot begins" }, onValueChangeFinished = { shown = take.startingAt(at.roundToLong()) }, valueRange = 0f..take.spare.toFloat())
            Text("%.1f s of %.1f s, from %.1f s on".format((take.to - take.from) / 1000f, take.whole / 1000f, at / 1000f), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    })
}

@Composable
private fun Naming(old: String, onDismiss: () -> Unit, onName: (String) -> Unit) {
    var title by rememberSaveable { mutableStateOf(old) }
    AlertDialog(onDismiss, { TextButton({ onName(title) }) { Text("Save") } }, dismissButton = { TextButton(onDismiss) { Text("Cancel") } }, title = { Text("Title on the film") }, text = {
        OutlinedTextField(title, { title = it.take(40) }, Modifier.fillMaxWidth(), supportingText = { Text("Leave it empty for none") }, singleLine = true, shape = corner(18.dp))
    })
}
