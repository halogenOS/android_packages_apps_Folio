// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.save

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import org.halogenos.apps.folio.edit.output.OutputPreset
import org.halogenos.apps.folio.ui.extensions.androidx.compose.ui.text.tabular
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.output.OutputSummary
import org.halogenos.apps.folio.videoeditor.output.SheetOutput
import org.halogenos.apps.folio.videoeditor.output.lastWritable

private const val STALE_ALPHA = 0.5f
private val CardShape = RoundedCornerShape(24.dp)

@Composable
internal fun SaveSummaryCard(model: SaveSheetModel, onOpenCustom: (OutputPreset.Custom) -> Unit) {
    val output = model.output
    val shown = output.lastWritable
    val custom = shown?.custom?.takeIf { model.preset !is OutputPreset.Custom && output is SheetOutput.Writable }
    Surface(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).clickable(
            enabled = custom != null,
            role = Role.Button,
        ) { custom?.let(onOpenCustom) },
        shape = CardShape,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when {
                shown != null -> WritableSummary(shown, resolving = output is SheetOutput.Resolving)
                output is SheetOutput.Unwritable -> UnwritableMessage(output.summary)
                else -> ResolvingMessage()
            }
        }
    }
}

@Composable
private fun WritableSummary(output: SheetOutput.Writable, resolving: Boolean) {
    val short = !output.preflight.allowed
    Row(Modifier.alpha(if (resolving) STALE_ALPHA else 1f), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.video_save_estimated_size, output.size.text()),
                style = MaterialTheme.typography.headlineMedium.tabular(),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(output.summary.sizeAndRate(), style = MaterialTheme.typography.bodyMedium)
            Text(
                output.summary.codecText(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            output.timeNeeded?.let {
                Text(
                    it.minutesText(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    if (resolving) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
    LinearProgressIndicator(
        progress = { output.storageShare },
        modifier = Modifier.fillMaxWidth().height(6.dp),
        color = if (short) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
        strokeCap = StrokeCap.Round,
        drawStopIndicator = {},
    )
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            output.needed?.let { stringResource(R.string.video_save_storage_short, it.text(), output.free.text()) }
                ?: stringResource(R.string.video_save_free_space, output.free.text()),
            Modifier.weight(1f),
            style = MaterialTheme.typography.labelMedium,
            color = if (short) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SaveTag(stringResource(output.routeLabel))
    }
}

@Composable
private fun UnwritableMessage(summary: OutputSummary) {
    val described = stringResource(R.string.video_save_summary, summary.sizeAndRate(), summary.codecText())
    CardMessage(stringResource(R.string.video_save_unsupported_output, described))
}

@Composable
private fun ResolvingMessage() {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        CardMessage(stringResource(R.string.video_save_resolving))
    }
}

@Composable
private fun CardMessage(text: String) {
    Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
}

@Composable
internal fun SaveRemedies(output: SheetOutput.Unwritable, onChoose: (OutputPreset.Custom) -> Unit) {
    if (output.remedies.isEmpty()) return
    Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            stringResource(R.string.video_save_unsupported_choices),
            Modifier.padding(horizontal = 16.dp),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            output.remedies.forEach { remedy ->
                SuggestionChip({ onChoose(remedy.applyTo(output.requested)) }, label = { Text(remedy.label()) })
            }
        }
    }
}

@get:StringRes
private val SheetOutput.Writable.routeLabel: Int
    get() = if (lossless) R.string.video_save_no_quality_loss else R.string.video_save_re_encoded
