// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.timeline

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.halogenos.apps.folio.engine.filmstrip.FilmstripPlanner
import org.halogenos.apps.folio.videoeditor.session.OpenedVideo

@Composable
internal fun FrozenTimeline(
    video: OpenedVideo,
    viewport: TimelineViewport,
    ruler: Dp,
    modifier: Modifier = Modifier,
) {
    val facts = video.facts
    val document by video.document.collectAsState()
    val selection by video.selection.collectAsState()
    val tools by video.tools.selection.collectAsState()
    val timing = remember(facts) { TimelineTiming.of(facts.duration, facts.frames) }
    val planner = remember(facts) { FilmstripPlanner(facts) }
    val marks = remember(tools) { PartMarks(tools::hasPartBadge, tools::partLabel) }
    BoxWithConstraints(modifier.clearAndSetSemantics {}) {
        val density = LocalDensity.current
        val width = constraints.maxWidth.toFloat()
        val geometry = density.timelineGeometry(width, facts.duration, ruler, viewport, timing)
            ?: return@BoxWithConstraints
        if (ruler > 0.dp) {
            TimeRuler(facts.duration, geometry.axis.viewport, timing, facts.frames, Modifier.height(ruler))
        }
        TimelineFilmstrip(
            video.filmstrip,
            planner,
            document.cuts,
            selection,
            geometry.axis,
            marks,
            onSelect = {},
            Modifier.offset(x = TimelineSizes.HorizontalPadding, y = ruler)
                .width(with(density) { geometry.axis.widthPx.toDp() })
                .height(TimelineSizes.StripHeight),
        )
    }
}
