// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.photoeditor

import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import java.text.NumberFormat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.halogenos.apps.folio.edit.history.EditHistory
import org.halogenos.apps.folio.edit.tone.Adjustment
import org.halogenos.apps.folio.ui.R as UiR
import org.halogenos.apps.folio.ui.controls.ruler.AdjustmentRuler
import org.halogenos.apps.folio.ui.extensions.org.halogenos.apps.folio.edit.tone.scale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

private const val SCRUB_START = -80f

@OptIn(ExperimentalTestApi::class)
class AdjustmentRulerTest {
    @get:Rule val compose = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val brightness = context.getString(UiR.string.editor_brightness)

    @Test
    fun restoredValuesBetweenStepsAreShownAndHalfStepsMatchTheNumber() {
        val value = mutableIntStateOf(1_375)
        val label = context.getString(UiR.string.editor_sharpness)
        show(Adjustment.SHARPNESS, label, value = { value.intValue }, onValueChange = { value.intValue = it })
        val ruler = compose.onNodeWithContentDescription(label)
        assertEquals(number(13.75), ruler.stateDescription())
        compose.runOnIdle { assertEquals(1_375, value.intValue) }
        ruler.performSemanticsAction(SemanticsActions.SetProgress) { it(14f) }
        ruler.performSemanticsAction(SemanticsActions.RequestFocus) { it() }
        ruler.performKeyInput { pressKey(Key.DirectionLeft) }
        assertEquals(number(13.5), ruler.stateDescription())
        compose.runOnIdle { assertEquals(1_350, value.intValue) }
        ruler.performTouchInput {
            down(center)
            moveBy(Offset(SCRUB_START, 0f))
        }
        val previous = compose.runOnIdle { value.intValue }
        ruler.performTouchInput { moveBy(Offset(-with(compose.density) { 8.dp.toPx() }, 0f)) }
        compose.runOnIdle { assertEquals(50, value.intValue - previous) }
        ruler.performTouchInput { up() }
    }

    @Test
    fun tickHapticsFollowAcceptedChangesAndStopAtTheBound() {
        val value = mutableIntStateOf(0)
        val haptics = mutableListOf<Int>()
        val changes = mutableListOf<Int>()
        val view = object : View(context) {
            override fun performHapticFeedback(feedbackConstant: Int): Boolean {
                haptics += feedbackConstant
                return true
            }
        }
        compose.setContent {
            CompositionLocalProvider(LocalView provides view) {
                MaterialTheme {
                    AdjustmentRuler(
                        key = Adjustment.BRIGHTNESS,
                        value = value.intValue,
                        scale = Adjustment.BRIGHTNESS.scale,
                        label = brightness,
                        enabled = true,
                        onValueChange = { next ->
                            changes += next
                            value.intValue = next
                        },
                        onGestureStart = null,
                        modifier = Modifier.width(320.dp),
                    )
                }
            }
        }
        val ruler = compose.onNodeWithContentDescription(brightness)
        compose.runOnIdle { value.intValue = 1_000 }
        compose.runOnIdle { assertTrue(haptics.isEmpty()) }
        ruler.performTouchInput {
            down(center)
            moveBy(Offset(SCRUB_START, 0f))
        }
        repeat(8) { ruler.performTouchInput { moveBy(Offset(-1f, 0f)) } }
        ruler.performTouchInput { up() }
        compose.runOnIdle {
            assertTrue(changes.isNotEmpty())
            assertEquals(changes.size, haptics.size)
            assertTrue(changes.zipWithNext().all { (first, second) -> first != second })
            assertTrue(haptics.all { it == HapticFeedbackConstants.SEGMENT_TICK })
        }
        val beforeRepeat = compose.runOnIdle { haptics.size }
        ruler.performSemanticsAction(SemanticsActions.SetProgress) { action ->
            action(25f)
            action(25f)
        }
        compose.runOnIdle { assertEquals(beforeRepeat + 1, haptics.size) }
        ruler.performSemanticsAction(SemanticsActions.SetProgress) { it(100f) }
        val atBound = compose.runOnIdle { haptics.size }
        ruler.performSemanticsAction(SemanticsActions.SetProgress) { it(100f) }
        compose.runOnIdle { assertEquals(atBound, haptics.size) }
    }

    @Test
    fun keyboardStepsAccumulateAndAScrubIsOneUndoStep() {
        val history = EditHistory(0)
        compose.setContent {
            val state = history.state.collectAsState()
            MaterialTheme {
                AdjustmentRuler(
                    key = Adjustment.BRIGHTNESS,
                    value = state.value.current,
                    scale = Adjustment.BRIGHTNESS.scale,
                    label = brightness,
                    enabled = true,
                    onValueChange = history::change,
                    onGestureStart = { history.beginGesture() },
                    modifier = Modifier.width(320.dp),
                )
            }
        }
        val ruler = compose.onNodeWithContentDescription(brightness)
        ruler.performSemanticsAction(SemanticsActions.RequestFocus) { it() }
        ruler.performKeyInput { repeat(25) { pressKey(Key.DirectionRight) } }
        compose.runOnIdle { assertEquals(1_250, history.current) }
        val before = compose.runOnIdle { history.state.value.undo.size }
        ruler.performTouchInput {
            down(center)
            moveBy(Offset(SCRUB_START, 0f))
        }
        repeat(8) { ruler.performTouchInput { moveBy(Offset(-20f, 0f)) } }
        ruler.performTouchInput { up() }
        compose.runOnIdle {
            assertEquals(before + 1, history.state.value.undo.size)
            history.undo()
            assertEquals(1_250, history.current)
        }
    }

