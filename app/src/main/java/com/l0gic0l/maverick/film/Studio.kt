package com.l0gic0l.maverick.film

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.media3.common.C
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.OverlaySettings
import androidx.media3.common.audio.SpeedProvider
import androidx.media3.common.util.Size
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.Contrast
import androidx.media3.effect.HslAdjustment
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.RgbAdjustment
import androidx.media3.effect.RgbFilter
import androidx.media3.effect.RgbMatrix
import androidx.media3.effect.StaticOverlaySettings
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.l0gic0l.maverick.data.Journal
import java.io.File
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/** Puts the shots of a film together with the encoders of the phone. */
class Studio(private val context: Context) {
    /** Cuts the takes of [film], found by [file], to the beat, colors them, and adds the music and the title. */
    suspend fun make(film: Film, file: (String) -> File, to: File, onPart: (Float) -> Unit) {
        val plan = film.plan
        val scene = film.sound != Sound.MUSIC
        val shots = plan.shots.mapIndexed { i, shot ->
            val take = film.takes[i] ?: throw Trouble("The shot \u201C${shot.title}\u201D is missing.")
            val piece = MediaItem.ClippingConfiguration.Builder().setStartPositionMs(take.from).setEndPositionMs(take.to).build()
            val fit = Presentation.createForWidthAndHeight(film.format.width, film.format.height, Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP)
            EditedMediaItem.Builder(MediaItem.Builder().setUri(file(take.file).toUri()).setClippingConfiguration(piece).build())
                .setRemoveAudio(!scene)
                .setEffects(Effects(emptyList(), listOf<Effect>(fit) + effects(film.colors)))
                .apply { if (shot.pace != 1f) setSpeed(object : SpeedProvider { override fun getSpeed(timeUs: Long) = shot.pace; override fun getNextSpeedChangeTimeUs(timeUs: Long) = C.TIME_UNSET }) }
                .build()
        }
        val music = File(context.cacheDir, "music.wav")
        try {
            val sequences = mutableListOf(if (scene) EditedMediaItemSequence.withAudioAndVideoFrom(shots) else EditedMediaItemSequence.withVideoFrom(shots))
            if (film.sound != Sound.SCENE) {
                withContext(Dispatchers.Default) { Tune.write(Tune.make(film.music, plan.bpm, plan.shots.sumOf { it.beats }), music, if (scene) 0.45f else 1f) }
                sequences += EditedMediaItemSequence.withAudioFrom(listOf(EditedMediaItem.Builder(MediaItem.fromUri(music.toUri())).setRemoveVideo(true).build()))
            }
            val over = listOfNotNull<Effect>(Curtain((plan.seconds * 1_000_000).toLong()), film.title.trim().takeIf { it.isNotEmpty() }?.let { OverlayEffect(listOf(Title(it, 60_000_000L / plan.bpm))) })
            val all = Composition.Builder(sequences).setEffects(Effects(emptyList(), over))
            // Many phones film in HDR, and its pictures cannot stand beside others before they are brought down to them.
            if (Build.VERSION.SDK_INT >= 29 && film.takes.values.any { it.whole > 0 }) all.setHdrMode(Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL)
            export(all.build(), to, onPart)
        } finally { music.delete() }
    }

    private fun effects(look: Look): List<Effect> = when (look) {
        Look.NATURAL -> emptyList()
        Look.WARM -> listOf(RgbAdjustment.Builder().setRedScale(1.07f).setBlueScale(0.89f).build(), HslAdjustment.Builder().adjustSaturation(8f).build())
        Look.COOL -> listOf(RgbAdjustment.Builder().setRedScale(0.93f).setBlueScale(1.08f).build(), Contrast(0.1f))
        Look.VIVID -> listOf(HslAdjustment.Builder().adjustSaturation(22f).build(), Contrast(0.06f))
        Look.FADED -> listOf(HslAdjustment.Builder().adjustSaturation(-28f).build(), RgbAdjustment.Builder().setRedScale(1.04f).setBlueScale(0.94f).build(), Contrast(-0.12f))
        Look.MONO -> listOf(RgbFilter.createGrayscaleFilter(), Contrast(0.12f))
    }

