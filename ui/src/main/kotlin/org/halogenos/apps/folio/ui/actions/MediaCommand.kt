// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.ui.actions

import androidx.annotation.StringRes
import org.halogenos.apps.folio.core.library.ActionRequest
import org.halogenos.apps.folio.core.library.MediaAction
import org.halogenos.apps.folio.core.library.sharable
import org.halogenos.apps.folio.core.media.MediaFile
import org.halogenos.apps.folio.ui.AppIcon
import org.halogenos.apps.folio.ui.R

sealed interface MediaCommand {
    val icon: AppIcon

    @get:StringRes val label: Int

    val runsWhileBusy: Boolean

    val highlighted: Boolean

    data class Share(val files: List<MediaFile>) : MediaCommand {
        override val icon get() = AppIcon.SHARE
        override val label get() = R.string.share
        override val runsWhileBusy get() = true
        override val highlighted get() = false
    }

    data class Act(val request: ActionRequest) : MediaCommand {
        override val icon get() = request.action.icon
        override val label get() = request.action.label
        override val runsWhileBusy get() = false
        override val highlighted get() = request.action == MediaAction.UNFAVORITE
    }

    companion object {
        fun availableFor(files: List<MediaFile>): List<MediaCommand> =
            listOfNotNull(Share(files).takeIf { sharable(files) }) + ActionRequest.availableFor(files).map(::Act)
    }
}

val MediaAction.icon: AppIcon
    get() = when (this) {
        MediaAction.FAVORITE, MediaAction.UNFAVORITE -> AppIcon.FAVORITE
        MediaAction.TRASH, MediaAction.DELETE -> AppIcon.TRASH
        MediaAction.RESTORE -> AppIcon.RESTORE
    }

@get:StringRes
val MediaAction.label: Int
    get() = when (this) {
        MediaAction.FAVORITE -> R.string.favorite
        MediaAction.UNFAVORITE -> R.string.unfavorite
        MediaAction.TRASH -> R.string.move_trash
        MediaAction.RESTORE -> R.string.restore
        MediaAction.DELETE -> R.string.delete_permanently
    }
