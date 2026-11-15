// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.workspace

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import org.halogenos.apps.folio.edit.document.EditScope
import org.halogenos.apps.folio.edit.document.ScopeKind
import org.halogenos.apps.folio.ui.AppIcon
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.design.EditorIconButton
import org.halogenos.apps.folio.videoeditor.design.EditorSheet
import org.halogenos.apps.folio.videoeditor.design.EditorSpacing
import org.halogenos.apps.folio.videoeditor.design.EditorType
import org.halogenos.apps.folio.videoeditor.design.FadeAxis
import org.halogenos.apps.folio.videoeditor.design.FontScaleLimit
import org.halogenos.apps.folio.videoeditor.design.InfoLine
import org.halogenos.apps.folio.videoeditor.design.LocalScopeControl
import org.halogenos.apps.folio.videoeditor.design.dimmedWhileDragging
import org.halogenos.apps.folio.videoeditor.design.fadingEdges
import org.halogenos.apps.folio.videoeditor.session.SessionToolHost
import org.halogenos.apps.folio.videoeditor.tools.Availability
import org.halogenos.apps.folio.videoeditor.tools.PreviewStage
import org.halogenos.apps.folio.videoeditor.tools.ScopeChoice
import org.halogenos.apps.folio.videoeditor.tools.TemporaryPanel
import org.halogenos.apps.folio.videoeditor.tools.ToolHost
import org.halogenos.apps.folio.videoeditor.tools.ToolSelection
import org.halogenos.apps.folio.videoeditor.tools.text

@Composable
internal fun VideoToolPanel(
    selection: ToolSelection,
    host: SessionToolHost,
    stage: PreviewStage,
    fixedRowOnly: Boolean,
    temporaryPanel: TemporaryPanel?,
    modifier: Modifier = Modifier,
) {
    CompositionLocalProvider(LocalScopeControl provides scopeControl(selection, host)) {
        if (temporaryPanel != null) {
            val inside = stage.insideTemporaryPanel
            val panelHost = host.withStage(inside)
            TemporaryToolPanel(panelHost, inside::closeTemporaryPanel, temporaryPanel, fixedRowOnly, modifier)
        } else {
            ToolPanel(selection, host, fixedRowOnly, modifier)
        }
    }
}

@Composable
private fun ToolPanel(selection: ToolSelection, host: ToolHost, fixedRowOnly: Boolean, modifier: Modifier) {
    val tool = selection.tool
    var controlsSheet by rememberSaveable(tool.key) { mutableStateOf(false) }
    Column(modifier) {
        when (val availability = tool.availability(selection.context)) {
            is Availability.Blocked -> {
                PinnedRowSlot(fixedHeight = true) {
                    InfoLine(availability.text(), Modifier.padding(horizontal = EditorSpacing.Margin))
                }
                if (!fixedRowOnly) ScrollingControls(Modifier.weight(1f)) { tool.BlockedPanel(host, availability) }
            }
            Availability.Available -> {
                PinnedRowSlot(fixedHeight = fixedRowOnly) {
                    Box(Modifier.weight(1f)) { tool.PinnedRow(host) }
                    if (fixedRowOnly) ToolControlsButton(Modifier.padding(end = EditorSpacing.Margin)) {
                        controlsSheet = true
                    }
                }
                if (!fixedRowOnly) ScrollingControls(Modifier.weight(1f)) { tool.Panel(host) }
            }
        }
    }
    if (fixedRowOnly && controlsSheet) ToolControlsSheet({ controlsSheet = false }) { tool.Panel(host) }
}

private fun scopeControl(selection: ToolSelection, host: ToolHost): (@Composable () -> Unit)? {
    val part = selection.context.selection
    val scoped = selection.tool.modules.any { ScopeKind.PART in it.scopes }
    if (part == null || !scoped) return null
    val partNumber = selection.context.document.cuts.sections.indexOfFirst { it.source == part } + 1
    return {
        val scope by host.scope.collectAsState()
        val chosen = if (scope is EditScope.Part) ScopeChoice.SELECTED_PART else ScopeChoice.WHOLE
        ScopeChip(chosen, partNumber, host::chooseScope)
    }
}

@Composable
private fun PinnedRowSlot(fixedHeight: Boolean, content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .then(if (fixedHeight) Modifier.height(SlotHeights.FixedRowPanel) else Modifier)
            .dimmedWhileDragging(),
        horizontalArrangement = Arrangement.spacedBy(EditorSpacing.Gap),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Composable
private fun ScrollingControls(modifier: Modifier, content: @Composable () -> Unit) {
    val scroll = rememberScrollState()
    Column(
        modifier.fillMaxWidth().fadingEdges(scroll, FadeAxis.VERTICAL).verticalScroll(scroll),
        verticalArrangement = Arrangement.Center,
    ) {
        content()
    }
}

@Composable
private fun TemporaryToolPanel(
    host: ToolHost,
    close: () -> Unit,
    panel: TemporaryPanel,
    fixedRowOnly: Boolean,
    modifier: Modifier,
) {
    BackHandler(onBack = close)
    Column(modifier) {
        TemporaryPanelRow(close) { if (!fixedRowOnly) panel.choices(this, host) }
        if (!fixedRowOnly) ScrollingControls(Modifier.weight(1f)) { panel.controls(host) }
    }
    if (fixedRowOnly) {
        ToolControlsSheet(close) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = EditorSpacing.Margin),
                horizontalArrangement = Arrangement.spacedBy(EditorSpacing.Gap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                panel.choices(this, host)
            }
            panel.controls(host)
        }
    }
}

@Composable
private fun TemporaryPanelRow(onDone: () -> Unit, choices: @Composable RowScope.() -> Unit) {
    FontScaleLimit {
        PinnedRowSlot(fixedHeight = true) {
            Row(
                Modifier.weight(1f).padding(start = EditorSpacing.Margin),
                horizontalArrangement = Arrangement.spacedBy(EditorSpacing.Gap),
                verticalAlignment = Alignment.CenterVertically,
                content = choices,
            )
            TextButton(onDone, Modifier.padding(end = EditorSpacing.Margin).height(EditorSpacing.Target)) {
                Text(stringResource(R.string.video_editor_done), style = EditorType.Title)
            }
        }
    }
}

@Composable
private fun ToolControlsButton(modifier: Modifier, onClick: () -> Unit) {
    EditorIconButton(AppIcon.SETTINGS, R.string.video_editor_tool_controls, enabled = true, onClick, modifier)
}

@Composable
private fun ToolControlsSheet(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    EditorSheet(onDismiss) {
        Text(
            stringResource(R.string.video_editor_tool_controls_title),
            Modifier.padding(horizontal = EditorSpacing.Margin).semantics { heading() },
            style = EditorType.Title,
        )
        Column(Modifier.verticalScroll(rememberScrollState()).padding(EditorSpacing.Gap)) { content() }
    }
}
