// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.ui.controls

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import java.text.NumberFormat
import java.util.Locale
import org.halogenos.apps.folio.core.video.FrameStep
import org.halogenos.apps.folio.inspection.FrameSteps
import org.halogenos.apps.folio.inspection.HOLD_SPEED
import org.halogenos.apps.folio.ui.AppIcon
import org.halogenos.apps.folio.ui.AppIconImage
import org.halogenos.apps.folio.ui.R

private enum class StepKey {
    RELEASED,
    PRESSED,
    HOLDING,
}

private val stepKeys = setOf(Key.Enter, Key.NumPadEnter, Key.Spacebar, Key.DirectionCenter)

@get:StringRes
private val FrameStep.description: Int
    get() = when (this) {
        FrameStep.PREVIOUS -> R.string.previous_frame
        FrameStep.NEXT -> R.string.next_frame
    }

@get:StringRes
private val FrameStep.holdLabel: Int
    get() = when (this) {
        FrameStep.PREVIOUS -> R.string.hold_backward
        FrameStep.NEXT -> R.string.hold_forward
    }

private val FrameStep.icon: AppIcon
    get() = when (this) {
        FrameStep.PREVIOUS -> AppIcon.PREVIOUS
        FrameStep.NEXT -> AppIcon.NEXT
    }

val Locale.holdSpeed: String get() = NumberFormat.getInstance(this).format(HOLD_SPEED)

@Composable
fun holdSpeed(): String = LocalConfiguration.current.locales[0].holdSpeed

@Composable
fun FrameStepButton(
    step: FrameStep,
    steps: FrameSteps,
    enabled: Boolean,
    holding: Boolean,
    size: Dp,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    val description = stringResource(step.description)
    val holdLabel = stringResource(step.holdLabel, holdSpeed())
    val current by rememberUpdatedState(steps)
    var key by remember { mutableStateOf(StepKey.RELEASED) }
    Box(
        modifier
            .size(size)
            .onFocusChanged {
                if (!it.isFocused && key == StepKey.HOLDING) current.endHold()
                if (!it.isFocused) key = StepKey.RELEASED
            }
            .onPreviewKeyEvent { event ->
                val handled = event.key in stepKeys
                if (handled) {
                    key = when (event.type) {
                        KeyEventType.KeyDown -> when (key) {
                            StepKey.RELEASED -> if (enabled) StepKey.PRESSED else StepKey.RELEASED
                            StepKey.PRESSED -> StepKey.HOLDING.also { current.hold(step) }
                            StepKey.HOLDING -> StepKey.HOLDING
                        }
                        KeyEventType.KeyUp -> StepKey.RELEASED.also {
                            if (key == StepKey.PRESSED) current.step(step)
                            if (key == StepKey.HOLDING) current.endHold()
                        }
                        else -> key
                    }
                }
                handled
            }
            .clip(CircleShape)
            .background(if (holding) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
            .combinedClickable(
                enabled = enabled,
                role = Role.Button,
                onLongClickLabel = holdLabel,
                onLongClick = { current.hold(step) },
                onClick = { current.step(step) },
            )
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    try {
                        do {
                            val event = awaitPointerEvent()
                        } while (event.changes.any { it.pressed })
                    } finally {
                        current.endHold()
                    }
                }
            }
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        AppIconImage(step.icon, tint = tint)
    }
}
