// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.library.screen

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.halogenos.apps.folio.core.library.GridDensity
import org.halogenos.apps.folio.core.library.MediaFilter
import org.halogenos.apps.folio.library.R
import org.halogenos.apps.folio.ui.AppIcon
import org.halogenos.apps.folio.ui.AppIconImage
import org.halogenos.apps.folio.ui.HeaderNavigation
import org.halogenos.apps.folio.ui.IconAction
import org.halogenos.apps.folio.ui.ScreenHeader
import org.halogenos.apps.folio.ui.R as UiR

internal val MediaFilter.label: Int
    get() = when (this) {
        MediaFilter.ALL -> R.string.filter_all
        MediaFilter.PHOTOS -> R.string.filter_photos
        MediaFilter.VIDEOS -> R.string.filter_videos
    }

internal val GridDensity.label: Int
    get() = when (this) {
        GridDensity.SMALL -> R.string.density_small
        GridDensity.MEDIUM -> R.string.density_medium
        GridDensity.LARGE -> R.string.density_large
    }

@Composable
internal fun LibraryToolbar(
    title: String,
    selectedCount: Int,
    state: LibraryScreenState,
    density: GridDensity,
    onDensity: (GridDensity) -> Unit,
    onSelectAll: () -> Unit,
) {
    if (state.selection is Selection.Active) {
        ScreenHeader(
            pluralStringResource(R.plurals.selected_count, selectedCount, selectedCount),
            HeaderNavigation(AppIcon.CLOSE, UiR.string.cancel, state::endSelection),
        ) {
            IconAction(AppIcon.CHECK, R.string.select_all, onClick = onSelectAll)
        }
        return
    }
    val back = state.page.back?.let { HeaderNavigation.back(state::goBack) }
    ScreenHeader(title, back) {
        ChoiceMenu(
            AppIcon.FILTER,
            R.string.media_filter,
            MediaFilter.entries,
            state.filter,
            MediaFilter::label,
            state::filterBy,
        )
        ChoiceMenu(AppIcon.DENSITY, R.string.density, GridDensity.entries, density, GridDensity::label, onDensity)
        IconAction(AppIcon.SETTINGS, R.string.settings, onClick = state::openSettings)
    }
}

@Composable
private fun <T> ChoiceMenu(
    icon: AppIcon,
    @StringRes label: Int,
    options: List<T>,
    selected: T,
    optionLabel: (T) -> Int,
    onChoose: (T) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconAction(icon, label) { open = true }
        DropdownMenu(open, onDismissRequest = { open = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(stringResource(optionLabel(option))) },
                    onClick = {
                        open = false
                        onChoose(option)
                    },
                    leadingIcon = {
                        Box(Modifier.size(24.dp)) { if (option == selected) AppIconImage(AppIcon.CHECK) }
                    },
                )
            }
        }
    }
}

@Composable
internal fun SearchField(text: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        text,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        placeholder = { Text(stringResource(R.string.search_hint)) },
        leadingIcon = { AppIconImage(AppIcon.SEARCH) },
        singleLine = true,
    )
}

@Composable
internal fun Notice(text: String, @StringRes action: Int, onAction: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text,
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextButton(onClick = onAction) { Text(stringResource(action)) }
    }
}
