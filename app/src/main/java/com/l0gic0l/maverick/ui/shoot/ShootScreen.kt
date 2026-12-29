package com.l0gic0l.maverick.ui.shoot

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
import android.Manifest
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.l0gic0l.maverick.ui.gimbal.rememberFinder
import androidx.compose.ui.unit.sp
import kotlin.math.abs

/** The camera, with one shot after the other of a film. It stays until all are there, or somebody goes back. */
@Composable
fun ShootScreen(model: AppModel, id: String, first: Int, onBack: () -> Unit) {
    val films by model.films.collectAsStateWithLifecycle()
    val film = films.firstOrNull { it.id == id } ?: return
    var i by rememberSaveable { mutableIntStateOf(first) }
    var take by remember { mutableStateOf<Take?>(null) }
    val context = LocalContext.current
    fun may(what: String) = ContextCompat.checkSelfPermission(context, what) == PackageManager.PERMISSION_GRANTED
    var allowed by remember { mutableStateOf(may(Manifest.permission.CAMERA)) }
    var asked by rememberSaveable { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { allowed = may(Manifest.permission.CAMERA); asked = true }
    fun request() = ask.launch(if (film.sound == Sound.MUSIC) arrayOf(Manifest.permission.CAMERA) else arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
    LaunchedEffect(Unit) { if (!allowed || film.sound != Sound.MUSIC && !may(Manifest.permission.RECORD_AUDIO)) request() }
    fun leave() { take?.let { model.throwAway(film, it) }; onBack() }

    // The phone stays as the film needs it, whichever way round the gimbal holds it.
    val activity = LocalActivity.current
    DisposableEffect(activity, film.format) {
        val before = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        activity?.requestedOrientation = if (film.format.wide) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { activity?.requestedOrientation = before; activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
    BackHandler(onBack = ::leave)
    val t = take
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        CompositionLocalProvider(LocalContentColor provides Color.White) {
            when {
                t != null -> Review(model, film, i, t, onAgain = { model.throwAway(film, t); take = null }) {
                    model.keep(film, i, t)
                    take = null
                    // On to the next one that is missing, behind this one first.
                    val left = film.plan.shots.indices.filter { it != i && it !in film.takes }
                    val next = left.firstOrNull { it > i } ?: left.firstOrNull()
                    if (next != null) i = next else onBack()
                }
                allowed -> Finder(model, film, i, ::leave) { take = it }
                asked -> Column(Modifier.align(Alignment.Center).padding(32.dp), Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally) {
                    Text("Maverick needs the camera to film", style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                    Text("If Android does not ask again, allow it under Settings, Apps, Maverick.", textAlign = TextAlign.Center)
                    Button(::request, shapes = ButtonDefaults.shapes()) { Text("Allow the camera") }
                    TextButton(onBack, colors = ButtonDefaults.textButtonColors(contentColor = Color.White)) { Text("Back") }
                }
            }
        }
    }
}

/** The picture of the camera, and what there is to know and to touch before and during a shot. */
@Composable
private fun Finder(model: AppModel, film: Film, i: Int, onBack: () -> Unit, onTake: (Take) -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var front by rememberSaveable { mutableStateOf(false) }
    var light by remember { mutableStateOf(false) }
    val view = remember { PreviewView(context).apply { implementationMode = PreviewView.ImplementationMode.COMPATIBLE; scaleType = PreviewView.ScaleType.FIT_CENTER } }
    LaunchedEffect(front, owner) {
        model.app.gimbal.front = front
        light = false
        try { model.camera.open(owner, view, front) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { Journal.note("Camera", "Not opened: $e"); model.tell((e as? Trouble)?.message ?: "The camera could not be opened") }
    }
    DisposableEffect(view) {
        val listener = android.view.View.OnLayoutChangeListener { v, _, _, _, _, _, _, _, _ -> v.display?.let { model.camera.turned(it.rotation) } }
        view.addOnLayoutChangeListener(listener)
        onDispose { view.removeOnLayoutChangeListener(listener); model.stopShooting(); model.camera.close(); model.app.gimbal.front = false }
    }
    LifecycleStartEffect(Unit) { onStopOrDispose { model.stopShooting() } }
    val prefs by model.prefs.collectAsStateWithLifecycle()
    val stage by model.stage.collectAsStateWithLifecycle()
    val gimbal by model.gimbal.collectAsStateWithLifecycle()
    AndroidView({ view }, Modifier.fillMaxSize())
    FinderFace(film, i, stage, gimbal, prefs, light, onBack, rememberFinder(model),
        onHold = { model.app.gimbal.hold(film.format.wide) },
        onFlip = { front = !front }, onLight = { light = !light; model.camera.light(light) },
        onShoot = { if (stage == Stage.Ready) model.shoot(film, i, onTake) else model.stopShooting() })
}

/** Everything that lies over the picture. */
@Composable
internal fun FinderFace(film: Film, i: Int, stage: Stage, gimbal: GimbalState, prefs: UiPrefs, light: Boolean, onBack: () -> Unit, onFind: () -> Unit, onHold: () -> Unit, onFlip: () -> Unit, onLight: () -> Unit, onShoot: () -> Unit) {
    val p = film.plan
    val shot = p.shots[i]
    val motion = remember(p, i) { p.motion(i) }
    val idle = stage == Stage.Ready
    val wide = LocalWindowInfo.current.containerSize.let { it.width > it.height }
    Box(Modifier.fillMaxSize()) {
        if (prefs.grid) Thirds(film.format)
        Box(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp)) {
            // What to film.
            AnimatedVisibility(idle, Modifier.align(Alignment.TopStart), enter = fadeIn(), exit = fadeOut()) {
                Row(Modifier.then(if (wide) Modifier.widthIn(max = 420.dp) else Modifier.fillMaxWidth()), Arrangement.spacedBy(10.dp)) {
                    Glass(CircleShape) { IconButton(onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } }
                    Glass(corner(24.dp)) {
                        Column(Modifier.padding(horizontal = 18.dp, vertical = 12.dp), Arrangement.spacedBy(2.dp)) {
                            Text("Shot ${i + 1} of ${p.shots.size}", style = MaterialTheme.typography.labelLarge, color = Color.White.copy(alpha = 0.8f))
                            Text(shot.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Text(shot.hint)
                            if (!motion.still) Text(shot.frame.label + if (gimbal.ready) ". The gimbal does the turning." else ". Then turn along with the arrow.", Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.8f))
                        }
                    }
                }
            }
            when (stage) {
                is Stage.Count -> AnimatedContent(stage.left, Modifier.align(Alignment.Center), { (scaleIn(initialScale = 0.4f) + fadeIn()) togetherWith (scaleOut(targetScale = 1.6f) + fadeOut()) }, label = "count") { n -> Text("$n", style = MaterialTheme.typography.displayLarge.copy(fontSize = 128.sp), fontWeight = FontWeight.Black) }
                Stage.Placing -> Glass(CircleShape, Modifier.align(Alignment.Center)) { Text("Going to where it begins", Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) }
                is Stage.Rolling -> {
                    if (!gimbal.ready) Cue(motion, stage.at, Modifier.align(Alignment.Center))
                    LinearProgressIndicator({ ((stage.at - motion.from) / (motion.to - motion.from)).coerceIn(0f, 1f) }, Modifier.align(Alignment.TopCenter).widthIn(max = 360.dp).fillMaxWidth().padding(top = 8.dp), color = MaterialTheme.colorScheme.error, trackColor = Color.White.copy(alpha = 0.3f))
                }
                else -> {}
            }
            // What to touch: at the side of a phone that lies, and at the foot of one that stands.
            val lens: @Composable () -> Unit = { Glass(CircleShape, Modifier.alpha(if (idle) 1f else 0f)) { IconButton(onFlip, enabled = idle) { Icon(Icons.Rounded.Cameraswitch, "Other camera") } } }
            val torch: @Composable () -> Unit = { Glass(CircleShape, Modifier.alpha(if (idle) 1f else 0f)) { IconButton(onLight, enabled = idle) { Icon(if (light) Icons.Rounded.FlashlightOn else Icons.Rounded.FlashlightOff, if (light) "Light off" else "Light on") } } }
            if (wide) Column(Modifier.align(Alignment.CenterEnd), Arrangement.spacedBy(22.dp), Alignment.CenterHorizontally) { lens(); Trigger(stage, onShoot); torch() }
            else Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp), Arrangement.spacedBy(30.dp), Alignment.CenterVertically) { lens(); Trigger(stage, onShoot); torch() }
            AnimatedVisibility(idle, Modifier.align(if (wide) Alignment.BottomStart else Alignment.BottomCenter).padding(bottom = if (wide) 0.dp else 116.dp), enter = fadeIn(), exit = fadeOut()) {
                val turned = gimbal.ready && gimbal.landscape != null && gimbal.landscape != film.format.wide
                Glass(CircleShape) {
                    Row(Modifier.clickable(enabled = turned || !gimbal.ready) { if (turned) onHold() else onFind() }.padding(horizontal = 16.dp, vertical = 10.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                        Icon(if (turned) Icons.Rounded.ScreenRotation else if (gimbal.ready) Icons.Rounded.CheckCircle else Icons.Rounded.Bluetooth, null, Modifier.size(20.dp))
                        Text(when { gimbal.asleep -> "Press M on the handle"; turned -> if (film.format.wide) "Lay the phone on its side" else "Stand the phone up"; gimbal.ready -> "Gimbal ready"; gimbal.link == Link.OFF -> gimbal.trouble ?: "Connect the gimbal"; else -> "Connecting to the gimbal" }, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

/** Dark glass, so that white letters can be read on any picture. */
@Composable
private fun Glass(shape: Shape, modifier: Modifier = Modifier, content: @Composable () -> Unit) = Surface(modifier, shape = shape, color = Color.Black.copy(alpha = 0.5f), contentColor = Color.White, content = content)

/** The button that starts and stops a shot. Its shape tells which. */
@Composable
private fun Trigger(stage: Stage, onClick: () -> Unit) {
    val going = stage != Stage.Ready
    val tick = rememberTick()
    val shape = rememberMorphingShape(if (going) MaterialShapes.Square else MaterialShapes.Cookie9Sided)
    val touch = remember { MutableInteractionSource() }
    val size by animateDpAsState(if (going) 40.dp else 68.dp, MaterialTheme.motionScheme.defaultSpatialSpec(), label = "trigger")
    Box(Modifier.size(88.dp).pressScale(touch, 0.9f).border(4.dp, Color.White, CircleShape).clip(CircleShape).clickable(touch, null, stage != Stage.Finishing) { tick(); onClick() }.semantics { contentDescription = if (going) "Stop" else "Shoot" }, contentAlignment = Alignment.Center) {
        Box(Modifier.size(size).background(MaterialTheme.colorScheme.error.let { if (LocalDark.current) lerp(it, Color.Red, 0.5f) else it }, shape))
    }
}

/** Shows somebody without a gimbal which way to turn, and how briskly. */
@Composable
private fun Cue(motion: Motion, at: Float, modifier: Modifier) {
    // Hands are slower than motors, so the arrow comes a little early.
    val r = motion.rate(at + 0.2f)
    val speed = maxOf(abs(r.yaw), abs(r.pitch))
    if (speed < 0.5f) return
    val way = if (abs(r.yaw) >= abs(r.pitch)) (if (r.yaw > 0) Whip.RIGHT else Whip.LEFT) else if (r.pitch > 0) Whip.UP else Whip.DOWN
    val fast = speed > 30
    val size by animateDpAsState(if (fast) 132.dp else 72.dp, MaterialTheme.motionScheme.fastSpatialSpec(), label = "cue")
    Column(modifier, Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
        Glass(CircleShape) { Icon(way.icon, null, Modifier.size(size).padding(12.dp)) }
        Glass(CircleShape) { Text((if (fast) "Quickly " else "Slowly ") + way.label, Modifier.padding(horizontal = 16.dp, vertical = 6.dp), style = MaterialTheme.typography.titleMedium) }
    }
}

/** Lines at the thirds of the picture. */
@Composable
private fun Thirds(format: Format) = Canvas(Modifier.fillMaxSize()) {
    val shape = format.width / format.height.toFloat()
    val w = minOf(size.width, size.height * shape)
    val h = w / shape
    val x = (size.width - w) / 2
    val y = (size.height - h) / 2
    for (k in 1..2) {
        drawLine(Color.White.copy(alpha = 0.35f), Offset(x + w * k / 3, y), Offset(x + w * k / 3, y + h), 1.dp.toPx())
        drawLine(Color.White.copy(alpha = 0.35f), Offset(x, y + h * k / 3), Offset(x + w, y + h * k / 3), 1.dp.toPx())
    }
}

/** The shot just taken, cut as it will be in the film, over and over. */
@Composable
private fun Review(model: AppModel, film: Film, i: Int, take: Take, onAgain: () -> Unit, onKeep: () -> Unit) {
    val player = rememberPlayer(model.app.films.file(film, take.file), take.from, take.to)
    LaunchedEffect(player) { player.setPlaybackSpeed(film.plan.shots[i].pace) }
    Box(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp)) {
        Screening(player, film.format, Modifier.align(Alignment.Center).then(if (film.format.wide) Modifier.fillMaxWidth(0.86f) else Modifier.fillMaxHeight(0.82f)))
        Glass(CircleShape, Modifier.align(Alignment.TopCenter)) { Text(film.plan.shots[i].title, Modifier.padding(horizontal = 18.dp, vertical = 8.dp), style = MaterialTheme.typography.titleMedium) }
        Row(Modifier.align(Alignment.BottomCenter), Arrangement.spacedBy(12.dp)) {
            FilledTonalButton(onAgain, modifier = Modifier.heightIn(min = 56.dp), shapes = ButtonDefaults.shapes()) { Icon(Icons.Rounded.Replay, null); Spacer(Modifier.width(8.dp)); Text("Again") }
            Button(onKeep, modifier = Modifier.heightIn(min = 56.dp), shapes = ButtonDefaults.shapes()) { Icon(Icons.Rounded.Check, null); Spacer(Modifier.width(8.dp)); Text("Keep it") }
        }
    }
}
