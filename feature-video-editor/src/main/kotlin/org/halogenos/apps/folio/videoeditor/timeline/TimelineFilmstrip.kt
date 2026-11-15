// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.timeline

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import java.text.NumberFormat
import org.halogenos.apps.folio.core.video.SourceInterval
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.video.VideoCuts
import org.halogenos.apps.folio.engine.filmstrip.Filmstrip
import org.halogenos.apps.folio.engine.filmstrip.FilmstripPlanner
import org.halogenos.apps.folio.engine.filmstrip.tileFor
import org.halogenos.apps.folio.ui.extensions.androidx.compose.ui.text.tabular
import org.halogenos.apps.folio.ui.extensions.androidx.compose.ui.unit.toPixelSize
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.design.EditorColors
import org.halogenos.apps.folio.videoeditor.design.EditorType
import org.halogenos.apps.folio.videoeditor.design.FontScaleLimit
import org.halogenos.apps.folio.videoeditor.design.hatched
import org.halogenos.apps.folio.videoeditor.tools.PartLabel

private val RemovedLabelMinimumWidth = 64.dp
private val BadgeSize = 8.dp
private const val REMOVED_FILL_ALPHA = 0.86f
private const val HATCH_LINE_ALPHA = 0.45f
private const val TAG_PLATE_ALPHA = 0.72f
private const val TRIMMED_DIM_ALPHA = 0.75f
private const val REMOVED_SPAN_FRACTION_DIGITS = 1

internal class PartMarks(val badged: (SourceInterval) -> Boolean, val label: (SourceInterval) -> PartLabel?)

@Composable
internal fun TimelineFilmstrip(
    filmstrip: Filmstrip,
    planner: FilmstripPlanner,
    cuts: VideoCuts,
    selected: SourceInterval?,
    axis: TimelineAxis,
    marks: PartMarks,
    onSelect: (SourceInterval) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val targets = timelinePartTargets(axis, cuts, with(density) { TimelineSizes.HitSize.toPx() })
    Box(modifier.clip(TimelineShapes.Media)) {
        FilmstripTiles(filmstrip, planner, axis)
        if (cuts.start > SourceTime.START) TrimmedDim(axis, SourceInterval(SourceTime.START, cuts.start))
        if (cuts.end < cuts.sourceEnd) TrimmedDim(axis, SourceInterval(cuts.end, cuts.sourceEnd))
        targets.forEach { target -> key(target.section.source) { PartTile(target, selected, marks, onSelect) } }
    }
}

@Composable
private fun PartTile(
    target: TimelinePartTarget,
    selected: SourceInterval?,
    marks: PartMarks,
    onSelect: (SourceInterval) -> Unit,
) {
    val density = LocalDensity.current
    val section = target.section
    val badged = marks.badged(section.source)
    val label = marks.label(section.source)?.text()
    val isSelected = selected == section.source
    val description = listOfNotNull(
        stringResource(R.string.video_timeline_section, target.index + 1),
        stringResource(if (section.removed) R.string.video_timeline_removed else R.string.video_timeline_kept),
        stringResource(R.string.video_timeline_part_badge).takeIf { badged },
        label,
    ).joinToString(" · ")
    val colors = MaterialTheme.colorScheme
    val removedFill = EditorColors.stage.copy(alpha = REMOVED_FILL_ALPHA)
    val removedHatch = EditorColors.tick.copy(alpha = HATCH_LINE_ALPHA)
    Box(
        Modifier.offset(x = with(density) { target.tapLeftPx.toDp() })
            .width(with(density) { target.tapWidthPx.toDp() })
            .fillMaxHeight()
            .semantics {
                traversalIndex = target.index + 1f
                contentDescription = description
                onClick {
                    onSelect(section.source)
                    true
                }
            },
    ) {
        Box(
            Modifier.align(Alignment.Center)
                .width(with(density) { target.widthPx.toDp() })
                .fillMaxHeight()
                .clip(TimelineShapes.Micro)
                .padding(horizontal = 1.dp)
                .then(if (section.removed) Modifier.hatched(removedFill, removedHatch) else Modifier)
                .border(
                    if (isSelected) 2.dp else 1.dp,
                    if (isSelected) colors.primary else colors.surface,
                    TimelineShapes.Micro,
                ),
        ) {
            label?.let { StripTag(it, Modifier.align(Alignment.TopStart)) }
            if (badged) {
                Box(
                    Modifier.align(Alignment.TopEnd)
                        .padding(TimelineSizes.Unit)
                        .size(BadgeSize)
                        .background(colors.primary, CircleShape),
                )
            }
            if (section.removed && target.widthPx >= with(density) { RemovedLabelMinimumWidth.toPx() }) {
                StripTag(
                    stringResource(R.string.video_timeline_removed_span, removedSeconds(section.visible)),
                    Modifier.align(Alignment.Center),
                    shape = CircleShape,
                )
            }
            val number = NumberFormat.getIntegerInstance(currentLocale()).format(target.index + 1)
            StripTag(number, Modifier.align(Alignment.BottomStart))
        }
    }
}

