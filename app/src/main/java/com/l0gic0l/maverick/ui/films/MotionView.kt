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
import kotlin.math.abs
import kotlin.random.Random

/** Something in the landscape of a shot: where it is, in degrees, and how it looks. */
private class Thing(val x: Float, val y: Float, val size: Float, val kind: Int, val tone: Int)

private fun things(seed: Int): List<Thing> = Random(seed * 31 + 5).let { r ->
    List(26) { i -> Thing(-150f + i * 12f + r.nextFloat() * 9, -14f + r.nextFloat() * 10, 5f + r.nextFloat() * 8, r.nextInt(3), r.nextInt(3)) } +
        List(12) { i -> Thing(-150f + i * 26f + r.nextFloat() * 14, 24f + r.nextFloat() * 60, 7f + r.nextFloat() * 9, 3, 0) } +
        // On the ground, so that it is seen to move too.
        List(30) { Thing(-150f + r.nextFloat() * 300, -12f - r.nextFloat() * 60, 3f + r.nextFloat() * 7, 4, r.nextInt(3)) }
}

/**
 * Plays a preset without a camera: a drawn landscape goes by exactly as the gimbal would turn past it, with all cuts and whips.
 * With [only] it shows that shot alone.
 */
@Composable
fun MotionView(preset: Preset, modifier: Modifier = Modifier, only: Int? = null, playing: Boolean = true) {
    val s = MaterialTheme.colorScheme
    val seconds = rememberSeconds(playing && decorativeMotion())
    val motions = remember(preset) { preset.shots.indices.map(preset::motion) }
    val places = remember(preset) { preset.shots.indices.map { things(it + preset.id.hashCode() % 1000) } }
    val turns = remember(preset) { preset.shots.indices.map { preset.turn + it * 47f } }
    val tints = turns.map { tint(it) }
    val mono = preset.look == Look.MONO
    Canvas(modifier.clipToBounds()) {
        var at = 0
        var t = seconds.floatValue
        if (only != null) { at = only; t %= preset.shown(only) } else { t %= preset.seconds; while (at < preset.shots.lastIndex && t >= preset.shown(at)) { t -= preset.shown(at); at++ } }
        val m = motions[at]
        val now = t * preset.shots[at].pace
        val c = tints[at]
        fun tone(color: Color) = if (mono) color.luminance().let { l -> Color(l, l, l) } else color
        val sky = lerp(c.container, s.surface, 0.25f)
        drawRect(Brush.verticalGradient(listOf(tone(sky), tone(lerp(c.container, c.strong, 0.25f)))))
        // The lens sees 62 degrees of the world.
        val deg = size.width / 62f
        val place = m.place(now)
        val speed = m.rate(now)
        // What moves fast is smeared, as on a real picture: drawn again and again along the way it makes in a moment.
        val smear = maxOf(abs(speed.yaw), abs(speed.pitch))
        val copies = if (smear > 30) 6 else 1
        for (k in 0 until copies) {
            val part = if (copies == 1) 0f else (k / (copies - 1f) - 0.5f) * 0.045f
            val dx = size.width / 2 - (place.yaw + speed.yaw * part) * deg
            val dy = size.height * 0.62f + (place.pitch + speed.pitch * part) * deg
            val alpha = if (copies == 1) 1f else 0.3f
            drawRect(tone(lerp(c.strong, s.surface, 0.35f)), Offset(0f, dy), Size(size.width, (size.height - dy + 200 * deg).coerceAtLeast(0f)), alpha = alpha)
            for (o in places[at]) {
                val x = dx + o.x * deg
                val w = o.size * deg
                if (x + w < 0 || x - w > size.width) continue
                val color = tone(when (o.tone) { 0 -> c.strong; 1 -> lerp(c.strong, c.onContainer, 0.45f); else -> lerp(c.strong, c.container, 0.4f) })
                val foot = dy - (o.y + 6f) * deg * 0.25f
                when (o.kind) {
                    0 -> drawRoundRect(color, Offset(x, foot - w * 1.7f), Size(w, w * 1.7f + 4 * deg), CornerRadius(w * 0.16f), alpha = alpha)
                    1 -> { drawRect(color, Offset(x - w * 0.06f, foot - w * 0.7f), Size(w * 0.12f, w * 0.8f), alpha = alpha); drawCircle(color, w * 0.5f, Offset(x, foot - w), alpha = alpha) }
                    2 -> drawPath(Path().apply { moveTo(x - w, foot + 3 * deg); quadraticTo(x, foot - w * 1.6f, x + w, foot + 3 * deg); close() }, color, alpha = alpha)
                    4 -> drawOval(color, Offset(x, dy - o.y * deg), Size(w, w * 0.3f), alpha = alpha * 0.45f)
                    else -> drawRoundRect(tone(s.surface), Offset(x, dy - o.y * deg), Size(w * 1.5f, w * 0.5f), CornerRadius(w * 0.25f), alpha = alpha * 0.7f)
                }
            }
        }
        // Where the cuts are.
        if (only == null) {
            var x = 0f
            preset.shots.indices.forEach { i ->
                val w = size.width * preset.shown(i) / preset.seconds
                val full = if (i < at) 1f else if (i == at) t / preset.shown(i) else 0f
                val h = 3.dp.toPx(); val gap = 1.5.dp.toPx(); val y = size.height - 9.dp.toPx()
                drawRoundRect(Color.White.copy(alpha = 0.4f), Offset(x + gap, y), Size(w - 2 * gap, h), CornerRadius(h))
                drawRoundRect(Color.White, Offset(x + gap, y), Size((w - 2 * gap) * full, h), CornerRadius(h))
                x += w
            }
        }
    }
}
