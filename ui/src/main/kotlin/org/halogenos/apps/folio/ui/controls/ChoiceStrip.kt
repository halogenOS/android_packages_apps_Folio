// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.ui.controls

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp

private val chipMaxWidth = 224.dp

@Composable
fun <T> ChoiceStrip(
    choices: List<T>,
    selected: T,
    enabled: Boolean,
    @StringRes description: Int,
    label: (T) -> Int,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    value: @Composable (T) -> String? = { null },
) {
    val state = rememberLazyListState(choices.indexOf(selected).coerceAtLeast(0))
    val stripDescription = stringResource(description)
    LaunchedEffect(selected) { state.animateScrollToItem(choices.indexOf(selected).coerceAtLeast(0)) }
    LazyRow(
        state = state,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier.semantics { contentDescription = stripDescription },
    ) {
        items(choices) { choice ->
            Choice(stringResource(label(choice)), choice == selected, enabled, value(choice)) { onSelect(choice) }
        }
    }
}

@Composable
private fun Choice(text: String, selected: Boolean, enabled: Boolean, value: String?, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val foreground = if (selected) colors.onPrimaryContainer else Color.White
    Row(
        Modifier.widthIn(max = chipMaxWidth)
            .heightIn(min = touchTarget)
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) colors.primaryContainer else Color.Transparent)
            .selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .semantics { value?.let { stateDescription = it } }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text,
            color = foreground.copy(alpha = if (enabled) 1f else DISABLED_CONTENT_ALPHA),
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.weight(1f, fill = false),
        )
        value?.let { Text(it, color = colors.primary, style = MaterialTheme.typography.labelLarge) }
    }
}
