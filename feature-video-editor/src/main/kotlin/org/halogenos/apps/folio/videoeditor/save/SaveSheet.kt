// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.save

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import org.halogenos.apps.folio.edit.output.OutputPreset
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.output.SheetOutput
import org.halogenos.apps.folio.videoeditor.tools.SaveRow
import org.halogenos.apps.folio.videoeditor.tools.SaveRowPlacement
import org.halogenos.apps.folio.videoeditor.tools.ToolHost
import org.halogenos.apps.folio.videoeditor.tools.text

internal class SaveSheetActions(
    val dismiss: () -> Unit,
    val setOutput: (OutputPreset) -> Unit,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SaveSheet(model: SaveSheetModel, start: ExportStart, actions: SaveSheetActions, host: ToolHost?) {
    ModalBottomSheet(actions.dismiss) {
        Column(Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                SaveBody(model, actions, host)
            }
            SaveFooter(model, start, actions)
        }
    }
}

@Composable
private fun SaveBody(model: SaveSheetModel, actions: SaveSheetActions, host: ToolHost?) {
    Text(
        stringResource(R.string.video_save_sheet_title),
        Modifier.padding(horizontal = 16.dp).padding(bottom = 16.dp).semantics { heading() },
        style = MaterialTheme.typography.headlineSmall,
    )
    SaveRows(model.rows.filter { it.placement == SaveRowPlacement.BEFORE_SUMMARY }, model.output, host)
    SaveSummaryCard(model, actions.setOutput)
    (model.output as? SheetOutput.Unwritable)?.let { SaveRemedies(it, actions.setOutput) }
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val writable = model.output as? SheetOutput.Writable
        if (writable?.softwareOnly == true && writable.timeNeeded == null) {
            InfoLine(stringResource(R.string.video_save_software_estimate))
        }
        model.notes.forEach { InfoLine(it.text()) }
        model.badges.forEach { InfoLine(it.text()) }
    }
    SaveRows(model.rows.filter { it.placement == SaveRowPlacement.AFTER_SUMMARY }, model.output, host)
    Spacer(Modifier.height(16.dp))
}

@Composable
private fun SaveRows(rows: List<SaveRow>, output: SheetOutput, host: ToolHost?) {
    rows.forEach { row ->
        when (row) {
            is SaveRow.Custom -> host?.let { row.content(it, output) }
            is SaveRow.Valued -> Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    stringResource(row.label),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(row.value.text(), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

@Composable
private fun SaveFooter(model: SaveSheetModel, start: ExportStart, actions: SaveSheetActions) {
    val reason = model.blockText()
    Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
        HorizontalDivider()
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            reason?.takeIf { model.block?.inFooter == true }?.let { InfoLine(it, MaterialTheme.colorScheme.error) }
            if (start.asksForNotifications) InfoLine(stringResource(R.string.video_save_notification_rationale))
            Button(
                start::start,
                Modifier.fillMaxWidth().heightIn(min = 56.dp).semantics { reason?.let { stateDescription = it } },
                enabled = model.canSave,
            ) {
                Text(stringResource(R.string.video_save_copy), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
private fun InfoLine(text: String, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = color)
}
