package com.l0gic0l.maverick.film

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.SystemClock
import android.util.Range
import android.view.Surface
import androidx.camera.core.Camera as LensCamera
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.l0gic0l.maverick.data.Journal
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

/** The camera of the phone. */
class Camera(private val context: Context) {
    private var provider: ProcessCameraProvider? = null
    private var capture: VideoCapture<Recorder>? = null
    private var lens: LensCamera? = null

    /** Shows the camera in [view] for as long as [owner] is on the screen. */
    suspend fun open(owner: LifecycleOwner, view: PreviewView, front: Boolean) {
        val p = ProcessCameraProvider.awaitInstance(context)
        provider = p
        val wanted = if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
        val selector = if (p.hasCamera(wanted)) wanted else p.availableCameraInfos.firstOrNull()?.cameraSelector ?: throw Trouble("This phone has no camera that apps can use.")
        val quality = QualitySelector.fromOrderedList(listOf(Quality.FHD, Quality.HD, Quality.SD), FallbackStrategy.higherQualityOrLowerThan(Quality.SD))
        val turned = view.display?.rotation ?: Surface.ROTATION_0
        val video = VideoCapture.Builder(Recorder.Builder().setQualitySelector(quality).build()).setTargetRotation(turned)
            // An even pace, as pictures that take longer in the dark would make a turn stutter.
            .setTargetFrameRate(Range(30, 30)).build()
        val preview = Preview.Builder().setTargetRotation(turned).build().apply { surfaceProvider = view.surfaceProvider }
        p.unbindAll()
        lens = p.bindToLifecycle(owner, selector, preview, video)
        capture = video
    }

    /** The phone was turned. Recordings made from now on are upright. */
    fun turned(rotation: Int) { capture?.targetRotation = rotation }

    fun light(on: Boolean) { lens?.takeIf { it.cameraInfo.hasFlashUnit() }?.cameraControl?.enableTorch(on) }

    fun close() { provider?.unbindAll(); capture = null; lens = null }

    /** Records into [to], with sound if [sound] is wanted and allowed. */
    fun reel(to: File, sound: Boolean): Reel = object : Reel {
        private val started = CompletableDeferred<Unit>()
        private val ended = CompletableDeferred<String?>()
        private var recording: Recording? = null
        /** When the first picture was taken, as far as is known. Word of each picture comes a little late, so the earliest guess is the best. */
        private var first = Long.MAX_VALUE

        @SuppressLint("MissingPermission")
        override suspend fun start() {
            val video = capture ?: throw Trouble("The camera is not ready yet.")
            to.parentFile?.mkdirs()
            val mic = sound && ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
            recording = video.output.prepareRecording(context, FileOutputOptions.Builder(to).build()).apply { if (mic) withAudioEnabled() }.start(ContextCompat.getMainExecutor(context)) { e ->
                val length = e.recordingStats.recordedDurationNanos / 1_000_000
                if (e !is VideoRecordEvent.Finalize && length > 0) { first = minOf(first, SystemClock.elapsedRealtime() - length); started.complete(Unit) }
                if (e is VideoRecordEvent.Finalize) { ended.complete(if (e.hasError()) "error ${e.error}, ${e.cause}" else null); started.complete(Unit) }
            }
            withTimeoutOrNull(5_000) { started.await() } ?: throw Trouble("The camera does not deliver pictures.")
            if (ended.isCompleted) throw Trouble("The camera stopped by itself.")
        }

        override suspend fun stop(): Long {
            recording?.stop()
            val wrong = withTimeoutOrNull(10_000) { ended.await() ?: "" } ?: "it never ended"
            if (wrong.isNotEmpty()) { Journal.note("Camera", "Recording failed: $wrong"); to.delete(); throw Trouble("The recording could not be saved. Is there room left on the phone?") }
            return first
        }

        override fun drop() { recording?.close(); recording = null; to.delete() }
    }
}
