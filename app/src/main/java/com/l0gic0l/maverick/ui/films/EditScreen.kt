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
import androidx.compose.runtime.saveable.Saver
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.platform.LocalLocale
import kotlin.math.abs

private val DRAFT = Saver<Preset, String>({ AppJson.encodeToString(Preset.serializer(), it) }, { AppJson.decodeFromString(Preset.serializer(), it) })
private val TEMPOS = listOf(72 to "Slow", 92 to "Steady", 112 to "Quick", 128 to "Fast")
private val BEATS = listOf(4, 6, 8)
private const val FEWEST = 2
private const val MOST = 12

/** Changes a preset of one's own. Every change is kept at once, and the pictures play it. */
@Composable
fun EditScreen(model: AppModel, id: String, onBack: () -> Unit) {
    val start = remember(id) { model.own.value.firstOrNull { it.id == id } }
    LaunchedEffect(start == null) { if (start == null) onBack() }
    if (start == null) return
    var draft by rememberSaveable(id, stateSaver = DRAFT) { mutableStateOf(start) }
    var open by rememberSaveable(id) { mutableIntStateOf(-1) }
    fun change(p: Preset) { draft = p; model.app.presets.save(p) }
    fun change(i: Int, f: Shot.() -> Shot) = change(draft.copy(shots = draft.shots.mapIndexed { k, s -> if (k == i) s.f() else s }))
    val p = remember(draft) { draft.tidy() }
    PageScaffold("Your preset", onBack, subtitle = "${p.shots.size} shots, ${clock(p.seconds)}") { m ->
        PageColumns(m, {
            MotionView(p, Modifier.fillMaxWidth().aspectRatio(16f / 9).clip(corner(28.dp)))
            Panel {
                Words(draft.title, "Name", 30) { change(draft.copy(title = it)) }
                Words(draft.about, "What it is about", 80) { change(draft.copy(about = it)) }
            }
            Panel {
                Text("Music", style = MaterialTheme.typography.titleMedium)
                ConnectedChoice(Mood.entries.map { it.label }, draft.mood.ordinal) { change(draft.copy(mood = Mood.entries[it])) }
                Text("Tempo", style = MaterialTheme.typography.titleMedium)
                ConnectedChoice(TEMPOS.map { it.second }, TEMPOS.indices.minBy { abs(TEMPOS[it].first - draft.bpm) }) { change(draft.copy(bpm = TEMPOS[it].first)) }
                Text("Colors", style = MaterialTheme.typography.titleMedium)
                ConnectedChoice(Look.entries.map { it.label }, draft.look.ordinal, perRow = 3) { change(draft.copy(look = Look.entries[it])) }
            }
        }, {
            SectionTitle("Shots")
            Stack(draft.shots.withIndex().toList()) { (i, shot), shape ->
                Surface(Modifier.fillMaxWidth(), shape = shape, color = MaterialTheme.colorScheme.surfaceContainer) {
                    Column {
                        Box(Modifier.clickable(role = Role.Button) { open = if (open == i) -1 else i }.semantics { stateDescription = if (open == i) "Open" else "Closed" }) {
                            ShotLine(p, i, p.shots[i]) { Icon(if (open == i) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                        AnimatedVisibility(open == i) {
                            ShotChoices(draft, p, i, shot, { change(i, it) }, { by ->
                                val list = draft.shots.toMutableList().apply { add(i + by, removeAt(i)) }
                                change(draft.copy(shots = list)); open = i + by
                            }) { change(draft.copy(shots = draft.shots.filterIndexed { k, _ -> k != i })); open = -1 }
                        }
                    }
                }
            }
            if (draft.shots.size < MOST) FilledTonalButton({ change(draft.copy(shots = draft.shots + Shot("", "", 4, yaw = 12f))); open = draft.shots.lastIndex }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp), shapes = ButtonDefaults.shapes()) { Icon(Icons.Rounded.Add, null); Spacer(Modifier.width(8.dp)); Text("Add a shot") }
            Text("Films you already began keep their shots as they were.", Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        })
    }
}

@Composable
private fun Words(text: String, label: String, most: Int, onChange: (String) -> Unit) =
    OutlinedTextField(text, { onChange(it.take(most)) }, Modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true, shape = corner(18.dp), keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done))

/** Everything about one shot. */
@Composable
private fun ShotChoices(p: Preset, tidy: Preset, i: Int, shot: Shot, onChange: (Shot.() -> Shot) -> Unit, onMove: (Int) -> Unit, onRemove: () -> Unit) = Column(Modifier.padding(horizontal = 14.dp).padding(bottom = 14.dp), Arrangement.spacedBy(10.dp)) {
    @Composable fun Title(words: String) = Text(words, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.titleSmall)
    MotionView(tidy, Modifier.fillMaxWidth().aspectRatio(2.3f).clip(corner(18.dp)), only = i)
    Words(shot.title, "Name", 30) { onChange { copy(title = it) } }
    Words(shot.hint, "What to film", 100) { onChange { copy(hint = it) } }
    val locale = LocalLocale.current.platformLocale
    Title("How long")
    ConnectedChoice(BEATS.map { String.format(locale, "%.1f s", it * 60f / p.bpm) }, BEATS.indices.minBy { abs(BEATS[it] - shot.beats) }) { onChange { copy(beats = BEATS[it]) } }
    Title("Where the gimbal turns")
    ConnectedChoice(Heading.entries.map { it.label }, shot.heading.ordinal, perRow = 5) { onChange { heading(Heading.entries[it], far) } }
    if (shot.heading != Heading.STILL) {
        ConnectedChoice(listOf("A little", "Far"), if (shot.far) 1 else 0) { onChange { heading(heading, it == 1) } }
        Title("What you frame")
        ConnectedChoice(listOf("The beginning", "The middle", "The end"), shot.frame.ordinal) { onChange { copy(frame = Frame.entries[it]) } }
    }
    if (i < p.shots.lastIndex) {
        Title("Into the next shot")
        ConnectedChoice(listOf("Plain cut") + Whip.entries.map { "Whip ${it.label}" }, shot.exit?.let { it.ordinal + 1 } ?: 0, perRow = 3) { onChange { copy(exit = Whip.entries.getOrNull(it - 1)) } }
    }
    Title("Speed")
    ConnectedChoice(listOf("Normal", "2 times", "3 times", "4 times"), (shot.pace.toInt() - 1).coerceIn(0, 3)) { onChange { copy(pace = it + 1f) } }
    Row(Modifier.fillMaxWidth(), Arrangement.End) {
        IconButton({ onMove(-1) }, enabled = i > 0) { Icon(Icons.Rounded.ArrowUpward, "Move ${p.shots[i].title} up") }
        IconButton({ onMove(1) }, enabled = i < p.shots.lastIndex) { Icon(Icons.Rounded.ArrowDownward, "Move ${p.shots[i].title} down") }
        IconButton(onRemove, enabled = p.shots.size > FEWEST) { Icon(Icons.Rounded.Delete, "Remove ${p.shots[i].title}") }
    }
}
