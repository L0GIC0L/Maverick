package com.l0gic0l.maverick.film

import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

/** How the pictures are colored. */
enum class Look(val label: String) { NATURAL("Natural"), WARM("Warm"), COOL("Cool"), VIVID("Vivid"), FADED("Faded"), MONO("Black and white") }

/** What the music feels like. */
enum class Mood(val label: String) { BRIGHT("Bright"), DRIVING("Driving"), CALM("Calm"), WIDE("Wide") }

/**
 * One shot of a preset: [hint] tells what to film, and it stays on the screen for [beats] of the music.
 * With a [pace] above 1 it is filmed for longer and runs faster.
 */
@Serializable
data class Shot(val title: String, val hint: String, val beats: Int, val yaw: Float = 0f, val pitch: Float = 0f, val exit: Whip? = null, val frame: Frame = Frame.START, val pace: Float = 1f)

/** A short film that only lacks its pictures. [turn] is how far round the color wheel its colors are from the theme's own. */
@Serializable
data class Preset(val id: String, val title: String, val about: String, val bpm: Int, val mood: Mood, val look: Look, val turn: Float, val shots: List<Shot>) {
    @Transient val seconds: Float = shots.sumOf { it.beats } * 60f / bpm

    /** Seconds that shot [i] is on the screen. */
    fun shown(i: Int): Float = shots[i].beats * 60f / bpm

    fun motion(i: Int): Motion = shots[i].let { Motion(shown(i) * it.pace, Way(it.yaw, it.pitch), shots.getOrNull(i - 1)?.exit, it.exit, it.frame) }
}

/** One of the presets that come with the app. */
fun preset(id: String): Preset? = PRESETS.firstOrNull { it.id == id }

