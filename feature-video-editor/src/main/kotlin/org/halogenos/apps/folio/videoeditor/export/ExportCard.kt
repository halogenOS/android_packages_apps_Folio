// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.export

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import java.math.RoundingMode
import java.text.NumberFormat
import org.halogenos.apps.folio.engine.export.progress.ExportProgress
import org.halogenos.apps.folio.engine.export.progress.ExportTimeLeft
import org.halogenos.apps.folio.ui.R as UiR
import org.halogenos.apps.folio.ui.extensions.androidx.compose.ui.text.tabular
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.state.EditorState

private val CardShape = RoundedCornerShape(28.dp)
private val BarShape = RoundedCornerShape(4.dp)

internal class ExportCardActions(
    val stop: () -> Unit,
    val retry: () -> Unit,
    val backToEditing: () -> Unit,
    val keepInBackground: () -> Unit,
)

@Composable
internal fun ExportCard(export: EditorState.Export, actions: ExportCardActions, modifier: Modifier = Modifier) {
    var confirmingStop by rememberSaveable(export is EditorState.Exporting) { mutableStateOf(false) }
    val title = stringResource(export.kind.title(export.noticeState))
    val text = statusText(export)
    BackHandler(enabled = export is EditorState.Exporting) { confirmingStop = true }
    Box(modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        ExportAnnouncements(export.announcement, text)
        Surface(
            Modifier.widthIn(max = 480.dp).fillMaxWidth(),
            shape = CardShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
        ) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                CardTitle(title, export.progress)
                when (export) {
                    is EditorState.Exporting ->
                        RunningContent(export.progress, title, text, stopEnabled = true) { confirmingStop = true }
                    is EditorState.Stopping -> RunningContent(export.progress, title, text, stopEnabled = false) {}
                    is EditorState.Failed -> FailedContent(
                        LocalContext.current.textOf(export.reason),
                        actions.retry.takeIf { export.reason.retryable },
                        actions.backToEditing,
                    )
                }
            }
        }
    }
    if (export is EditorState.Exporting && confirmingStop) {
        StopDialog(export, actions, onKeep = { confirmingStop = false })
    }
}

@Composable
private fun CardTitle(title: String, progress: ExportProgress?) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(focus) { focus.requestFocus() }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            title,
            Modifier.weight(1f).focusRequester(focus).focusable().semantics { heading() },
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        progress?.let {
            Text(
                it.percentText(),
                style = MaterialTheme.typography.displaySmall.tabular(),
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun RunningContent(
    progress: ExportProgress,
    title: String,
    text: ExportStatusText,
    stopEnabled: Boolean,
    onStop: () -> Unit,
) {
    val percent = progress.percentText()
    LinearProgressIndicator(
        progress = { progress.shown },
        modifier = Modifier.fillMaxWidth().height(8.dp).clearAndSetSemantics {
            contentDescription = title
            stateDescription = percent
            progressBarRangeInfo = ProgressBarRangeInfo(progress.shown, 0f..1f)
        },
        strokeCap = StrokeCap.Round,
        gapSize = 4.dp,
        drawStopIndicator = {},
    )
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            text.status?.let {
                Text(it, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            }
            text.timeLeft?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        OutlinedButton(onStop, enabled = stopEnabled) { Text(stringResource(R.string.export_stop)) }
    }
    text.hot?.let {
        Surface(color = MaterialTheme.colorScheme.tertiaryContainer, shape = BarShape) {
            Text(
                it,
                Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
            )
        }
    }
}

@Composable
private fun FailedContent(message: String, onRetry: (() -> Unit)?, onBackToEditing: () -> Unit) {
    Text(message, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
        TextButton(onBackToEditing) { Text(stringResource(R.string.video_result_back_to_editing)) }
        onRetry?.let { Button(it) { Text(stringResource(UiR.string.retry)) } }
    }
}

@Composable
private fun StopDialog(export: EditorState.Exporting, actions: ExportCardActions, onKeep: () -> Unit) {
    AlertDialog(
        onDismissRequest = onKeep,
        title = { Text(stringResource(R.string.video_export_stop_title)) },
        text = { Text(stringResource(export.kind.stopMessage)) },
        confirmButton = {
            Column(horizontalAlignment = Alignment.End) {
                TextButton(onKeep) { Text(stringResource(R.string.video_export_stop_keep)) }
                TextButton({
                    onKeep()
                    actions.keepInBackground()
                }) { Text(stringResource(R.string.video_export_stop_background)) }
                TextButton(
                    {
                        onKeep()
                        actions.stop()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text(stringResource(R.string.export_stop)) }
            }
        },
    )
}

@Composable
private fun statusText(export: EditorState.Export): ExportStatusText = when (export) {
    is EditorState.Exporting -> ExportStatusText(
        status = export.progress.cardLabel?.let { stringResource(it) },
        timeLeft = timeLeftText(export.progress.timeLeft),
        hot = stringResource(R.string.video_export_hot).takeIf { export.progress.hot },
    )
    is EditorState.Stopping -> ExportStatusText(stringResource(R.string.video_export_stage_stopping))
    is EditorState.Failed -> ExportStatusText(LocalContext.current.textOf(export.reason))
}

@Composable
private fun timeLeftText(timeLeft: ExportTimeLeft): String? = when (timeLeft) {
    ExportTimeLeft.Warming -> null
    ExportTimeLeft.Slow -> stringResource(R.string.video_export_time_slow)
    is ExportTimeLeft.Seconds ->
        pluralStringResource(R.plurals.video_export_seconds_left, Math.toIntExact(timeLeft.count), timeLeft.count)
    is ExportTimeLeft.Minutes ->
        pluralStringResource(R.plurals.video_export_minutes_left, Math.toIntExact(timeLeft.count), timeLeft.count)
}

private fun ExportProgress.percentText(): String =
    NumberFormat.getPercentInstance().apply { roundingMode = RoundingMode.DOWN }.format(shown)

private val EditorState.Export.progress: ExportProgress?
    get() = when (this) {
        is EditorState.Exporting -> progress
        is EditorState.Stopping -> progress
        is EditorState.Failed -> null
    }