    private suspend fun export(what: Composition, to: File, onPart: (Float) -> Unit) = withContext(Dispatchers.Main) {
        to.parentFile?.mkdirs()
        val draft = File(to.parentFile, "${to.name}.draft")
        coroutineScope {
            // Media3 gives up after a few seconds without a new picture, which a slow or busy phone can need.
            val transformer = Transformer.Builder(context).setVideoMimeType(MimeTypes.VIDEO_H264).setAudioMimeType(MimeTypes.AUDIO_AAC).setMaxDelayBetweenMuxerSamplesMs(120_000).build()
            val watch = launch { val p = ProgressHolder(); while (true) { if (transformer.getProgress(p) == Transformer.PROGRESS_STATE_AVAILABLE) onPart(p.progress / 100f); delay(200) } }
            try {
                suspendCancellableCoroutine { c ->
                    transformer.addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) { if (c.isActive) c.resume(Unit) }
                        override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                            Journal.note("Studio", "Export failed: ${exportException.errorCodeName} $exportException, ${exportException.cause}")
                            if (c.isActive) c.resumeWithException(Trouble("The film could not be put together on this phone. The log in Settings says why.", exportException))
                        }
                    })
                    c.invokeOnCancellation { ContextCompat.getMainExecutor(context).execute { transformer.cancel() } }
                    transformer.start(what, draft.path)
                }
                to.delete()
                if (!draft.renameTo(to)) throw Trouble("There is no room left on this phone.")
            } finally {
                watch.cancel()
                draft.delete()
            }
        }
    }

    /** Copies the video [from] somewhere on the phone to [to], for a shot that needs [need] ms. */
    suspend fun bring(from: Uri, to: File, need: Long): Take = withContext(Dispatchers.IO) {
        val m = MediaMetadataRetriever()
        val whole = try {
            m.setDataSource(context, from)
            if (m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO) == null) throw Trouble("There are no moving pictures in this file.")
            m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0
        } catch (e: RuntimeException) { throw Trouble("This phone cannot read that video.", e) } finally { m.release() }
        if (whole < need) throw Trouble("This clip is too short: it has %.1f s, and the shot needs %.1f s.".format(whole / 1000f, need / 1000f))
        try {
            to.parentFile?.mkdirs()
            (context.contentResolver.openInputStream(from) ?: throw IOException("No stream")).use { i -> to.outputStream().use { i.copyTo(it) } }
        } catch (e: Exception) { to.delete(); if (e is IOException || e is SecurityException) throw Trouble("The clip could not be copied. Is there room left on the phone?", e); throw e }
        Take.middle(to.name, whole, need)
    }

    /** A picture out of [video] at [ms]. */
    suspend fun picture(video: File, ms: Long, width: Int = 480): Bitmap? = withContext(Dispatchers.IO) {
        val m = MediaMetadataRetriever()
        try { m.setDataSource(video.path); m.getFrameAtTime(ms * 1000)?.let { b -> if (b.width <= width) b else Bitmap.createScaledBitmap(b, width, b.height * width / b.width, true) } } catch (_: RuntimeException) { null } finally { m.release() }
    }

    /** Puts a copy of [video] into the gallery, under Movies/Maverick. */
    suspend fun publish(video: File, title: String) = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT < 29) throw Trouble("This needs Android 10. Share the film instead.")
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, "$title.mp4"); put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/Maverick"); put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values) ?: throw Trouble("The gallery does not take the film.")
        try {
            (resolver.openOutputStream(uri) ?: throw IOException("No stream")).use { o -> video.inputStream().use { it.copyTo(o) } }
            resolver.update(uri, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null)
        } catch (e: IOException) { resolver.delete(uri, null, null); throw Trouble("There is no room left on this phone.", e) }
        Unit
    }
}

/** Opens a film out of the dark and closes it again. */
private class Curtain(private val length: Long) : RgbMatrix {
    override fun getMatrix(presentationTimeUs: Long, useHdr: Boolean): FloatArray {
        val v = minOf(presentationTimeUs / 400_000f, (length - presentationTimeUs) / 900_000f, 1f).coerceAtLeast(0f)
        return floatArrayOf(v, 0f, 0f, 0f, 0f, v, 0f, 0f, 0f, 0f, v, 0f, 0f, 0f, 0f, 1f)
    }
}

/** The name of the film in the middle of the picture, for the first four beats of [beat] microseconds. */
private class Title(private val words: String, private val beat: Long) : BitmapOverlay() {
    private var sheet: Bitmap? = null
    private var size = Size(16, 16)

    override fun configure(videoSize: Size) { super.configure(videoSize); size = videoSize; sheet = null }

    override fun getBitmap(presentationTimeUs: Long): Bitmap = sheet ?: Bitmap.createBitmap(size.width, size.height, Bitmap.Config.ARGB_8888).also { draw(Canvas(it), words, size.width, size.height); sheet = it }

    override fun getOverlaySettings(presentationTimeUs: Long): OverlaySettings {
        val t = presentationTimeUs.toFloat() / beat
        return StaticOverlaySettings.Builder().setAlphaScale(minOf((t - 0.5f) / 0.5f, (4 - t) / 0.7f).coerceIn(0f, 1f)).build()
    }

    private fun draw(to: Canvas, words: String, width: Int, height: Int) {
        val room = (width * 0.84f).toInt()
        var letter = minOf(width, height) * 0.15f
        fun lay() = StaticLayout.Builder.obtain(words, 0, words.length, TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = letter; typeface = Typeface.create("sans-serif-black", Typeface.NORMAL); color = Color.WHITE; setShadowLayer(letter * 0.2f, 0f, letter * 0.04f, 0x99000000.toInt()) }, room).setAlignment(Layout.Alignment.ALIGN_CENTER).build()
        var laid = lay()
        while (laid.height > height * 0.6f && letter > 8) { letter *= 0.85f; laid = lay() }
        to.translate((width - room) / 2f, (height - laid.height) / 2f)
        laid.draw(to)
    }
}
