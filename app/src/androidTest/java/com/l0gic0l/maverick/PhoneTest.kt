package com.l0gic0l.maverick

import android.Manifest
import android.media.MediaMetadataRetriever
import android.os.ParcelFileDescriptor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Whether the camera records a shot that the app then keeps. */
@RunWith(AndroidJUnit4::class)
class PhoneTest {
    private val tools = InstrumentationRegistry.getInstrumentation()
    private val app = MaverickApp.of(tools.targetContext)

    // UiAutomation only grants by itself from Android 9 on. The answer is read to its end, as the command is done then.
    init { ParcelFileDescriptor.AutoCloseInputStream(tools.uiAutomation.executeShellCommand("pm grant ${tools.targetContext.packageName} ${Manifest.permission.CAMERA}")).use { it.readBytes() } }
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun theCameraShootsAShot() {
        rule.onNodeWithText("Out There").performScrollTo().performClick()
        rule.waitUntil(20_000) { rule.onAllNodes(hasText("Start this film")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("Start this film").performClick()
        val start = hasText("Shoot \u201CThe view\u201D")
        rule.waitUntil(20_000) { rule.onAllNodes(start).fetchSemanticsNodes().isNotEmpty() }
        rule.onNode(start).performClick()
        rule.waitUntil(30_000) { rule.onAllNodes(hasContentDescription("Shoot")).fetchSemanticsNodes().isNotEmpty() }
        // The camera takes a while to open, and a slow machine longer.
        Thread.sleep(10_000)
        rule.onNodeWithContentDescription("Shoot").performClick()
        rule.waitUntil(90_000) { rule.onAllNodes(hasText("Keep it")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("Keep it").performClick()
        rule.waitUntil(20_000) { app.films.state.value.firstOrNull()?.takes?.isNotEmpty() == true }
        val film = app.films.state.value.first()
        val take = film.takes.getValue(0)
        assertEquals((film.plan.motion(0).clip * 1000).toDouble(), (take.to - take.from).toDouble(), 2.0)
        val length = look(app.films.file(film, take.file)) { it.number(MediaMetadataRetriever.METADATA_KEY_DURATION) }
        assertTrue("the cut at ${take.to} ms lies in a recording of $length ms", length >= take.to - 100)
        rule.waitUntil(20_000) { rule.onAllNodes(hasText("On the way")).fetchSemanticsNodes().isNotEmpty() }
    }
}
