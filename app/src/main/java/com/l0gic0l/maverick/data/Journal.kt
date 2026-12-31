package com.l0gic0l.maverick.data

import android.os.Build
import android.util.Log
import com.l0gic0l.maverick.BuildConfig
import java.io.File
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/** What the app did and what went wrong, in two files on the phone. Nobody gets them unless the person hands them on. */
object Journal {
    private const val MOST = 512 * 1024
    private var file: File? = null

    /** Starts writing into [folder], and notes what ends the app from then on. */
    fun open(folder: File) {
        if (file != null) return
        file = File(folder.apply { mkdirs() }, "app.log")
        note("App", "Started, ${BuildConfig.VERSION_NAME}, Android ${Build.VERSION.RELEASE}, ${Build.MANUFACTURER} ${Build.MODEL}")
        val next = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e -> note("Crash", Log.getStackTraceString(e)); next?.uncaughtException(t, e) }
    }

    @Synchronized fun note(tag: String, words: String) {
        Log.i(tag, words)
        val f = file ?: return
        runCatching {
            if (f.length() > MOST) f.renameTo(File(f.parentFile, "app.old.log"))
            f.appendText("${LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS)} $tag: $words\n")
        }
    }

    @Synchronized fun text(): String = file?.let { f -> listOf(File(f.parentFile, "app.old.log"), f).filter { it.exists() }.joinToString("") { it.readText() } }.orEmpty()
}
