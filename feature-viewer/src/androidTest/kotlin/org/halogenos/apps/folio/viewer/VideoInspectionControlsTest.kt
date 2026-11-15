// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.viewer

import android.os.SystemClock
import android.view.KeyEvent
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.test.platform.app.InstrumentationRegistry
import org.halogenos.apps.folio.core.video.FrameStep
import org.halogenos.apps.folio.inspection.FrameSteps
import org.halogenos.apps.folio.ui.R as UiR
import org.halogenos.apps.folio.ui.controls.FrameStepButton
import org.halogenos.apps.folio.ui.controls.holdSpeed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

private sealed interface StepEvent {
    data class Stepped(val step: FrameStep) : StepEvent

    data class Held(val step: FrameStep) : StepEvent

    data object Ended : StepEvent
}

class VideoInspectionControlsTest {
    @get:Rule val compose = createComposeRule()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val events = mutableListOf<StepEvent>()
    private var enabled by mutableStateOf(true)
    private val steps = object : FrameSteps {
        override fun step(step: FrameStep) {
            events += StepEvent.Stepped(step)
        }

        override fun hold(step: FrameStep) {
            events += StepEvent.Held(step)
        }

        override fun endHold() {
            events += StepEvent.Ended
        }
    }

    private val next: SemanticsNodeInteraction
        get() = compose.onNodeWithContentDescription(targetContext.getString(UiR.string.next_frame))

    private val previous: SemanticsNodeInteraction
        get() = compose.onNodeWithContentDescription(targetContext.getString(UiR.string.previous_frame))

    @Test
    fun aTapStepsOnceWithoutAHold() {
        show()
        next.performClick()
        assertEquals(listOf(StepEvent.Stepped(FrameStep.NEXT)), observed())
    }

    @Test
    fun aLongPressHoldsUntilTheFingerLifts() {
        show()
        next.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(longPressMillis)
        assertEquals(listOf(StepEvent.Held(FrameStep.NEXT)), observed())
        next.performTouchInput { up() }
        compose.runOnIdle { assertEquals(listOf(StepEvent.Held(FrameStep.NEXT), StepEvent.Ended), events) }
    }

    @Test
    fun theAccessibilityLongClickHoldsWithItsOwnLabel() {
        show()
        val label = previous.fetchSemanticsNode().config[SemanticsActions.OnLongClick].label
        val speed = targetContext.resources.configuration.locales[0].holdSpeed
        assertEquals(targetContext.getString(UiR.string.hold_backward, speed), label)
        previous.performSemanticsAction(SemanticsActions.OnLongClick)
        assertEquals(listOf(StepEvent.Held(FrameStep.PREVIOUS)), observed())
    }

    @Test
    fun aKeyPressStepsAndARepeatedKeyHoldsUntilItIsReleased() {
        show()
        focus(next)
        val press = SystemClock.uptimeMillis()
        key(press, KeyEvent.ACTION_DOWN)
        key(press, KeyEvent.ACTION_UP)
        val hold = SystemClock.uptimeMillis()
        key(hold, KeyEvent.ACTION_DOWN)
        key(hold, KeyEvent.ACTION_DOWN, repeats = 1)
        key(hold, KeyEvent.ACTION_UP)
        val expected = listOf(StepEvent.Stepped(FrameStep.NEXT), StepEvent.Held(FrameStep.NEXT), StepEvent.Ended)
        compose.runOnIdle { assertEquals(expected, events) }
    }

    @Test
    fun losingFocusEndsAKeyboardHold() {
        show()
        focus(next)
        val hold = SystemClock.uptimeMillis()
        key(hold, KeyEvent.ACTION_DOWN)
        key(hold, KeyEvent.ACTION_DOWN, repeats = 1)
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_TAB)
        key(hold, KeyEvent.ACTION_UP)
        compose.runOnIdle { assertEquals(listOf(StepEvent.Held(FrameStep.NEXT), StepEvent.Ended), events) }
    }

    @Test
    fun aDisabledButtonNeitherStepsNorHolds() {
        enabled = false
        show()
        assertTrue(SemanticsProperties.Disabled in next.fetchSemanticsNode().config)
        next.performClick()
        next.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(longPressMillis)
        next.performTouchInput { up() }
        assertEquals(emptyList<StepEvent>(), observed())
    }

    private fun show() {
        compose.setContent {
            MaterialTheme {
                Row {
                    StepButton(FrameStep.NEXT)
                    StepButton(FrameStep.PREVIOUS)
                }
            }
        }
    }

    @Composable
    private fun StepButton(step: FrameStep) =
        FrameStepButton(step, steps, enabled, holding = false, size = chromeButtonSize, tint = chromeTint(enabled))

    private fun observed(): List<StepEvent> = compose.runOnIdle { events.filter { it != StepEvent.Ended } }

    private fun focus(button: SemanticsNodeInteraction) {
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_TAB)
        button.performSemanticsAction(SemanticsActions.RequestFocus)
        compose.waitForIdle()
    }

    private fun key(downTime: Long, action: Int, repeats: Int = 0) {
        instrumentation.sendKeySync(
            KeyEvent(downTime, SystemClock.uptimeMillis(), action, KeyEvent.KEYCODE_SPACE, repeats),
        )
        compose.waitForIdle()
    }
}
