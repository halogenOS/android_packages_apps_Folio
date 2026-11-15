// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.timeline

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.unit.dp
import org.halogenos.apps.folio.core.video.FrameStep
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.video.SourceFacts
import org.halogenos.apps.folio.edit.video.VideoCuts
import org.halogenos.apps.folio.videoeditor.R

private const val GRIP_LINES = 2
private val GripWidth = 1.5.dp
private val GripGap = 2.dp
private val GripHeight = 16.dp

@Composable
internal fun TrimHandle(
    facts: SourceFacts,
    cuts: VideoCuts,
    edge: TrimEdge,
    traversalIndex: Float,
    onTrim: (SourceTime) -> Boolean,
    onPrecision: () -> Unit,
    modifier: Modifier,
) {
    val label = stringResource(edge.label)
    val earlier = stringResource(R.string.video_timeline_frame_earlier)
    val later = stringResource(R.string.video_timeline_frame_later)
    val exactTimes = stringResource(R.string.video_timeline_exact_times)
    val locale = currentLocale()
    val time = edge.timeOf(cuts)
    fun step(step: FrameStep): Boolean {
        val target = edge.adjacent(facts.frames, facts.end, time, step)
        return target == time || onTrim(target)
    }
    Box(
        modifier
            .width(TimelineSizes.HitSize)
            .height(TimelineSizes.StripHeight)
            .systemGestureExclusion()
            .semantics {
                this.traversalIndex = traversalIndex
                contentDescription = label
                stateDescription = time.clockText(locale)
                progressBarRangeInfo = ProgressBarRangeInfo(time.us.toFloat(), 0f..facts.duration.us.toFloat())
                setProgress { progress ->
                    progress.isFinite() && onTrim(SourceTime(progress.toLong().coerceIn(0, facts.duration.us)))
                }
                customActions = listOf(
                    CustomAccessibilityAction(earlier) { step(FrameStep.PREVIOUS) },
                    CustomAccessibilityAction(later) { step(FrameStep.NEXT) },
                    CustomAccessibilityAction(exactTimes) {
                        onPrecision()
                        true
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.width(TimelineSizes.HandleWidth)
                .fillMaxHeight()
                .background(MaterialTheme.colorScheme.primary, TimelineShapes.Micro),
            horizontalArrangement = Arrangement.spacedBy(GripGap, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            repeat(GRIP_LINES) {
                Box(
                    Modifier.width(GripWidth)
                        .height(GripHeight)
                        .background(MaterialTheme.colorScheme.onPrimary, CircleShape),
                )
            }
        }
    }
}
