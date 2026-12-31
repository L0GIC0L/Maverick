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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization

/** A preset up close: how it moves, what it asks for, and the button that starts a film. */
@Composable
fun PresetScreen(model: AppModel, id: String, onBack: () -> Unit, onEdit: (Preset) -> Unit, onFilm: (Film) -> Unit) {
    val own by model.own.collectAsStateWithLifecycle()
    val found = preset(id) ?: own.firstOrNull { it.id == id }
    LaunchedEffect(found == null) { if (found == null) onBack() }
    val p = found ?: return
    var deleting by rememberSaveable { mutableStateOf(false) }
    if (deleting) AlertDialog({ deleting = false }, { TextButton({ deleting = false; model.app.presets.delete(id) }) { Text("Delete") } }, dismissButton = { TextButton({ deleting = false }) { Text("Keep") } }, title = { Text("Delete this preset?") }, text = { Text("Films that were made from it stay.") })
    val prefs by model.prefs.collectAsStateWithLifecycle()
    var title by rememberSaveable { mutableStateOf("") }
    var format by rememberSaveable { mutableStateOf(prefs.format) }
    PageScaffold(p.title, onBack, subtitle = "${p.shots.size} shots, ${clock(p.seconds)}", actions = {
        if (p.own) { IconButton({ onEdit(p) }) { Icon(Icons.Rounded.Edit, "Change this preset") }; IconButton({ deleting = true }) { Icon(Icons.Rounded.Delete, "Delete this preset") } }
        else IconButton({ onEdit(model.app.presets.copyOf(p)) }) { Icon(Icons.Rounded.Tune, "Make your own from this") }
    }, bottomBar = {
        Box(Modifier.fillMaxWidth().windowInsetsPadding(bottomInsets).padding(16.dp), contentAlignment = Alignment.Center) {
            Button({ onFilm(model.begin(p, title, format)) }, modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth().heightIn(min = 60.dp), shapes = ButtonDefaults.shapes()) { Icon(Icons.Rounded.Videocam, null); Spacer(Modifier.width(10.dp)); Text("Start this film", style = MaterialTheme.typography.titleMedium) }
        }
    }) { m ->
        PageColumns(m, {
            MotionView(p, Modifier.fillMaxWidth().aspectRatio(16f / 9).clip(corner(28.dp)))
            if (p.about.isNotBlank()) Text(p.about, style = MaterialTheme.typography.titleMedium)
            Panel {
                Text("Shape", style = MaterialTheme.typography.titleMedium)
                ConnectedChoice(Format.entries.map { it.label }, format.ordinal, icons = listOf(Icons.Rounded.CropLandscape, Icons.Rounded.CropPortrait)) { format = Format.entries[it] }
                OutlinedTextField(title, { title = it.take(40) }, Modifier.fillMaxWidth(), label = { Text("Title on the film") }, supportingText = { Text("Leave it empty for none") }, singleLine = true, shape = corner(18.dp), keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done))
            }
        }, {
            SectionTitle("What you film")
            Stack(p.shots.withIndex().toList()) { (i, shot), shape ->
                Surface(Modifier.fillMaxWidth(), shape = shape, color = MaterialTheme.colorScheme.surfaceContainer) { ShotLine(p, i, shot) }
            }
        })
    }
}

/** A shot in a list: its number, what it is, and how it leaves. */
@Composable
fun ShotLine(p: Preset, i: Int, shot: Shot, trailing: @Composable () -> Unit = {}) = Row(Modifier.padding(14.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
    val c = tint(p.turn + i * 47f)
    Box(Modifier.size(42.dp).background(c.container, rememberMorphingShape(MaterialShapes.Cookie9Sided)), contentAlignment = Alignment.Center) { Text("${i + 1}", color = c.onContainer, fontWeight = FontWeight.Bold) }
    Column(Modifier.weight(1f)) {
        Text(shot.title, style = MaterialTheme.typography.titleMedium)
        if (shot.hint.isNotBlank()) Text(shot.hint, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    shot.exit?.let { Icon(it.icon, "Whips ${it.label} into the next shot", tint = MaterialTheme.colorScheme.primary) }
    trailing()
}
