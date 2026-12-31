package com.l0gic0l.maverick.ui.gimbal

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
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Asks for Bluetooth if needed, then looks for the gimbal. */
@Composable
fun rememberFinder(model: AppModel): () -> Unit {
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { model.app.gimbal.find() }
    return { if (model.app.gimbal.allowed()) model.app.gimbal.find() else ask.launch(Gimbal.PERMISSIONS) }
}

/** The gimbal by hand: finding it, checking it and turning it. */
@Composable
fun GimbalScreen(model: AppModel) {
    val state by model.gimbal.collectAsStateWithLifecycle()
    val prefs by model.prefs.collectAsStateWithLifecycle()
    val find = rememberFinder(model)
    PageScaffold("Gimbal", null, subtitle = state.name) { m ->
        PageColumns(m, {
            Card(state, find) { model.app.gimbal.close() }
            state.trouble?.let { TroubleCard(it) }
            if (state.asleep) TroubleCard("The motors are off. Press M on the handle to wake them.")
            if (state.link == Link.READY) Check(model, state.ready)
            else Panel {
                Text("Before you connect", style = MaterialTheme.typography.titleMedium)
                for ((icon, words) in listOf(Icons.Rounded.PowerSettingsNew to "Put the phone in the clamp, balance it, and hold M until the gimbal is on", Icons.Rounded.PhonelinkErase to "Close DJI Mimo. Only one app at a time can hold the gimbal", Icons.Rounded.Scale to "DJI made it for phones of 170 to 230 grams. A heavier one can make the motors give up")) Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) { ShapeBadge(icon, Badge.COOKIE, MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer, size = 42.dp); Text(words, Modifier.weight(1f)) }
            }
        }, {
            val works = state.ready
            Panel(Modifier.alpha(if (works) 1f else 0.5f)) {
                Text("Turn it", style = MaterialTheme.typography.titleMedium)
                Joystick(works, Modifier.fillMaxWidth().wrapContentWidth().size(230.dp)) { x, y -> model.app.gimbal.move(Way(x * prefs.stick, y * prefs.stick)) }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Icons.Rounded.Speed, null)
                    Slider(prefs.stick.toFloat(), { v -> model.change { copy(stick = (v / 5).roundToInt() * 5) } }, Modifier.weight(1f).semantics { contentDescription = "Speed of the joystick" }, valueRange = 10f..100f)
                    Text("${prefs.stick}\u00B0/s", style = MaterialTheme.typography.labelLarge)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton({ model.app.gimbal.hold(landscape = true) }, modifier = Modifier.weight(1f), enabled = works, shapes = ButtonDefaults.shapes()) { Icon(Icons.Rounded.StayCurrentLandscape, null); Spacer(Modifier.width(8.dp)); Text("On its side") }
                    FilledTonalButton({ model.app.gimbal.hold(landscape = false) }, modifier = Modifier.weight(1f), enabled = works, shapes = ButtonDefaults.shapes()) { Icon(Icons.Rounded.StayCurrentPortrait, null); Spacer(Modifier.width(8.dp)); Text("Upright") }
                }
            }
        })
    }
}

@Composable
private fun Card(state: GimbalState, onFind: () -> Unit, onClose: () -> Unit) {
    val c = tint(0f)
    val busy = state.link == Link.SEARCHING || state.link == Link.CONNECTING
    Surface(Modifier.fillMaxWidth(), shape = corner(32.dp), color = c.strong, contentColor = c.onStrong) {
        Column(Modifier.padding(20.dp), Arrangement.spacedBy(14.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
                if (busy) ContainedLoadingIndicator(Modifier.size(76.dp)) else ShapeBadge(if (state.link == Link.READY) Icons.Rounded.CheckCircle else Icons.Rounded.Bluetooth, Badge.PUFFY, c.container, c.onContainer, size = 76.dp, active = state.link == Link.READY)
                Column(Modifier.weight(1f)) {
                    Text(when (state.link) { Link.OFF -> "Not connected"; Link.SEARCHING -> "Looking around"; Link.CONNECTING -> "Connecting"; Link.READY -> "Connected" }, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(when (state.link) { Link.OFF -> "Osmo Mobile 3 over Bluetooth"; Link.READY -> listOfNotNull(state.battery?.let { "Battery $it%" }, state.pan?.let { "pan ${it.roundToInt()}\u00B0" }, state.tilt?.let { "tilt ${it.roundToInt()}\u00B0" }).joinToString(", "); else -> "Keep the gimbal on and near" })
                }
            }
            val colors = ButtonDefaults.buttonColors(containerColor = c.container, contentColor = c.onContainer)
            if (state.link == Link.OFF) Button(onFind, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp), shapes = ButtonDefaults.shapes(), colors = colors) { Text("Find my gimbal") }
            else Button(onClose, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp), shapes = ButtonDefaults.shapes(), colors = colors) { Text(if (busy) "Stop" else "Disconnect") }
        }
    }
}

