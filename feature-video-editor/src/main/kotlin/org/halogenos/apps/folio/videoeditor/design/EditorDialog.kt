// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.design

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider

private val DialogMaxWidth = 560.dp
private const val ACTIONS_IN_ONE_ROW = 2

internal enum class DialogEmphasis {
    PLAIN,
    PRIMARY,
    TONAL,
    DESTRUCTIVE,
}

internal data class DialogAction(
    val label: String,
    val onClick: () -> Unit,
    val enabled: Boolean = true,
    val emphasis: DialogEmphasis = DialogEmphasis.PLAIN,
)

@Composable
internal fun EditorDialog(
    title: String,
    onDismissRequest: () -> Unit,
    actions: List<DialogAction>,
    modifier: Modifier = Modifier,
    message: String? = null,
    content: (@Composable ColumnScope.() -> Unit)? = null,
) {
    Dialog(onDismissRequest, DialogProperties(usePlatformDefaultWidth = false)) {
        DimBehindWindowAsTheEditorScrim()
        ProvideDragFeedback {
            Box(Modifier.fillMaxWidth().padding(EditorSpacing.Margin), contentAlignment = Alignment.Center) {
                Surface(
                    modifier.widthIn(max = DialogMaxWidth).fillMaxWidth(),
                    shape = EditorShapes.Container,
                    color = EditorColors.dock,
                    contentColor = EditorColors.content,
                ) {
                    Column(
                        Modifier.padding(vertical = EditorSpacing.Margin),
                        verticalArrangement = Arrangement.spacedBy(EditorSpacing.Gap),
                    ) {
                        Text(
                            title,
                            Modifier.padding(horizontal = EditorSpacing.Margin).semantics { heading() },
                            style = EditorType.Headline,
                            color = EditorColors.content,
                        )
                        if (message != null || content != null) {
                            Column(
                                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(EditorSpacing.Gap),
                            ) {
                                message?.let { DialogMessage(it) }
                                content?.invoke(this)
                            }
                        }
                        DialogActions(actions)
                    }
                }
            }
        }
    }
}

@Composable
private fun DimBehindWindowAsTheEditorScrim() {
    val window = (LocalView.current.parent as? DialogWindowProvider)?.window ?: return
    val opacity = EditorColors.scrimBehindSheets.alpha
    SideEffect { window.setDimAmount(opacity) }
}

@Composable
private fun DialogMessage(text: String) {
    Text(
        text,
        Modifier.padding(horizontal = EditorSpacing.Margin),
        style = EditorType.Body,
        color = EditorColors.contentVariant,
    )
}

@Composable
private fun DialogActions(actions: List<DialogAction>) {
    val margin = Modifier.fillMaxWidth().padding(horizontal = EditorSpacing.Margin)
    if (actions.size <= ACTIONS_IN_ONE_ROW) {
        Row(margin, horizontalArrangement = Arrangement.spacedBy(EditorSpacing.Gap, Alignment.End)) {
            actions.forEach { DialogButton(it) }
        }
    } else {
        Column(margin, verticalArrangement = Arrangement.spacedBy(EditorSpacing.Gap)) {
            actions.forEach { DialogButton(it, Modifier.fillMaxWidth()) }
        }
    }
}

@Composable
private fun DialogButton(action: DialogAction, modifier: Modifier = Modifier) {
    val button = modifier.heightIn(min = EditorSpacing.Target)
    val label = @Composable { Text(action.label) }
    when (action.emphasis) {
        DialogEmphasis.PLAIN ->
            TextButton(action.onClick, button, action.enabled, colors = EditorButtonColors.text()) { label() }
        DialogEmphasis.PRIMARY ->
            Button(action.onClick, button, action.enabled, colors = EditorButtonColors.filled()) { label() }
        DialogEmphasis.TONAL ->
            FilledTonalButton(action.onClick, button, action.enabled, colors = EditorButtonColors.tonal()) { label() }
        DialogEmphasis.DESTRUCTIVE -> FilledTonalButton(
            action.onClick,
            button,
            action.enabled,
            colors = EditorButtonColors.tonal(EditorColors.destructiveContainer, EditorColors.onDestructiveContainer),
        ) { label() }
    }
}
