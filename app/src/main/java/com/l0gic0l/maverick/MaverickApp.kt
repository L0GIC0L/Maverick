package com.l0gic0l.maverick

import android.app.Application
import android.content.Context
import com.l0gic0l.maverick.data.Journal
import com.l0gic0l.maverick.data.Prefs
import com.l0gic0l.maverick.film.Films
import com.l0gic0l.maverick.film.OwnPresets
import com.l0gic0l.maverick.film.Studio
import com.l0gic0l.maverick.gimbal.Gimbal
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Holds what there is one of in the app. */
class MaverickApp : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val prefs by lazy { Prefs(File(filesDir, "settings.json")) }
    val films by lazy { Films(File(filesDir, "films")) }
    val presets by lazy { OwnPresets(File(filesDir, "presets.json")) }
    val studio by lazy { Studio(this) }
    val gimbal by lazy { Gimbal(this, prefs, scope) }

    override fun onCreate() {
        super.onCreate()
        Journal.open(File(filesDir, "log"))
    }

    companion object { fun of(context: Context) = context.applicationContext as MaverickApp }
}
