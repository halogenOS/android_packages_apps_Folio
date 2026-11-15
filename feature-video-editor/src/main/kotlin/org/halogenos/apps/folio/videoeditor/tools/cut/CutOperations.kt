// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools.cut

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.halogenos.apps.folio.edit.video.RemoveResult
import org.halogenos.apps.folio.edit.video.VideoSection
import org.halogenos.apps.folio.videoeditor.session.OpenedVideo
import org.halogenos.apps.folio.videoeditor.session.ToolServices
import org.halogenos.apps.folio.videoeditor.session.WorkspaceDialog

@OptIn(ExperimentalCoroutinesApi::class)
internal class CutOperations(private val services: ToolServices) {
    private val mutablePending = MutableStateFlow(false)

    val pending: StateFlow<Boolean> = mutablePending.asStateFlow()

    val selectedSection: StateFlow<VideoSection?> = openedFlow(initial = null) { it.selectedSection }

    val removal: StateFlow<RemoveResult?> = openedFlow(initial = null) { video ->
        combine(video.document, video.selection) { document, part ->
            part?.let { document.cuts.remove(it, video.facts.frames) }
        }
    }

    private val shownState = services.clocks.flatMapLatest { it?.source?.state ?: flowOf(null) }

    val availability: StateFlow<CutAvailability> = openedFlow(CutAvailability.Loading) { video ->
        combine(video.document, shownState) { document, state ->
            document.cuts.cutAvailability(video.facts.frames, state)
        }
    }

    fun cutAtShownFrame() {
        val video = services.opened.value ?: return
        val transport = services.clocks.value?.source ?: return
        if (pending.value || availability.value is CutAvailability.Unavailable) return
        mutablePending.value = true
        services.scope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                transport.settle()?.let(video::cutAt)
            } finally {
                mutablePending.value = false
            }
        }
    }

    fun removeSelected() = services.opened.value?.removeSelected()

    fun restoreSelected() = services.opened.value?.restoreSelected()

    fun clearSelection() = services.opened.value?.select(null)

    fun showSections() = services.dialogs.show(WorkspaceDialog.Sections)

    fun showExactTimes() = services.dialogs.show(WorkspaceDialog.ExactTimes)

    private fun <T> openedFlow(initial: T, of: (OpenedVideo) -> Flow<T>): StateFlow<T> =
        services.opened.flatMapLatest { video -> video?.let(of) ?: flowOf(initial) }
            .stateIn(services.scope, SharingStarted.Eagerly, initial)
}
