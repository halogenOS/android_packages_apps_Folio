// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.library.screen

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import org.halogenos.apps.folio.core.library.LibraryView
import org.halogenos.apps.folio.core.library.MimePattern
import org.halogenos.apps.folio.core.library.PickerRequest
import org.halogenos.apps.folio.core.media.MediaItem
import org.halogenos.apps.folio.library.R
import org.halogenos.apps.folio.ui.actions.MediaCommand

internal class ChoiceBar(
    val chosen: List<MediaItem>,
    val busy: Boolean,
    val onCommand: (MediaCommand) -> Unit,
    val onPick: (List<MediaItem>) -> Unit,
)

internal sealed interface ChoiceMode {
    val accepted: List<MimePattern>
    val dragEnabled: Boolean get() = true

    @StringRes
    fun title(page: LibraryPage): Int = R.string.choose_media

    fun open(item: MediaItem, view: LibraryView, state: LibraryScreenState, requests: LibraryRequests)

    fun toggle(item: MediaItem, state: LibraryScreenState, requests: LibraryRequests) = state.toggle(item.key)

    @Composable
    fun BottomBar(state: LibraryScreenState, bar: ChoiceBar)

    data object Browse : ChoiceMode {
        override val accepted = listOf(MimePattern.ANY)

        override fun title(page: LibraryPage) = page.destination.label

        override fun open(
            item: MediaItem,
            view: LibraryView,
            state: LibraryScreenState,
            requests: LibraryRequests,
        ) = requests.onOpen(item, view)

        @Composable
        override fun BottomBar(state: LibraryScreenState, bar: ChoiceBar) = when (state.selection) {
            is Selection.Active -> SelectionBar(bar.chosen, bar.busy, bar.onCommand)
            Selection.None -> DestinationBar(state.page.destination, state::navigate)
        }
    }

    data class PickOne(val request: PickerRequest) : ChoiceMode {
        override val accepted get() = request.accepted
        override val dragEnabled get() = false

        override fun open(
            item: MediaItem,
            view: LibraryView,
            state: LibraryScreenState,
            requests: LibraryRequests,
        ) = requests.onPick(listOf(item))

        override fun toggle(item: MediaItem, state: LibraryScreenState, requests: LibraryRequests) =
            requests.onPick(listOf(item))

        @Composable
        override fun BottomBar(state: LibraryScreenState, bar: ChoiceBar) = Unit
    }

    data class PickMany(val request: PickerRequest) : ChoiceMode {
        override val accepted get() = request.accepted

        override fun open(
            item: MediaItem,
            view: LibraryView,
            state: LibraryScreenState,
            requests: LibraryRequests,
        ) = state.toggle(item.key)

        @Composable
        override fun BottomBar(state: LibraryScreenState, bar: ChoiceBar) {
            if (bar.chosen.isNotEmpty()) PickBar { bar.onPick(bar.chosen) }
        }
    }

    companion object {
        fun of(picker: PickerRequest?): ChoiceMode = when {
            picker == null -> Browse
            picker.multiple -> PickMany(picker)
            else -> PickOne(picker)
        }
    }
}
