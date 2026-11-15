// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.core.library

import kotlinx.serialization.Serializable
import org.halogenos.apps.folio.core.media.MediaFile
import org.halogenos.apps.folio.core.media.MediaKey
import org.halogenos.apps.folio.core.viewer.PageStep

@Serializable
data class OpenedView(val view: LibraryView, val current: MediaKey) {
    fun contentIn(library: LibraryState): ViewerContent =
        ViewerContent.of(view.visibleIn(library.media), library.status) { it.libraryItem?.key == current }
}

fun MediaFile.contentIn(library: LibraryState): ViewerContent =
    libraryItem?.let { item -> ViewerContent.of(listOfNotNull(library.media[item.key]), library.status) { true } }
        ?: ViewerContent.Pages(listOf(this), current = 0)

sealed interface ViewerContent {
    data object Loading : ViewerContent

    data object Gone : ViewerContent

    data class Pages(val files: List<MediaFile>, val current: Int) : ViewerContent {
        init {
            require(current in files.indices) { "Page $current is not among ${files.size} pages" }
        }

        val shown: MediaFile get() = files[current]

        val inReach: List<MediaFile>
            get() = listOf(shown) + PageStep.entries.mapNotNull { step -> after(step)?.let(files::get) }

        fun after(step: PageStep): Int? = (current + step.delta).takeIf { it in files.indices }

        companion object {
            val mostInReach: Int = PageStep.entries.size + 1
        }
    }

    companion object {
        fun of(files: List<MediaFile>, status: LibraryStatus, isCurrent: (MediaFile) -> Boolean): ViewerContent =
            files.indexOfFirst(isCurrent).takeIf { it in files.indices }?.let { Pages(files, it) }
                ?: if (status.reading) Loading else Gone
    }
}
