package com.l0gic0l.maverick.ui.settings

import android.os.Build
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Article
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.l0gic0l.maverick.BuildConfig
import com.l0gic0l.maverick.data.*
import com.l0gic0l.maverick.ui.AppModel
import kotlin.math.roundToInt

/** One setting. The search looks through [title] and [words]. */
internal class SettingRow(val title: String, val words: String, val content: @Composable () -> Unit)

internal class SettingGroup(val title: String?, val rows: List<SettingRow>)

/** One page of Settings. [turn] is how far round the color wheel its colors are from the theme's own. */
internal class SettingPage(val id: String, val title: String, val icon: ImageVector, val turn: Float, val groups: List<SettingGroup>)

/** What rows ask of the screen they are on. */
internal class SettingsActions(val reset: () -> Unit = {}, val browse: (String) -> Unit = {})

private class Rows(private val change: (UiPrefs.() -> UiPrefs) -> Unit) {
    val list = mutableListOf<SettingRow>()

    fun row(title: String, words: String = "", content: @Composable () -> Unit) { list += SettingRow(title, words, content) }
    /** [about] is for the search; only what a person must know before a touch is [said] below the title. */
    fun switch(title: String, about: String?, icon: ImageVector, on: Boolean, enabled: Boolean = true, said: String? = null, set: UiPrefs.(Boolean) -> UiPrefs) = row(title, about.orEmpty() + said.orEmpty()) { SwitchRow(title, said, icon, on, enabled) { v -> change { set(v) } } }
    fun <T> pick(title: String, about: String?, icon: ImageVector, options: List<T>, now: T, label: (T) -> String, said: String? = null, set: UiPrefs.(T) -> UiPrefs) =
        row(title, about.orEmpty() + " " + options.joinToString(" ", transform = label)) { ChoiceRow(title, said, icon, options.map(label), options.indexOf(now)) { i -> change { set(options[i]) } } }
    fun action(title: String, about: String?, icon: ImageVector, onClick: () -> Unit) = row(title, about.orEmpty()) { ActionRow(title, about, icon, onClick) }
}
/** Everything that can be set, by page. */
internal fun settingsPages(p: UiPrefs, model: AppModel, act: SettingsActions = SettingsActions()): List<SettingPage> {
    fun group(title: String?, rows: Rows.() -> Unit) = SettingGroup(title, Rows(model::change).apply(rows).list)
    val new = Build.VERSION.SDK_INT >= 31
    return listOf(
        SettingPage("filming", "Filming", Icons.Rounded.Videocam, 0f, listOf(group(null) {
            pick("Countdown", "Timer, seconds before a shot", Icons.Rounded.Timer, listOf(0, 3, 5, 10), p.countdown, { if (it == 0) "Off" else "$it s" }) { copy(countdown = it) }
            switch("Grid", "Thirds, lines over the picture", Icons.Rounded.Grid3x3, p.grid) { copy(grid = it) }
            switch("Films go to the gallery", "Export, save, Movies", Icons.Rounded.SaveAlt, p.export && Build.VERSION.SDK_INT >= 29, Build.VERSION.SDK_INT >= 29, if (Build.VERSION.SDK_INT >= 29) "Each one to Movies/Maverick" else "Needs Android 10") { copy(export = it) }
        })),
        SettingPage("gimbal", "Gimbal", Icons.Rounded.ControlCamera, 60f, listOf(group(null) {
            row("Delay", "Latency, late, early, timing, lag") {
                Column {
                    RowFrame("Delay", "How long the gimbal takes to follow. The check on the Gimbal page measures it.", Icons.Rounded.Timelapse) { Text("${p.late} ms", fontWeight = FontWeight.Bold) }
                    Slider(p.late.toFloat(), { v -> model.change { copy(late = (v / 10).roundToInt() * 10) } }, Modifier.padding(start = 18.dp, end = 18.dp, bottom = 8.dp).semantics { contentDescription = "Delay" }, valueRange = 0f..600f)
                }
            }
            switch("Pan the other way", "Reverse left and right, invert", Icons.Rounded.SwapHoriz, p.flipPan) { copy(flipPan = it) }
            switch("Tilt the other way", "Reverse up and down, invert", Icons.Rounded.SwapVert, p.flipTilt) { copy(flipTilt = it) }
            if (p.gimbal != null) action("Forget ${p.gimbalName ?: "the gimbal"}", "To use another one", Icons.Rounded.BluetoothDisabled) { model.app.gimbal.forget() }
        })),
        SettingPage("look", "Look", Icons.Rounded.Palette, 270f, listOf(
            group("Colors") {
                pick("Theme", null, Icons.Rounded.Brightness4, ThemeMode.entries, p.theme, { it.name.lowercase().replaceFirstChar(Char::uppercase) }) { copy(theme = it) }
                switch("Colors from the wallpaper", null, Icons.Rounded.Wallpaper, p.dynamicColor, new, if (new) null else "Needs Android 12") { copy(dynamicColor = it) }
                row("Accent color", AccentColor.entries.joinToString(" ") { it.label }) { AccentRow(p.accent, p.customHue, !p.dynamicColor || !new, { v -> model.change { copy(accent = v, customHue = if (v == AccentColor.CUSTOM && accent != AccentColor.CUSTOM) accentHue else customHue) } }) { v -> model.change { copy(customHue = v) } } }
                pick("Palette", null, Icons.Rounded.ColorLens, PaletteStyle.entries, p.palette, { it.label }) { copy(palette = it) }
                switch("Pure black", "In the dark theme", Icons.Rounded.InvertColors, p.pureBlack) { copy(pureBlack = it) }
                pick("Contrast", null, Icons.Rounded.Contrast, Contrast.entries, p.contrast, { it.label }) { copy(contrast = it) }
            },
            group("Shapes") {
                pick("Corners", null, Icons.Rounded.RoundedCorner, Corners.entries, p.corners, { it.label }) { copy(corners = it) }
                pick("Icon shapes", "Badges", Icons.Rounded.Category, IconShape.entries, p.iconShape, { it.label }) { copy(iconShape = it) }
                pick("Background", "What drifts behind the films", Icons.Rounded.BlurOn, Backdrop.entries, p.backdrop, { it.label }) { copy(backdrop = it) }
            },
        )),
        SettingPage("motion", "Motion and touch", Icons.Rounded.Animation, 305f, listOf(group(null) {
            pick("Springs", "Style", Icons.Rounded.Animation, MotionStyle.entries, p.motion, { it.label }) { copy(motion = it) }
            pick("Pace", "Speed", Icons.Rounded.Speed, MotionSpeed.entries, p.motionSpeed, { it.label }) { copy(motionSpeed = it) }
            pick("Pages open", null, Icons.Rounded.Slideshow, ScreenTransition.entries, p.transition, { it.label }) { copy(transition = it) }
            switch("Reduce motion", "Nothing moves by itself", Icons.Rounded.MotionPhotosOff, p.reduceMotion) { copy(reduceMotion = it) }
            pick("Vibration", null, Icons.Rounded.Vibration, HapticStrength.entries, p.haptics, { it.label }) { copy(haptics = it) }
        })),
        SettingPage("about", "About", Icons.Rounded.Info, 15f, listOf(group(null) {
            action("Maverick ${BuildConfig.VERSION_NAME}", "GPL 3. No server, no account, no tracking. Not made or approved by DJI.", Icons.Rounded.Code) { act.browse("https://github.com/L0GIC0L/Maverick") }
            action("rea-osmo-mobile-3", "Speaks the language of the gimbal. By Akshat Nerella, MIT.", Icons.Rounded.ControlCamera) { act.browse("https://github.com/akshatnerella/rea-osmo-mobile-3") }
            action("Share the log", "What the app did and what went wrong", Icons.AutoMirrored.Rounded.Article) { model.shareLog() }
            action("Reset settings", null, Icons.Rounded.RestartAlt, act.reset)
        })),
    )
}
