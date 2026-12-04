// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.core.library

import kotlinx.serialization.Serializable
import org.halogenos.apps.folio.core.media.MediaFile
import org.halogenos.apps.folio.core.media.MediaItem
import org.halogenos.apps.folio.core.media.MediaKey
import org.halogenos.apps.folio.core.media.MediaKind

enum class MediaAction(val asksBeforeRunning: Boolean) {
    FAVORITE(asksBeforeRunning = false),
    UNFAVORITE(asksBeforeRunning = false),
    TRASH(asksBeforeRunning = false),
    RESTORE(asksBeforeRunning = false),
    DELETE(asksBeforeRunning = true),
    ;

    val undo: MediaAction?
        get() = when (this) {
            TRASH -> RESTORE
            FAVORITE, UNFAVORITE, RESTORE, DELETE -> null
        }

    companion object {
        fun availableFor(items: List<MediaItem>): List<MediaAction> = when {
            items.all(MediaItem::trashed) -> listOf(RESTORE, DELETE)
            items.all(MediaItem::favorite) -> listOf(UNFAVORITE, TRASH)
            else -> listOf(FAVORITE, TRASH)
        }
    }
}

fun sharable(files: Collection<MediaFile>): Boolean = files.none { it.libraryItem?.trashed == true }

fun editable(file: MediaFile): Boolean =
    when (file.kind) {
        MediaKind.IMAGE -> true
        MediaKind.VIDEO -> file.libraryItem != null
    }

data class ActionRequest(val action: MediaAction, val keys: List<MediaKey>) {
    init {
        require(keys.isNotEmpty()) { "An action needs items" }
    }

    companion object {
        fun availableFor(files: List<MediaFile>): List<ActionRequest> {
            val items = files.map { it.libraryItem ?: return emptyList() }.ifEmpty { return emptyList() }
            val keys = items.map(MediaItem::key)
            return MediaAction.availableFor(items).map { ActionRequest(it, keys) }
        }
    }
}

enum class ActionOutcome {
    COMPLETED,
    CANCELLED,
    FAILED,
}

@Serializable
data class ActionProgress(val action: MediaAction, val batches: List<List<MediaKey>>, val confirmed: Int = 0) {
    init {
        require(batches.isNotEmpty() && batches.none(List<MediaKey>::isEmpty)) { "An action needs items" }
        require(confirmed in 0..<batches.size) { "Batch $confirmed of ${batches.size} cannot be awaiting consent" }
    }

    val pending: List<MediaKey> get() = batches[confirmed]

    fun confirm(): ActionStep =
        if (confirmed + 1 < batches.size) ActionStep.Next(copy(confirmed = confirmed + 1))
        else ActionStep.Ended(end(ActionOutcome.COMPLETED))

    fun end(outcome: ActionOutcome): ActionNotice {
        val done = if (outcome == ActionOutcome.COMPLETED) batches.size else confirmed
        return ActionNotice(action, outcome, batches.take(done).flatten(), batches.drop(done).flatten())
    }

    companion object {
        fun start(request: ActionRequest, batchSize: Int): ActionProgress =
            ActionProgress(request.action, request.keys.distinct().chunked(batchSize))
    }
}

sealed interface ActionStep {
    data class Next(val progress: ActionProgress) : ActionStep

    data class Ended(val notice: ActionNotice) : ActionStep
}

sealed interface NextStep {
    val request: ActionRequest

    data class Undo(override val request: ActionRequest) : NextStep

    data class Retry(override val request: ActionRequest) : NextStep
}

data class ActionNotice(
    val action: MediaAction,
    val outcome: ActionOutcome,
    val changed: List<MediaKey>,
    val unchanged: List<MediaKey>,
) {
    val nextStep: NextStep?
        get() = when (outcome) {
            ActionOutcome.FAILED -> NextStep.Retry(ActionRequest(action, unchanged))
            ActionOutcome.COMPLETED, ActionOutcome.CANCELLED ->
                action.undo?.takeIf { changed.isNotEmpty() }?.let { NextStep.Undo(ActionRequest(it, changed)) }
        }
}
