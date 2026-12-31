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

/** The presets, and the films made from them. */
@Composable
fun FilmsScreen(model: AppModel, onGimbal: () -> Unit, onPreset: (Preset) -> Unit, onEdit: (Preset) -> Unit, onFilm: (Film) -> Unit) {
    val gimbal by model.gimbal.collectAsStateWithLifecycle()
    val films by model.films.collectAsStateWithLifecycle()
    val making by model.making.collectAsStateWithLifecycle()
    val own by model.own.collectAsStateWithLifecycle()
    PageScaffold("Maverick", null, subtitle = "Short films that move", clear = true, actions = { GimbalChip(gimbal, onGimbal) }) { m ->
        PageColumns(m, {
            val open = films.firstOrNull { it.done == null && it.id !in making }
            if (open != null) Resume(open) { onFilm(open) }
            val others = films.filter { it !== open }
            if (others.isNotEmpty()) {
                SectionTitle("Your films")
                Stack(others) { f, shape -> FilmRow(model, f, shape, making[f.id]) { onFilm(f) } }
            }
            if (own.isNotEmpty()) { SectionTitle("Your presets"); own.forEachIndexed { i, p -> PresetCard(p, Modifier.arriving(i)) { onPreset(p) } } }
            SectionTitle("New film")
            FilledTonalButton({ onEdit(model.app.presets.blank()) }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp), shapes = ButtonDefaults.shapes()) { Icon(Icons.Rounded.Add, null); Spacer(Modifier.width(8.dp)); Text("Put a preset together") }
            PRESETS.filterIndexed { i, _ -> i % 2 == 0 }.forEachIndexed { i, p -> PresetCard(p, Modifier.arriving(i)) { onPreset(p) } }
        }, {
            PRESETS.filterIndexed { i, _ -> i % 2 == 1 }.forEachIndexed { i, p -> PresetCard(p, Modifier.arriving(i)) { onPreset(p) } }
        })
    }
}

@Composable
private fun Resume(film: Film, onClick: () -> Unit) {
    val c = tint(film.plan.turn)
    val touch = remember { MutableInteractionSource() }
    Surface(onClick, Modifier.fillMaxWidth().pressScale(touch, 0.97f), shape = corner(32.dp), color = c.strong, contentColor = c.onStrong, interactionSource = touch) {
        Row(Modifier.padding(20.dp), Arrangement.spacedBy(18.dp), Alignment.CenterVertically) {
            ShapeBadge(if (film.complete) Icons.Rounded.AutoAwesome else Icons.Rounded.Videocam, Badge.PUFFY, c.container, c.onContainer, size = 76.dp)
            Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
                Text(film.shownTitle, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(film.next?.let { "Next: ${film.plan.shots[it].title}" } ?: "All shots are there")
                LinearWavyProgressIndicator({ film.takes.size / film.plan.shots.size.toFloat() }, Modifier.fillMaxWidth().padding(top = 6.dp), color = c.onStrong, trackColor = c.onStrong.copy(alpha = 0.3f))
            }
        }
    }
}

@Composable
private fun FilmRow(model: AppModel, film: Film, shape: Shape, part: Float?, onClick: () -> Unit) = Surface(onClick, Modifier.fillMaxWidth(), shape = shape, color = MaterialTheme.colorScheme.surfaceContainer) {
    Row(Modifier.padding(10.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        Still(model, film, film.takes.keys.minOrNull(), Modifier.size(84.dp, 56.dp).clip(corner(14.dp)))
        Column(Modifier.weight(1f)) {
            Text(film.shownTitle, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(if (part != null) "Being put together" else if (film.done != null) clock(film.plan.seconds) else "${film.takes.size} of ${film.plan.shots.size} shots", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (part != null) CircularWavyProgressIndicator({ part }, Modifier.size(32.dp)) else if (film.done != null) Icon(Icons.Rounded.PlayArrow, null, tint = MaterialTheme.colorScheme.primary)
    }
}

/** A picture out of shot [i], or the colors of the preset where there is none. */
@Composable
fun Still(model: AppModel, film: Film, i: Int?, modifier: Modifier = Modifier) {
    val take = i?.let { film.takes[it] }
    val c = tint(film.plan.turn + (i ?: 0) * 47f)
    val picture by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, take) { value = take?.let { model.app.studio.picture(model.app.films.file(film, it.file), (it.from + it.to) / 2, 360)?.asImageBitmap() } }
    Box(modifier.background(Brush.linearGradient(listOf(c.container, c.strong))), contentAlignment = Alignment.Center) {
        val p = picture
        if (p != null) Image(p, null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop) else Icon(Icons.Rounded.Videocam, null, tint = c.onStrong.copy(alpha = 0.7f))
    }
}

@Composable
private fun PresetCard(p: Preset, modifier: Modifier, onClick: () -> Unit) {
    val touch = remember { MutableInteractionSource() }
    Surface(onClick, modifier.fillMaxWidth().pressScale(touch, 0.97f), shape = corner(28.dp), color = MaterialTheme.colorScheme.surfaceContainer, interactionSource = touch) {
        Column {
            MotionView(p, Modifier.fillMaxWidth().aspectRatio(2.3f).clip(corner(28.dp)))
            Column(Modifier.padding(horizontal = 18.dp, vertical = 14.dp), Arrangement.spacedBy(2.dp)) {
                Text(p.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                if (p.about.isNotBlank()) Text(p.about, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("${p.shots.size} shots, ${clock(p.seconds)}", Modifier.padding(top = 4.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}