@Composable
private fun Check(model: AppModel, ready: Boolean) {
    val report by model.checked.collectAsStateWithLifecycle()
    val checking by model.checking.collectAsStateWithLifecycle()
    val prefs by model.prefs.collectAsStateWithLifecycle()
    Panel(color = if (prefs.checked) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.tertiaryContainer) {
        Text(if (prefs.checked) "Checked" else "Do this once", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        val r = report
        Text(when {
            checking -> "Hold the handle still. The gimbal turns right and back, then up and back."
            r != null && !r.moves -> "The phone barely moved: ${abs(r.pan).roundToInt()}\u00B0 sideways and ${abs(r.tilt).roundToInt()}\u00B0 up, where ${r.asked.roundToInt()}\u00B0 were asked for. Is the phone in the clamp, and the gimbal awake?"
            r != null -> "It turned ${abs(r.pan).roundToInt()}\u00B0 sideways and ${abs(r.tilt).roundToInt()}\u00B0 up, where ${r.asked.roundToInt()}\u00B0 were asked for" + (r.delay?.let { ", and followed after $it ms" } ?: "") + ". Shots are timed to that."
            prefs.checked -> "Shots are timed to a delay of ${prefs.late} ms."
            else -> "The phone's own gyroscope measures how the gimbal follows, so that every cut falls into the middle of a whip. It takes ten seconds."
        })
        if (checking) LinearWavyProgressIndicator(Modifier.fillMaxWidth())
        else FilledTonalButton({ model.check() }, enabled = ready, shapes = ButtonDefaults.shapes()) { Text(if (prefs.checked) "Check again" else "Check the gimbal") }
    }
}

/** A pad to turn the gimbal with. [onMove] gets -1 to 1 for right and up, and zeros once the finger lets go. */
@Composable
fun Joystick(enabled: Boolean, modifier: Modifier = Modifier, onMove: (Float, Float) -> Unit) {
    val move by rememberUpdatedState(onMove)
    var at by remember { mutableStateOf(Offset.Zero) }
    val shown by animateOffsetAsState(at, MaterialTheme.motionScheme.fastSpatialSpec(), label = "stick")
    val tick = rememberTick()
    val s = MaterialTheme.colorScheme
    // A page that goes away with a finger on the pad must not leave the gimbal turning.
    DisposableEffect(Unit) { onDispose { move(0f, 0f) } }
    Box(
        modifier.background(s.surfaceContainerHighest, rememberMorphingShape(if (at == Offset.Zero) MaterialShapes.Cookie12Sided else MaterialShapes.Circle)).semantics { contentDescription = "Joystick" }.pointerInput(enabled) {
            if (enabled) awaitEachGesture {
                val down = awaitFirstDown()
                tick()
                fun go(p: Offset) {
                    val reach = size.width * 0.36f
                    var v = Offset((p.x - size.width / 2) / reach, (p.y - size.height / 2) / reach)
                    val far = v.getDistance()
                    if (far > 1) v /= far
                    at = v
                    // Fine near the middle, fast at the edge.
                    val curve = sqrt(v.x * v.x + v.y * v.y)
                    move(v.x * curve, -v.y * curve)
                }
                try {
                    go(down.position)
                    while (true) { val e = awaitPointerEvent(); val c = e.changes.firstOrNull { it.id == down.id } ?: break; if (!c.pressed) break; c.consume(); go(c.position) }
                } finally { at = Offset.Zero; move(0f, 0f) }
            }
        }, contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.graphicsLayer { translationX = shown.x * this@graphicsLayer.size.width; translationY = shown.y * this@graphicsLayer.size.height }.size(84.dp).background(s.primary, CircleShape), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.OpenWith, null, tint = s.onPrimary) }
    }
}