/** All presets. Every cut falls on a beat, and shots that whip into each other glide the same way. */
val PRESETS = listOf(
    Preset("out-there", "Out There", "A day outside, one place whipping into the next", 100, Mood.BRIGHT, Look.VIVID, 0f, listOf(
        Shot("The view", "Somewhere wide, with sky in it", 6, yaw = 14f, exit = Whip.RIGHT),
        Shot("On the way", "Your friends walking, or the path ahead", 4, yaw = 8f, exit = Whip.RIGHT),
        Shot("Up close", "A leaf, a sign, a texture. Get near", 4, yaw = 6f, exit = Whip.UP),
        Shot("Look up", "Treetops, a tower or clouds", 4, pitch = 10f, exit = Whip.UP),
        Shot("Someone", "A face, or a person looking away", 4, pitch = 4f, exit = Whip.LEFT),
        Shot("The end of the day", "The light, or everyone together", 8, yaw = -18f, frame = Frame.END),
    )),
    Preset("city-rush", "City Rush", "Short, quick and never standing still", 124, Mood.DRIVING, Look.COOL, 60f, listOf(
        Shot("The street", "A long street or a crossing", 6, yaw = 10f, exit = Whip.RIGHT),
        Shot("Traffic", "Cars, trams or bikes going by", 4, yaw = 6f, exit = Whip.RIGHT),
        Shot("Neon", "A sign or a shop window", 4, yaw = 6f, exit = Whip.LEFT),
        Shot("Steps", "Feet on the pavement, held low", 4, yaw = -6f, exit = Whip.LEFT),
        Shot("Straight up", "A tall building from its foot", 4, yaw = -4f, exit = Whip.UP),
        Shot("From above", "The street from a bridge or a window", 4, pitch = 6f, exit = Whip.DOWN),
        Shot("The crowd", "People, all going somewhere", 4, pitch = -4f, exit = Whip.RIGHT),
        Shot("Your corner", "Where you stop at last", 8, yaw = 14f, frame = Frame.END),
    )),
    Preset("reveal", "The Reveal", "Four slow turns, each one uncovering something", 76, Mood.WIDE, Look.NATURAL, 110f, listOf(
        Shot("From the ground", "Frame the place. The gimbal starts at your feet and rises to it", 8, pitch = 45f, frame = Frame.END),
        Shot("From the side", "Frame the subject. The gimbal starts beside it", 6, yaw = 40f, frame = Frame.END),
        Shot("Past something", "Stand behind a wall or a tree, and frame what lies beyond", 6, yaw = -40f, frame = Frame.END),
        Shot("Into the sky", "Frame the subject. The gimbal leaves it for the sky", 8, pitch = 40f),
    )),
    Preset("slow-morning", "Slow Morning", "Quiet glides and plain cuts, for a home and small things", 72, Mood.CALM, Look.WARM, 165f, listOf(
        Shot("The window", "Light coming in", 6, yaw = 12f),
        Shot("The kettle", "Steam, a cup, hands at work", 6, yaw = -8f),
        Shot("On the table", "Breakfast from close by", 6, pitch = -10f, frame = Frame.END),
        Shot("Somebody", "Reading, stretching or half asleep", 6, yaw = 10f, frame = Frame.MIDDLE),
        Shot("Outside", "The street or the garden, from indoors", 6, pitch = 12f),
    )),
    Preset("at-the-table", "At the Table", "Something good is cooked, served and gone", 108, Mood.BRIGHT, Look.WARM, 200f, listOf(
        Shot("What goes in", "Everything laid out on the counter", 4, yaw = 12f, exit = Whip.RIGHT),
        Shot("The knife", "Chopping, from the side", 4, yaw = 5f, exit = Whip.RIGHT),
        Shot("The pan", "Sizzle and steam", 4, yaw = 5f, exit = Whip.DOWN),
        Shot("The plate", "Putting it on the plate", 4, pitch = -6f, exit = Whip.DOWN),
        Shot("The dish", "The finished thing, as near as it gets sharp", 6, pitch = -6f, exit = Whip.LEFT),
        Shot("First bite", "The face says it all", 6, yaw = -8f),
    )),
    Preset("on-the-road", "On the Road", "Leaving, speeding along and arriving", 112, Mood.DRIVING, Look.FADED, 250f, listOf(
        Shot("Packing", "Bags, keys, the door", 4, yaw = 10f, exit = Whip.RIGHT),
        Shot("Setting off", "The car, the train or the bike", 4, yaw = 8f, exit = Whip.RIGHT),
        Shot("Speeding along", "The road or the window. This one runs at four times the speed", 8, yaw = 30f, pace = 4f),
        Shot("A stop", "Coffee, or legs being stretched", 4, yaw = 6f, exit = Whip.UP),
        Shot("There", "The first sight of it", 8, pitch = 18f, frame = Frame.END),
    )),
    Preset("portrait", "Portrait", "One person, five ways to look at them", 84, Mood.CALM, Look.MONO, 300f, listOf(
        Shot("Coming into view", "Frame their face. The gimbal starts beside it", 6, yaw = 32f, frame = Frame.END),
        Shot("Hands", "What they do with them", 4, yaw = 6f),
        Shot("Head to toe", "Frame their face. The gimbal starts at their shoes", 6, pitch = 42f, frame = Frame.END),
        Shot("Around them", "Walk around them slowly, and keep them in the middle", 8),
        Shot("The look", "Straight into the lens", 6, yaw = 4f, frame = Frame.MIDDLE),
    )),
    Preset("round-the-house", "Round the House", "Every room whips into the next, always to the right", 116, Mood.BRIGHT, Look.NATURAL, 335f, listOf(
        Shot("The door", "The front of the house, or the door opening", 6, yaw = 10f, exit = Whip.RIGHT),
        Shot("First room", "Stand in the middle of it", 4, yaw = 14f, exit = Whip.RIGHT),
        Shot("Second room", "The same height, the same speed", 4, yaw = 14f, exit = Whip.RIGHT),
        Shot("A detail", "What you like best in here", 4, yaw = 6f, exit = Whip.RIGHT),
        Shot("Third room", "Once more from the middle", 4, yaw = 14f, exit = Whip.RIGHT),
        Shot("The best spot", "Where everybody ends up", 8, yaw = 20f, frame = Frame.END),
    )),
    Preset("cheers", "Cheers", "A party, from the first glass to the last dance", 120, Mood.BRIGHT, Look.VIVID, 30f, listOf(
        Shot("Before they come", "The table, the lights, the bottles", 6, yaw = 12f, exit = Whip.RIGHT),
        Shot("Hello", "The door opens, somebody is hugged", 4, yaw = 6f, exit = Whip.RIGHT),
        Shot("Glasses", "Filled, raised or clinking", 4, pitch = 5f, exit = Whip.UP),
        Shot("Lights", "A lamp, candles or fireworks", 4, pitch = 6f, exit = Whip.UP),
        Shot("Dancing", "Get in among them", 4, yaw = -6f, exit = Whip.LEFT),
        Shot("Laughing", "One face, or two", 4, yaw = -6f, exit = Whip.LEFT),
        Shot("Everyone", "All in one picture, however tight", 8, yaw = -14f, frame = Frame.END),
    )),
    Preset("live-tonight", "Live Tonight", "A concert: the wait, the stage and the crowd", 128, Mood.DRIVING, Look.VIVID, 85f, listOf(
        Shot("The line", "The entrance, the poster, the queue", 6, yaw = 12f, exit = Whip.RIGHT),
        Shot("The hall", "The room while it fills up", 4, yaw = 10f, exit = Whip.UP),
        Shot("The lights", "Frame the lamps above the stage", 4, pitch = 5f, exit = Whip.DOWN),
        Shot("The stage", "Whoever plays, as near as you can get", 6, pitch = -4f, exit = Whip.LEFT),
        Shot("Hands up", "The crowd from behind", 4, yaw = -6f, exit = Whip.LEFT),
        Shot("Your people", "Who you came with, singing", 4, yaw = -6f, exit = Whip.UP),
        Shot("The big one", "The song everybody waited for", 8, pitch = 14f),
    )),
    Preset("game-day", "Game Day", "A match, a race or a training, at its own speed", 126, Mood.DRIVING, Look.COOL, 140f, listOf(
        Shot("The ground", "The field, the court or the track, still empty", 6, yaw = 16f, exit = Whip.RIGHT),
        Shot("Getting ready", "Laces, a helmet, chalk on hands", 4, yaw = 5f),
        Shot("Warming up", "Stretching and jogging. This one runs at three times the speed", 6, yaw = 18f, pace = 3f),
        Shot("Go", "The start, held low", 4, yaw = 5f, exit = Whip.RIGHT),
        Shot("At full speed", "Stand at the side and let them come past", 4, yaw = 12f, exit = Whip.RIGHT),
        Shot("The effort", "A face that is working hard", 4, yaw = 5f),
        Shot("It is over", "Arms up, hands shaken, or flat on the ground", 8, yaw = -16f, frame = Frame.END),
    )),
    Preset("four-paws", "Four Paws", "A pet, mostly from its own height", 96, Mood.BRIGHT, Look.WARM, 225f, listOf(
        Shot("Who is there", "Frame the face. The gimbal starts beside it", 6, yaw = 30f, frame = Frame.END),
        Shot("Nose", "As near as it lets you", 4, yaw = 5f, exit = Whip.DOWN),
        Shot("Paws", "Held low, while it walks", 4, pitch = -4f, exit = Whip.RIGHT),
        Shot("Off it goes", "Running, jumping or chasing something", 6, yaw = 14f, exit = Whip.RIGHT),
        Shot("A treat", "Before, and just after", 4, yaw = 6f),
        Shot("Asleep", "Where it likes to be best. Come down to it slowly", 8, pitch = -14f, frame = Frame.END),
    )),
)
