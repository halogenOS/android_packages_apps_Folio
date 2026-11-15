// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools.output

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import org.halogenos.apps.folio.edit.output.OutputPreset
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.design.ControlBehavior
import org.halogenos.apps.folio.videoeditor.design.EditorChip
import org.halogenos.apps.folio.videoeditor.design.EditorSpacing
import org.halogenos.apps.folio.videoeditor.tools.ToolHost

@get:StringRes
private val OutputPreset.Kind.label: Int
    get() = when (this) {
        OutputPreset.Kind.ORIGINAL -> R.string.video_save_original_quality
        OutputPreset.Kind.SMALLER -> R.string.video_save_smaller_file
        OutputPreset.Kind.CUSTOM -> R.string.video_save_custom
    }

@Composable
internal fun OutputPresetRow(host: ToolHost, customStart: OutputPreset.Custom?) {
    val preset by host.output.collectAsState()
    fun presetOf(kind: OutputPreset.Kind): OutputPreset? = when (kind) {
        OutputPreset.Kind.ORIGINAL -> OutputPreset.Original
        OutputPreset.Kind.SMALLER -> OutputPreset.Smaller
        OutputPreset.Kind.CUSTOM -> customStart
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = EditorSpacing.Margin, vertical = EditorSpacing.Gap),
        horizontalArrangement = Arrangement.spacedBy(EditorSpacing.Gap),
    ) {
        OutputPreset.Kind.entries.forEach { kind ->
            val chosen = presetOf(kind)
            EditorChip(
                stringResource(kind.label),
                { if (kind != preset.kind) chosen?.let(host::setOutput) },
                Modifier.weight(1f),
                behavior = ControlBehavior.Choice(kind == preset.kind),
                enabled = chosen != null,
            )
        }
    }
}
