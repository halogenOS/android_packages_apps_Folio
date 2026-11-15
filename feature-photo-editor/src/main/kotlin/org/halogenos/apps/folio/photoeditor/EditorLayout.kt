// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.photoeditor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp

private const val SIDE_PANE_SHARE = 0.45f
private const val CONTROLS_SHARE = 0.4f
private const val UNSELECTED_ALPHA = 0.6f
private const val SELECTED_BACKGROUND_ALPHA = 0.12f
private val sidePaneWidth = 320.dp
private val controlsHeight = 208.dp
private val tabPadding = 16.dp

@Composable
internal fun EditorWorkspace(
    photo: @Composable (Modifier) -> Unit,
    controls: @Composable () -> Unit,
    tabs: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier) {
        val sidePane = minOf(sidePaneWidth, maxWidth * SIDE_PANE_SHARE)
        val controlsLimit = minOf(controlsHeight, maxHeight * CONTROLS_SHARE)
        if (maxWidth > maxHeight) {
            Row(Modifier.fillMaxSize()) {
                photo(Modifier.weight(1f).fillMaxSize())
                Column(Modifier.width(sidePane)) {
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { controls() }
                    tabs()
                }
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                photo(Modifier.weight(1f).fillMaxWidth())
                Column(
                    Modifier.fillMaxWidth()
                        .heightIn(max = controlsLimit)
                        .verticalScroll(rememberScrollState()),
                ) {
                    controls()
                }
                tabs()
            }
        }
    }
}

@Composable
internal fun EditorTabs(section: EditorSection, enabled: Boolean, onSelect: (EditorSection) -> Unit) {
    val labels = EditorSection.entries.map { stringResource(it.label) }
    val style = MaterialTheme.typography.labelLarge
    val measurer = rememberTextMeasurer()
    val widest = with(LocalDensity.current) {
        labels.maxOf { measurer.measure(it, style, softWrap = false).size.width }.toDp()
    }
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        val columns = if (maxWidth / EditorSection.entries.size < widest + tabPadding) 2 else EditorSection.entries.size
        Column {
            EditorSection.entries.zip(labels).chunked(columns).forEach { row ->
                Row(Modifier.fillMaxWidth()) {
                    row.forEach { (entry, label) ->
                        EditorTab(label, entry == section, enabled, Modifier.weight(1f)) { onSelect(entry) }
                    }
                }
            }
        }
    }
}

@Composable
private fun EditorTab(label: String, selected: Boolean, enabled: Boolean, modifier: Modifier, onSelect: () -> Unit) {
    val color = if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = UNSELECTED_ALPHA)
    Row(
        modifier.clip(RoundedCornerShape(20.dp))
            .background(if (selected) color.copy(alpha = SELECTED_BACKGROUND_ALPHA) else Color.Transparent)
            .heightIn(min = 48.dp)
            .clickable(enabled = enabled, role = Role.Tab, onClick = onSelect)
            .semantics { this.selected = selected }
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Text(label, color = color, style = MaterialTheme.typography.labelLarge)
    }
}
