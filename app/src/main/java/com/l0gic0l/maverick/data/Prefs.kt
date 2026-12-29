package com.l0gic0l.maverick.data

import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import com.l0gic0l.maverick.film.Format
import com.l0gic0l.maverick.film.Sound
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

val AppJson = Json { ignoreUnknownKeys = true; encodeDefaults = false; coerceInputValues = true }

/** Everything that is set in Settings. */
@Serializable
data class UiPrefs(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val pureBlack: Boolean = false,
    val accent: AccentColor = AccentColor.PURPLE,
    val customHue: Float = 50f,
    val palette: PaletteStyle = PaletteStyle.VIBRANT,
    val contrast: Contrast = Contrast.NORMAL,
    val corners: Corners = Corners.ROUND,
    val iconShape: IconShape = IconShape.MIXED,
    val backdrop: Backdrop = Backdrop.SHAPES,
    val motion: MotionStyle = MotionStyle.BOUNCY,
    val motionSpeed: MotionSpeed = MotionSpeed.NORMAL,
    val transition: ScreenTransition = ScreenTransition.GROW,
    val reduceMotion: Boolean = false,
    val haptics: HapticStrength = HapticStrength.LIGHT,

    /** The gimbal of last time, by its Bluetooth address. */
    val gimbal: String? = null,
    val gimbalName: String? = null,
    val flipPan: Boolean = false,
    val flipTilt: Boolean = false,
    /** How long the gimbal takes to follow a command, in ms, as measured by the check. */
    val late: Int = 150,
    /** The check has seen the gimbal move. */
    val checked: Boolean = false,
    /** Degrees per second at the edge of the joystick. */
    val stick: Int = 40,

    val countdown: Int = 3,
    val grid: Boolean = true,
    val format: Format = Format.WIDE,
    val sound: Sound = Sound.MUSIC,
    /** Finished films go to the gallery by themselves. */
    val export: Boolean = true,
) {
    val accentHue: Float get() = if (accent == AccentColor.CUSTOM) customHue else accent.hueShift
}

/** A file with JSON in it that is either the old one or the new one, never half of one. */
fun File.replaceText(text: String) {
    parentFile?.mkdirs()
    val draft = File(parentFile, "$name.new")
    draft.writeText(text)
    if (!draft.renameTo(this)) { delete(); draft.renameTo(this) }
}

/** What the person has chosen, in [file]. */
class Prefs(private val file: File) {
    private val all = MutableStateFlow(runCatching { AppJson.decodeFromString(UiPrefs.serializer(), file.readText()) }.getOrDefault(UiPrefs()))
    val state: StateFlow<UiPrefs> = all.asStateFlow()
    val now: UiPrefs get() = all.value

    init { save() }

    fun change(f: UiPrefs.() -> UiPrefs) { all.update { it.f() }; save() }

    private fun save() { runCatching { file.replaceText(AppJson.encodeToString(UiPrefs.serializer(), now)) } }
}