@Composable
private fun removedSeconds(span: SourceInterval): String =
    NumberFormat.getNumberInstance(currentLocale()).apply {
        minimumFractionDigits = REMOVED_SPAN_FRACTION_DIGITS
        maximumFractionDigits = REMOVED_SPAN_FRACTION_DIGITS
    }.format(span.duration.inSeconds)

@Composable
private fun StripTag(text: String, modifier: Modifier, shape: Shape = TimelineShapes.Micro) {
    FontScaleLimit(EditorType.FONT_SCALE_FIXED) {
        Text(
            text,
            modifier
                .padding(TimelineSizes.Unit)
                .background(MaterialTheme.colorScheme.surface.copy(alpha = TAG_PLATE_ALPHA), shape)
                .padding(horizontal = 4.dp, vertical = 1.dp),
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.labelSmall.tabular(),
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun TrimmedDim(axis: TimelineAxis, interval: SourceInterval) {
    val visible = axis.clip(interval) ?: return
    val left = axis.xAt(visible.start)
    val density = LocalDensity.current
    Box(
        Modifier.offset(x = with(density) { left.toDp() })
            .width(with(density) { (axis.xAt(visible.end) - left).toDp() })
            .fillMaxHeight()
            .background(MaterialTheme.colorScheme.scrim.copy(alpha = TRIMMED_DIM_ALPHA)),
    )
}

@Composable
private fun FilmstripTiles(filmstrip: Filmstrip, planner: FilmstripPlanner, axis: TimelineAxis) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val stripHeight = with(LocalDensity.current) { TimelineSizes.StripHeight.roundToPx() }
        val strip = IntSize(constraints.maxWidth, stripHeight).toPixelSize() ?: return@BoxWithConstraints
        val view = remember(planner, strip, axis.visibleRange) { planner.sourceView(strip, axis.visibleRange) }
        LifecycleStartEffect(filmstrip, view) {
            filmstrip.show(view)
            onStopOrDispose { filmstrip.hide(view) }
        }
        val tiles by filmstrip.tiles.collectAsState()
        val density = LocalDensity.current
        view.slots.forEach { slot ->
            axis.clip(slot.interval)?.let {
                key(slot.interval.start) {
                    val left = axis.xAt(slot.interval.start)
                    FilmstripTile(
                        tiles.tileFor(slot)?.image,
                        Modifier.offset(x = with(density) { left.toDp() })
                            .width(with(density) { (axis.xAt(slot.interval.end) - left).toDp() })
                            .fillMaxHeight(),
                    )
                }
            }
        }
    }
}

@Composable
private fun FilmstripTile(image: Bitmap?, modifier: Modifier) {
    Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
        image?.let {
            val bitmap = remember(it) { it.asImageBitmap() }
            Image(bitmap, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
    }
}
