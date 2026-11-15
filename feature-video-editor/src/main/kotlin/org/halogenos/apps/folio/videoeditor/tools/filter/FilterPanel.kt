// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools.filter

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.halogenos.apps.folio.edit.document.EditScope
import org.halogenos.apps.folio.edit.document.VideoDocument
import org.halogenos.apps.folio.edit.tone.FilterState
import org.halogenos.apps.folio.edit.tone.FilterStyle
import org.halogenos.apps.folio.edit.tools.filter.FilterModule
import org.halogenos.apps.folio.ui.controls.ruler.AdjustmentRuler
import org.halogenos.apps.folio.ui.extensions.org.halogenos.apps.folio.edit.tone.label
import org.halogenos.apps.folio.ui.extensions.org.halogenos.apps.folio.edit.tone.strengthScale
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.design.ChipStrip
import org.halogenos.apps.folio.videoeditor.design.ControlBehavior
import org.halogenos.apps.folio.videoeditor.design.EditorColors
import org.halogenos.apps.folio.videoeditor.design.EditorShapes
import org.halogenos.apps.folio.videoeditor.design.EditorSpacing
import org.halogenos.apps.folio.videoeditor.design.EditorType
import org.halogenos.apps.folio.videoeditor.design.ScopeControlSlot
import org.halogenos.apps.folio.videoeditor.design.dimmed
import org.halogenos.apps.folio.videoeditor.design.selectionRing
import org.halogenos.apps.folio.videoeditor.design.touchable
import org.halogenos.apps.folio.videoeditor.tools.ToolHost
import org.halogenos.apps.folio.videoeditor.tools.collectPreviewOperable
import org.halogenos.apps.folio.videoeditor.tools.collectScopedState
import org.halogenos.apps.folio.videoeditor.tools.updateScoped

private val TileWidth = 72.dp
private val TileHeight = 56.dp

internal fun filterPreviewDocument(document: VideoDocument, scope: EditScope, style: FilterStyle): VideoDocument =
    document.with(FilterModule, scope, FilterState(style))

@Composable
internal fun FilterChoices(host: ToolHost) {
    val filter = host.collectScopedState(FilterModule)
    val operable = host.collectPreviewOperable()
    ChipStrip(FilterStyle.entries, Modifier.padding(vertical = EditorSpacing.Unit), selected = filter.style) { style ->
        FilterTile(host, style, chosen = style == filter.style, enabled = operable) {
            host.updateScoped(FilterModule) { it.copy(style = style) }
        }
    }
}

@Composable
private fun FilterTile(host: ToolHost, style: FilterStyle, chosen: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val preview = rememberFilterPreview(host, style)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Column(
        Modifier.width(TileWidth)
            .dimmed(enabled, pressed)
            .touchable(ControlBehavior.Choice(chosen), interaction, enabled, onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(EditorSpacing.Unit),
    ) {
        Box(
            Modifier.size(TileWidth, TileHeight)
                .clip(EditorShapes.Media)
                .background(EditorColors.raised)
                .selectionRing(chosen, EditorShapes.Media),
        ) {
            preview?.let { image ->
                Image(image, contentDescription = null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
        }
        Text(
            stringResource(style.label),
            style = EditorType.Caption.copy(fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Normal),
            color = if (chosen) EditorColors.content else EditorColors.contentVariant,
            maxLines = 1,
        )
    }
}

@Composable
private fun rememberFilterPreview(host: ToolHost, style: FilterStyle): ImageBitmap? {
    val readback = host.frameReadback
    val shown = host.transport?.state?.collectAsState()?.value?.acknowledged
    val document by host.document.collectAsState()
    val scope by host.scope.collectAsState()
    val previewed = filterPreviewDocument(document, scope, style)
    val longSide = with(LocalDensity.current) { TileWidth.roundToPx() }
    val preview by produceState<ImageBitmap?>(null, readback, shown, previewed, longSide) {
        if (readback == null || shown == null) return@produceState
        val plan = host.plan(previewed)
        val frame = readback.readPausedFrame(plan.video.geometry.display.scaledToFit(longSide), plan)
        frame?.let { value = it.asImageBitmap() }
    }
    return preview
}

@Composable
internal fun FilterStrengthControls(host: ToolHost) {
    val filter = host.collectScopedState(FilterModule)
    val operable = host.collectPreviewOperable()
    Row(
        Modifier.fillMaxWidth().padding(horizontal = EditorSpacing.Margin),
        horizontalArrangement = Arrangement.spacedBy(EditorSpacing.Gap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ScopeControlSlot()
        AdjustmentRuler(
            key = FilterState::strength,
            value = filter.strength,
            scale = FilterState.strengthScale,
            label = stringResource(R.string.video_filter_strength),
            enabled = operable && filter.style != FilterStyle.ORIGINAL,
            onValueChange = { next -> host.updateScoped(FilterModule) { it.copy(strength = next) } },
            onGestureStart = host::gesture,
            modifier = Modifier.weight(1f),
        )
    }
}
