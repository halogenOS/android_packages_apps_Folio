// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools.speed

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import org.halogenos.apps.folio.edit.tools.speed.SpeedModule
import org.halogenos.apps.folio.edit.tools.speed.SpeedState
import org.halogenos.apps.folio.edit.video.Rate
import org.halogenos.apps.folio.engine.preview.EditorTransport
import org.halogenos.apps.folio.ui.AppIcon
import org.halogenos.apps.folio.ui.controls.ruler.AdjustmentRuler
import org.halogenos.apps.folio.ui.extensions.androidx.compose.ui.text.tabular
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.design.ControlBehavior
import org.halogenos.apps.folio.videoeditor.design.EditorChip
import org.halogenos.apps.folio.videoeditor.design.EditorColors
import org.halogenos.apps.folio.videoeditor.design.EditorIconButton
import org.halogenos.apps.folio.videoeditor.design.EditorSpacing
import org.halogenos.apps.folio.videoeditor.design.EditorType
import org.halogenos.apps.folio.videoeditor.design.ScopeControlSlot
import org.halogenos.apps.folio.videoeditor.tools.TemporaryPanel
import org.halogenos.apps.folio.videoeditor.tools.ToolHost
import org.halogenos.apps.folio.videoeditor.tools.collectScopedState
import org.halogenos.apps.folio.videoeditor.tools.updateScoped

internal val speedPanel = TemporaryPanel(
    choices = { host -> KeepPitchChip(host) },
    controls = { host -> SpeedControls(host) },
)

@Composable
private fun RowScope.KeepPitchChip(host: ToolHost) {
    val state = host.collectScopedState(SpeedModule)
    EditorChip(
        stringResource(R.string.video_editor_speed_keep_pitch),
        { host.updateScoped(SpeedModule) { SpeedState.of(it.rate, keepsPitch = !it.keepsPitch) } },
        behavior = ControlBehavior.Toggle(state.keepsPitch),
        enabled = state.rate != Rate.NORMAL,
    )
}

@Composable
private fun SpeedControls(host: ToolHost) {
    val state = host.collectScopedState(SpeedModule)
    val name = stringResource(R.string.video_editor_speed)
    val shown = state.rate.label()
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(EditorSpacing.Unit)) {
        Row(
            Modifier.fillMaxWidth().padding(start = EditorSpacing.Margin),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(EditorSpacing.Gap),
        ) {
            Text(name, Modifier.weight(1f), style = EditorType.Label, color = EditorColors.contentVariant)
            Text(shown, style = EditorType.Title.tabular(), color = EditorColors.content)
            EditorIconButton(AppIcon.RESTORE, R.string.video_editor_speed_reset, state.rate != Rate.NORMAL, {
                host.updateScoped(SpeedModule) { SpeedState() }
            })
            ScopeControlSlot()
        }
        AdjustmentRuler(
            key = SpeedModule.id,
            value = state.rate.rulerStep,
            scale = speedRulerScale,
            label = name,
            enabled = true,
            onValueChange = { step ->
                host.updateScoped(SpeedModule) { SpeedState.of(rateAtRulerStep(step), it.keepsPitch) }
            },
            onGestureStart = host::gesture,
            modifier = Modifier.padding(horizontal = EditorSpacing.Margin),
        )
        host.transport?.let { PreviewRateNote(it) }
    }
}

@Composable
private fun PreviewRateNote(transport: EditorTransport<*>) {
    val capabilities by transport.capabilities.collectAsState()
    if (capabilities.rates) return
    Text(
        stringResource(R.string.video_editor_speed_preview_unavailable),
        Modifier.padding(horizontal = EditorSpacing.Margin),
        style = EditorType.Caption,
        color = EditorColors.contentVariant,
    )
}
