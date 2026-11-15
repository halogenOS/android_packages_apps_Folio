// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.viewer

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.util.Locale
import kotlin.math.roundToLong
import kotlin.time.Duration
import kotlin.time.Duration.Companion.nanoseconds
import org.halogenos.apps.folio.core.video.FrameStep
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.core.video.sinceStart
import org.halogenos.apps.folio.inspection.FrameSteps
import org.halogenos.apps.folio.store.settings.ViewerSettings
import org.halogenos.apps.folio.ui.AppIcon
import org.halogenos.apps.folio.ui.R as UiR
import org.halogenos.apps.folio.ui.controls.FrameStepButton
import org.halogenos.apps.folio.ui.controls.holdSpeed
import org.halogenos.apps.folio.ui.extensions.kotlin.time.toClockTime
import org.halogenos.apps.folio.ui.extensions.kotlin.time.toMillisecondClockTime

@Composable
internal fun VideoControls(
    playback: VideoPlayback,
    opened: PlaybackPhase.Opened,
    state: PlaybackState,
    settings: ViewerSettings,
    chrome: ChromeState,
    modifier: Modifier = Modifier,
) {
    val locale = LocalConfiguration.current.locales[0]
    val inspected = state.inspected
    var dragged by remember { mutableStateOf<SourceTime?>(null) }
    val frameTime by frameTimeWhile(opened.motion)
    val position = { dragged ?: opened.positionAt(frameTime, paused = inspected.target) }
    val steps = remember(playback, chrome.onInteraction) { ReportedSteps(playback.inspection, chrome.onInteraction) }
    val stepsEnabled = chrome.interactive && inspected.frames != null
    Column(
        modifier.chrome(chrome).padding(horizontal = 20.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PositionSlider(
            position = position,
            opened = opened,
            enabled = chrome.interactive,
            onDrag = { dragged = it },
            onRelease = {
                dragged?.let(playback::seek)
                dragged = null
            },
        )
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ElapsedText(position, locale)
            if (inspected.holding != null) {
                Text(
                    stringResource(UiR.string.hold_speed, holdSpeed()),
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
            ClockText(opened.duration.duration.toClockTime(locale))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            val interval = settings.skipInterval.length
            if (settings.skipControls) {
                ViewerButton(
                    ChromeButton(AppIcon.SKIP_BACK, R.string.skip_back) { playback.skipBack(interval) },
                    chrome,
                )
            }
            StepButton(FrameStep.PREVIOUS, steps, stepsEnabled, inspected.holding)
            ViewerButton(playOrPause(playback, opened.motion, holding = inspected.holding != null), chrome)
            StepButton(FrameStep.NEXT, steps, stepsEnabled, inspected.holding)
            if (settings.skipControls) {
                ViewerButton(
                    ChromeButton(AppIcon.SKIP_FORWARD, R.string.skip_forward) { playback.skipForward(interval) },
                    chrome,
                )
            }
        }
        if (inspected.frameFailure != null) Notice(R.string.frame_failed)
        if (state.positionSaveFailed) Notice(R.string.position_not_saved)
    }
}

@Composable
private fun PositionSlider(
    position: () -> SourceTime,
    opened: PlaybackPhase.Opened,
    enabled: Boolean,
    onDrag: (SourceTime) -> Unit,
    onRelease: () -> Unit,
) {
    val label = stringResource(R.string.playback_position)
    Slider(
        value = (position().sinceStart / opened.duration).toFloat(),
        onValueChange = { onDrag(opened.at(it)) },
        onValueChangeFinished = onRelease,
        enabled = enabled,
        modifier = Modifier.semantics { contentDescription = label },
    )
}

@Composable
private fun ElapsedText(position: () -> SourceTime, locale: Locale) =
    ClockText(position().sinceStart.duration.toMillisecondClockTime(locale))

@Composable
private fun frameTimeWhile(motion: PlaybackMotion): State<Duration> =
    produceState(Duration.ZERO, motion) {
        if (motion is PlaybackMotion.Playing) while (true) withFrameNanos { value = it.nanoseconds }
    }

@Composable
private fun StepButton(step: FrameStep, steps: FrameSteps, enabled: Boolean, holding: FrameStep?) =
    FrameStepButton(
        step,
        steps,
        enabled,
        holding = holding == step,
        size = chromeButtonSize,
        tint = chromeTint(enabled),
    )

private class ReportedSteps(
    private val steps: FrameSteps,
    private val onInteraction: () -> Unit,
) : FrameSteps by steps {
    override fun step(step: FrameStep) {
        onInteraction()
        steps.step(step)
    }

    override fun hold(step: FrameStep) {
        onInteraction()
        steps.hold(step)
    }
}

private fun playOrPause(playback: VideoPlayback, motion: PlaybackMotion, holding: Boolean): ChromeButton =
    if (motion == PlaybackMotion.Paused && !holding) {
        ChromeButton(AppIcon.PLAY, R.string.play, onClick = playback::play)
    } else {
        ChromeButton(AppIcon.PAUSE, R.string.pause, onClick = playback::pause)
    }

private fun PlaybackPhase.Opened.at(fraction: Float): SourceTime =
    SourceTime.START + MediaDuration((duration.us * fraction.toDouble()).roundToLong())

@Composable
private fun ClockText(text: String) {
    Text(text, color = chromeContent, style = MaterialTheme.typography.labelSmall)
}

@Composable
private fun Notice(@StringRes message: Int) {
    Text(stringResource(message), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
}
