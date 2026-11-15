// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.library.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.halogenos.apps.folio.core.media.MediaItem
import org.halogenos.apps.folio.library.R
import org.halogenos.apps.folio.ui.AppIconImage
import org.halogenos.apps.folio.ui.IconAction
import org.halogenos.apps.folio.ui.actions.MediaCommand

@Composable
internal fun SelectionBar(items: List<MediaItem>, busy: Boolean, onCommand: (MediaCommand) -> Unit) {
    BottomSurface {
        if (items.isNotEmpty()) {
            MediaCommand.availableFor(items).forEach { command ->
                IconAction(command.icon, command.label, enabled = !busy || command.runsWhileBusy) {
                    onCommand(command)
                }
            }
        }
    }
}

@Composable
internal fun PickBar(onPick: () -> Unit) {
    BottomSurface { Button(onClick = onPick) { Text(stringResource(R.string.use_selected)) } }
}

@Composable
private fun BottomSurface(content: @Composable RowScope.() -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 3.dp) {
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            content = content,
        )
    }
}

@Composable
internal fun DestinationBar(current: Destination, onSelect: (Destination) -> Unit) {
    NavigationBar {
        Destination.entries.forEach { destination ->
            NavigationBarItem(
                selected = current == destination,
                onClick = { onSelect(destination) },
                icon = { AppIconImage(destination.icon) },
                label = { Text(stringResource(destination.label)) },
            )
        }
    }
}
