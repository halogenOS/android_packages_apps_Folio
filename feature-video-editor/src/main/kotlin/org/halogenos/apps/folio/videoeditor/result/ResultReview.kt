// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.result

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.edit.render.RenderPlan
import org.halogenos.apps.folio.edit.video.KeptFrames
import org.halogenos.apps.folio.edit.video.SourceFacts
import org.halogenos.apps.folio.engine.filmstrip.Filmstrip
import org.halogenos.apps.folio.engine.preview.EditorTransport
import org.halogenos.apps.folio.ui.extensions.kotlin.time.toClockTime
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.transport.FrameClock
import org.halogenos.apps.folio.videoeditor.transport.FrameClockContent
import org.halogenos.apps.folio.videoeditor.transport.rememberFrameClock

private val StripShape = RoundedCornerShape(12.dp)

internal class ReviewedResult(
    val facts: SourceFacts,
    val plan: RenderPlan<*>,
    val removed: MediaDuration,
    val filmstrip: Filmstrip,
)

@Composable
internal fun ResultReview(
    result: ReviewedResult,
    transport: EditorTransport<ResultTime>?,
    onBackToEditing: (ResultTime) -> Unit,
    modifier: Modifier = Modifier,
    preview: @Composable (Modifier) -> Unit,
) {
    if (transport == null) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    val frameClock = rememberFrameClock(transport)
    BoxWithConstraints(modifier.fillMaxSize()) {
        if (maxWidth > maxHeight) {
            Row(Modifier.fillMaxSize()) {
                preview(Modifier.weight(1f).fillMaxHeight())
                ResultTools(result, transport, frameClock, onBackToEditing, Modifier.weight(1f).fillMaxHeight())
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                preview(Modifier.weight(1f).fillMaxWidth())
                ResultTools(result, transport, frameClock, onBackToEditing, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun ResultTools(
    result: ReviewedResult,
    transport: EditorTransport<ResultTime>,
    frameClock: FrameClock<ResultTime>,
    onBackToEditing: (ResultTime) -> Unit,
    modifier: Modifier,
) {
    val timeline = result.plan.timeline
    val kept = remember(result.facts, timeline) { KeptFrames(result.facts.frames, timeline) }
    Column(
        modifier.verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            stringResource(R.string.video_result_title),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ResultStrip(result, kept, frameClock)
        ResultSlider(transport, frameClock, timeline.duration)
        ReviewTransportBar(transport, frameClock, timeline.duration, Modifier.fillMaxWidth().height(64.dp))
        DurationRow(R.string.video_result_original_duration, result.facts.duration)
        DurationRow(R.string.video_result_removed_duration, result.removed)
        ReviewNote(stringResource(R.string.video_result_hint))
        ReviewNote(stringResource(R.string.video_result_original_safe))
        FilledTonalButton(
            { onBackToEditing(transport.readClock()) },
            Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) {
            Text(stringResource(R.string.video_result_back_to_editing))
        }
    }
}

@Composable
private fun ResultStrip(result: ReviewedResult, kept: KeptFrames, frameClock: FrameClock<ResultTime>) {
    val timeline = result.plan.timeline
    val joins = MaterialTheme.colorScheme.scrim
    Box(Modifier.fillMaxWidth().height(72.dp).clip(StripShape)) {
        ResultFilmstrip(result.facts, result.filmstrip, kept, Modifier.fillMaxSize())
        Canvas(Modifier.fillMaxSize()) {
            val total = timeline.duration.us.toFloat()
            timeline.spans.dropLast(1).forEach { span ->
                val x = size.width * span.resultEnd.us / total
                drawLine(joins, Offset(x, 0f), Offset(x, size.height), 2.dp.toPx())
            }
            val playhead = size.width * (frameClock.position.us / total).coerceIn(0f, 1f)
            drawLine(Color.White, Offset(playhead, 0f), Offset(playhead, size.height), 3.dp.toPx())
        }
    }
}

@Composable
private fun ResultSlider(
    transport: EditorTransport<ResultTime>,
    frameClock: FrameClock<ResultTime>,
    length: MediaDuration,
) {
    val state by transport.state.collectAsStateWithLifecycle()
    var seeking by remember { mutableStateOf<Float?>(null) }
    val label = stringResource(R.string.video_result_position)
    FrameClockContent(frameClock) { position ->
        Slider(
            seeking ?: (position.us.toFloat() / length.us).coerceIn(0f, 1f),
            onValueChange = { share ->
                seeking = share
                transport.scrub(ResultTime((share.toDouble() * length.us).toLong()))
            },
            modifier = Modifier.fillMaxWidth().height(48.dp).semantics { contentDescription = label },
            enabled = state.health.operable,
            onValueChangeFinished = { seeking = null },
        )
    }
}

@Composable
private fun DurationRow(@StringRes label: Int, duration: MediaDuration) {
    val locale = LocalConfiguration.current.locales[0]
    Row(Modifier.fillMaxWidth()) {
        Text(stringResource(label), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(duration.duration.toClockTime(locale), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun ReviewNote(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