    @Test
    fun switchingBetweenRulersOfOneScaleEndsTheGestureWithoutChangingTheNewValue() {
        val history = EditHistory(0)
        val contrast = mutableIntStateOf(3_000)
        val contrastShown = mutableStateOf(false)
        val exposureLabel = context.getString(UiR.string.editor_exposure)
        val contrastLabel = context.getString(UiR.string.editor_contrast)
        compose.setContent {
            val exposure = history.state.collectAsState()
            MaterialTheme {
                if (contrastShown.value) {
                    AdjustmentRuler(
                        key = Adjustment.CONTRAST,
                        value = contrast.intValue,
                        scale = Adjustment.EXPOSURE.scale,
                        label = contrastLabel,
                        enabled = true,
                        onValueChange = { contrast.intValue = it },
                        onGestureStart = { history.beginGesture() },
                        modifier = Modifier.width(320.dp),
                    )
                } else {
                    AdjustmentRuler(
                        key = Adjustment.EXPOSURE,
                        value = exposure.value.current,
                        scale = Adjustment.EXPOSURE.scale,
                        label = exposureLabel,
                        enabled = true,
                        onValueChange = history::change,
                        onGestureStart = { history.beginGesture() },
                        modifier = Modifier.width(320.dp),
                    )
                }
            }
        }
        compose.onNodeWithContentDescription(exposureLabel).performTouchInput {
            down(center)
            moveBy(Offset(SCRUB_START, 0f))
        }
        compose.runOnIdle {
            assertTrue(history.state.value.gestureActive)
            contrastShown.value = true
        }
        runBlocking { history.state.first { !it.gestureActive } }
        compose.onRoot().performTouchInput { up() }
        compose.runOnIdle { assertEquals(3_000, contrast.intValue) }
    }

    @Test
    fun removingTheRulerDuringAGestureEndsIt() {
        val history = EditHistory(0)
        val visible = mutableStateOf(true)
        compose.setContent {
            val state = history.state.collectAsState()
            MaterialTheme {
                if (visible.value) {
                    AdjustmentRuler(
                        key = Adjustment.BRIGHTNESS,
                        value = state.value.current,
                        scale = Adjustment.BRIGHTNESS.scale,
                        label = brightness,
                        enabled = true,
                        onValueChange = history::change,
                        onGestureStart = { history.beginGesture() },
                        modifier = Modifier.width(320.dp),
                    )
                }
            }
        }
        val ruler = compose.onNodeWithContentDescription(brightness)
        ruler.performTouchInput { down(center) }
        ruler.performTouchInput { moveBy(Offset(SCRUB_START, 0f)) }
        compose.runOnIdle { assertTrue(history.state.value.gestureActive) }
        compose.runOnIdle { visible.value = false }
        runBlocking { history.state.first { !it.gestureActive } }
        compose.onRoot().performTouchInput { up() }
    }

    @Test
    fun touchKeysAndAccessibleProgressChangeTheValueOnlyWhileEnabled() {
        val value = mutableIntStateOf(0)
        val enabled = mutableStateOf(true)
        show(Adjustment.BRIGHTNESS, brightness, { value.intValue }, { value.intValue = it }, { enabled.value })
        val ruler = compose.onNodeWithContentDescription(brightness)
        ruler.performSemanticsAction(SemanticsActions.SetProgress) { assertTrue(it(12.3f)) }
        compose.runOnIdle { assertEquals(600, value.intValue) }
        assertEquals(number(12.0), ruler.stateDescription())
        ruler.performSemanticsAction(SemanticsActions.RequestFocus) { it() }
        ruler.performKeyInput { pressKey(Key.DirectionRight) }
        compose.runOnIdle {
            assertEquals(650, value.intValue)
            value.intValue = 0
        }
        ruler.performKeyInput {
            repeat(25) { pressKey(Key.DirectionRight) }
            repeat(25) { pressKey(Key.DirectionLeft) }
        }
        compose.runOnIdle { assertEquals(0, value.intValue) }
        ruler.performTouchInput { swipeLeft() }
        compose.runOnIdle { assertTrue(value.intValue > 0) }
        ruler.performSemanticsAction(SemanticsActions.SetProgress) { assertTrue(it(500f)) }
        compose.runOnIdle { assertEquals(5_000, value.intValue) }
        ruler.performSemanticsAction(SemanticsActions.SetProgress) { assertFalse(it(Float.NaN)) }
        compose.runOnIdle {
            value.intValue = 0
            enabled.value = false
        }
        ruler.assertIsNotEnabled()
        ruler.performTouchInput { swipeLeft() }
        compose.runOnIdle { assertEquals(0, value.intValue) }
    }

    private fun show(
        adjustment: Adjustment,
        label: String,
        value: () -> Int,
        onValueChange: (Int) -> Unit,
        enabled: () -> Boolean = { true },
    ) = compose.setContent {
        MaterialTheme {
            AdjustmentRuler(
                key = adjustment,
                value = value(),
                scale = adjustment.scale,
                label = label,
                enabled = enabled(),
                onValueChange = onValueChange,
                onGestureStart = null,
                modifier = Modifier.width(320.dp),
            )
        }
    }

    private fun number(shown: Double): String =
        NumberFormat.getNumberInstance(context.resources.configuration.locales[0])
            .apply { maximumFractionDigits = 2 }
            .format(shown)

    private fun SemanticsNodeInteraction.stateDescription() =
        fetchSemanticsNode().config[SemanticsProperties.StateDescription]
}
