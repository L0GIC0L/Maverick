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
import com.l0gic0l.maverick.film.*
import com.l0gic0l.maverick.gimbal.*
import com.l0gic0l.maverick.ui.*
import com.l0gic0l.maverick.ui.adaptive.*
import com.l0gic0l.maverick.ui.components.*
import com.l0gic0l.maverick.ui.expressive.*
import com.l0gic0l.maverick.ui.motion.*
import com.l0gic0l.maverick.ui.theme.*
import android.os.Build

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
    var deleting by rememberSaveable { mutableStateOf(false) }
    if (deleting) AlertDialog({ deleting = false }, { TextButton({ deleting = false; model.delete(film) }) { Text("Delete") } }, dismissButton = { TextButton({ deleting = false }) { Text("Keep") } }, title = { Text("Delete this film?") }, text = { Text("Its shots go too. A copy in the gallery stays.") })
    PageScaffold(film.shownTitle, onBack, subtitle = if (film.complete) "${p.title}, ${clock(p.seconds)}" else "${film.takes.size} of ${p.shots.size} shots", actions = { IconButton({ deleting = true }) { Icon(Icons.Rounded.Delete, "Delete the film") } }, bottomBar = {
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
                if (film.sound != Sound.MUSIC && film.takes.isNotEmpty()) Text("Shots that were filmed for music alone have no sound.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }, {
            SectionTitle("Shots")
            Stack(p.shots.withIndex().toList()) { (i, shot), shape ->
                Surface({ onShoot(film, i) }, Modifier.fillMaxWidth(), enabled = part == null, shape = shape, color = if (i == film.next) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer) {
                    ShotLine(p, i, shot) { if (i in film.takes) Still(model, film, i, Modifier.size(72.dp, 48.dp).clip(corner(12.dp))) else Icon(Icons.Rounded.RadioButtonUnchecked, "Not filmed yet", tint = MaterialTheme.colorScheme.outline) }
                }
            }
        })
    }
}
