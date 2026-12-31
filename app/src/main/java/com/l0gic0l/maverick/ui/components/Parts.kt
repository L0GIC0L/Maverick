package com.l0gic0l.maverick.ui.components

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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.compose.PlayerSurface
import androidx.media3.ui.compose.SURFACE_TYPE_TEXTURE_VIEW
import java.io.File
import kotlin.math.roundToInt

/** "0:24" */
fun clock(seconds: Float): String = seconds.roundToInt().let { "%d:%02d".format(it / 60, it % 60) }

val Whip.icon: ImageVector get() = when (this) { Whip.RIGHT -> Icons.AutoMirrored.Rounded.ArrowForward; Whip.LEFT -> Icons.AutoMirrored.Rounded.ArrowBack; Whip.UP -> Icons.Rounded.ArrowUpward; Whip.DOWN -> Icons.Rounded.ArrowDownward }

/** A card in the style of the app. */
@Composable
fun Panel(modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.surfaceContainer, content: @Composable ColumnScope.() -> Unit) =
    Surface(modifier.fillMaxWidth(), shape = corner(28.dp), color = color) { Column(Modifier.padding(18.dp), Arrangement.spacedBy(12.dp), content = content) }

/** Something that went wrong, and what can be done about it. */
@Composable
fun TroubleCard(words: String, action: String? = null, onAction: () -> Unit = {}) = Surface(Modifier.fillMaxWidth(), shape = corner(20.dp), color = MaterialTheme.colorScheme.errorContainer) {
    Row(Modifier.padding(16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Icon(Icons.Rounded.ErrorOutline, null)
        Text(words, Modifier.weight(1f))
        if (action != null) TextButton(onAction, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onErrorContainer)) { Text(action) }
    }
}

/** The gimbal in a few letters. A touch leads to its page. */
@Composable
fun GimbalChip(state: GimbalState, onClick: () -> Unit) {
    val ready = state.ready
    Surface(onClick, shape = CircleShape, color = if (ready) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.padding(end = 8.dp)) {
        Row(Modifier.padding(start = 10.dp, end = 14.dp, top = 8.dp, bottom = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            if (state.link == Link.SEARCHING || state.link == Link.CONNECTING) LoadingIndicator(Modifier.size(22.dp)) else Icon(if (ready) Icons.Rounded.CheckCircle else if (state.asleep) Icons.Rounded.Bedtime else Icons.Rounded.BluetoothDisabled, null, Modifier.size(20.dp))
            Text(when { state.asleep -> "Asleep"; ready -> state.battery?.let { "$it%" } ?: "Ready"; state.link == Link.OFF -> "No gimbal"; else -> "Connecting" }, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}

/** A player for [file], from [from] to [to] in ms, over and over. It rests while the app is away, and goes with the page. */
@Composable
fun rememberPlayer(file: File, from: Long = 0, to: Long? = null, silent: Boolean = false): ExoPlayer {
    val context = LocalContext.current
    val player = remember(file, from, to) {
        ExoPlayer.Builder(context).build().apply {
            val piece = MediaItem.ClippingConfiguration.Builder().setStartPositionMs(from).apply { if (to != null) setEndPositionMs(to) }.build()
            setMediaItem(MediaItem.Builder().setUri(file.toUri()).setClippingConfiguration(piece).build())
            repeatMode = Player.REPEAT_MODE_ONE
            if (silent) volume = 0f
            playWhenReady = true
            prepare()
        }
    }
    DisposableEffect(player) { onDispose { player.release() } }
    LifecycleStartEffect(player) { player.play(); onStopOrDispose { player.pause() } }
    return player
}

/** What [player] shows. A touch stops it and lets it go on. */
@Composable
fun Screening(player: ExoPlayer, format: Format, modifier: Modifier = Modifier) {
    Box(modifier.aspectRatio(format.width / format.height.toFloat()).clip(corner(24.dp)).background(Color.Black).clickable(onClickLabel = "Play or pause") { if (player.isPlaying) player.pause() else player.play() }) {
        PlayerSurface(player, Modifier.fillMaxSize(), SURFACE_TYPE_TEXTURE_VIEW)
    }
}
