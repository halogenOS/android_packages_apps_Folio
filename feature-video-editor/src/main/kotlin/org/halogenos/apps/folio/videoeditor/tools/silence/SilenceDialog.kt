// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools.silence

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import kotlin.time.Duration.Companion.milliseconds
import org.halogenos.apps.folio.core.controls.RulerScale
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.edit.plan.Decibels
import org.halogenos.apps.folio.edit.tools.silence.SilenceApplyBlocker
import org.halogenos.apps.folio.edit.tools.silence.SilenceApplyResult
import org.halogenos.apps.folio.edit.tools.silence.SilenceBlocker
import org.halogenos.apps.folio.edit.tools.silence.SilencePlan
import org.halogenos.apps.folio.edit.tools.silence.SilencePlanner
import org.halogenos.apps.folio.edit.tools.silence.SilenceSettings
import org.halogenos.apps.folio.edit.video.SourceFacts
import org.halogenos.apps.folio.media.audio.analysis.AudioAnalysisState
import org.halogenos.apps.folio.ui.R as UiR
import org.halogenos.apps.folio.ui.controls.ruler.AdjustmentRuler
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.design.DialogAction
import org.halogenos.apps.folio.videoeditor.design.DialogEmphasis
import org.halogenos.apps.folio.videoeditor.design.EditorDialog
import org.halogenos.apps.folio.videoeditor.design.EditorSpacing
import org.halogenos.apps.folio.videoeditor.design.InfoLine
import org.halogenos.apps.folio.videoeditor.design.StatusChip
import org.halogenos.apps.folio.videoeditor.extensions.org.halogenos.apps.folio.core.controls.fromRulerValue
import org.halogenos.apps.folio.videoeditor.extensions.org.halogenos.apps.folio.core.controls.rulerValue
import org.halogenos.apps.folio.videoeditor.extensions.org.halogenos.apps.folio.core.controls.secondsOver
import org.halogenos.apps.folio.videoeditor.tools.ToolHost

private val oneDecibel = Decibels.of(1).milli
private val thresholdScale = RulerScale(
    SilenceSettings.THRESHOLD_RANGE.start.milli..SilenceSettings.THRESHOLD_RANGE.endInclusive.milli,
    step = oneDecibel,
    unit = oneDecibel,
)
private val LengthStep = 100.milliseconds
private val lengthScale = RulerScale.secondsOver(SilenceSettings.LENGTH_RANGE, LengthStep)

@Composable
internal fun SilenceDialog(
    host: ToolHost,
    analyzeSourceAudio: suspend (SourceFacts) -> AudioAnalysisState,
    settings: SilenceSettings,
    onSettings: (SilenceSettings) -> Unit,
    onClose: () -> Unit,
) {
    val analysis by produceState<AudioAnalysisState>(AudioAnalysisState.Loading, host.facts) {
        value = analyzeSourceAudio(host.facts)
    }
    val document by host.document.collectAsState()
    val ready = analysis as? AudioAnalysisState.Ready
    val frames = host.facts.frames
    val plan = remember(ready, document.cuts, settings) {
        ready?.let { SilencePlanner.propose(it.analysis.rms, document.cuts, frames, settings) }
    }
    val proposed = plan as? SilencePlan.Proposed
    val result = remember(document, proposed) { proposed?.let { SilencePlanner.apply(document, it, frames) } }
    val applied = result as? SilenceApplyResult.Applied
    EditorDialog(
        title = stringResource(R.string.video_silence_title),
        onDismissRequest = onClose,
        actions = listOf(
            DialogAction(stringResource(UiR.string.cancel), onClose),
            DialogAction(
                stringResource(R.string.video_silence_apply),
                onClick = {
                    applied?.let { change ->
                        host.edit { _ -> change.document }
                        onClose()
                    }
                },
                enabled = applied != null,
                emphasis = DialogEmphasis.PRIMARY,
            ),
        ),
    ) {
        val margin = Modifier.padding(horizontal = EditorSpacing.Margin)
        SilenceStatus(analysis, plan, margin)
        (result as? SilenceApplyResult.Blocked)?.let { InfoLine(stringResource(it.blocker.reason), margin) }
        SilenceProposalBar(document.cuts, proposed?.proposals.orEmpty(), margin.fillMaxWidth())
        AdjustmentRuler(
            key = SilenceSettings::threshold,
            value = settings.threshold.milli,
            scale = thresholdScale,
            label = stringResource(R.string.video_silence_threshold),
            enabled = true,
            onValueChange = { next -> onSettings(settings.copy(threshold = Decibels(next))) },
            onGestureStart = null,
            modifier = margin,
        )
        AdjustmentRuler(
            key = SilenceSettings::minimumLength,
            value = settings.minimumLength.rulerValue,
            scale = lengthScale,
            label = stringResource(R.string.video_silence_minimum_length),
            enabled = true,
            onValueChange = { next -> onSettings(settings.copy(minimumLength = MediaDuration.fromRulerValue(next))) },
            onGestureStart = null,
            modifier = margin,
        )
    }
}

@Composable
private fun SilenceStatus(analysis: AudioAnalysisState, plan: SilencePlan?, modifier: Modifier) {
    when {
        analysis is AudioAnalysisState.Failed -> InfoLine(stringResource(R.string.video_silence_failed), modifier)
        plan is SilencePlan.Proposed -> StatusChip(
            pluralStringResource(R.plurals.video_silence_found, plan.proposals.size, plan.proposals.size),
            modifier,
        )
        plan is SilencePlan.Blocked -> InfoLine(stringResource(plan.blocker.reason), modifier)
        else -> StatusChip(stringResource(R.string.video_silence_searching), modifier, busy = true)
    }
}

@get:StringRes
private val SilenceBlocker.reason: Int
    get() = when (this) {
        SilenceBlocker.NO_SILENT_PARTS -> R.string.video_silence_none
        SilenceBlocker.NO_SOUND_IN_KEPT_PARTS -> R.string.video_silence_all_silent
    }

@get:StringRes
private val SilenceApplyBlocker.reason: Int
    get() = when (this) {
        is SilenceApplyBlocker.SplitRefused,
        SilenceApplyBlocker.ProposalOutsideParts,
        is SilenceApplyBlocker.RemovalRefused,
        -> R.string.video_silence_cuts_refused
        SilenceApplyBlocker.NoFrameKept -> R.string.video_silence_no_frame_left
    }
