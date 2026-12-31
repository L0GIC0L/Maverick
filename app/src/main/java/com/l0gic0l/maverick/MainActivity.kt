package com.l0gic0l.maverick

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.ui.platform.createLifecycleAwareWindowRecomposer
import com.l0gic0l.maverick.ui.AppModel
import com.l0gic0l.maverick.ui.Shell
import com.l0gic0l.maverick.ui.motion.AnimationSpeed

class MainActivity : ComponentActivity() {
    private val model by viewModels<AppModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        AnimationSpeed.refresh(this)
        // The same recomposer setContent would make, except that animations run at the app's own speed.
        setContent(parent = window.decorView.createLifecycleAwareWindowRecomposer(AnimationSpeed, lifecycle)) { Shell(model) }
    }

    override fun onStart() {
        super.onStart()
        AnimationSpeed.refresh(this)
        MaverickApp.of(this).gimbal.wake()
    }

    override fun onStop() {
        super.onStop()
        // Another app may want the gimbal, and only one can have it.
        if (!isChangingConfigurations) MaverickApp.of(this).gimbal.close()
    }
}
