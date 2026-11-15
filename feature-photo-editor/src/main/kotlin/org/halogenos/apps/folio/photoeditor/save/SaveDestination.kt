// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.photoeditor.save

import android.net.Uri
import java.io.IOException
import org.halogenos.apps.folio.core.media.ContentUri
import org.halogenos.apps.folio.core.media.MimeType

sealed interface SaveDestination {
    data object LibraryCopy : SaveDestination

    data class Requested(val output: ContentUri) : SaveDestination
}

data class SavedPhoto(val uri: Uri, val type: MimeType)

enum class SaveFailure {
    UNREADABLE_SOURCE,
    UNSUPPORTED_OUTPUT,
    OUTPUT_IS_SOURCE,
    TOO_LARGE,
    NOT_WRITTEN,
}

sealed interface SaveResult {
    data class Saved(val photo: SavedPhoto) : SaveResult

    data class Failed(val failure: SaveFailure, val cause: Throwable?) : SaveResult
}

sealed interface SaveState {
    data object Idle : SaveState

    data object Saving : SaveState

    data class Failed(val failure: SaveFailure, val cause: Throwable?) : SaveState
}

internal class SaveException(val failure: SaveFailure, cause: Throwable? = null) :
    Exception("The photo was not saved: $failure", cause)

internal inline fun <T> failingAs(failure: SaveFailure, block: () -> T): T =
    try {
        block()
    } catch (cause: IOException) {
        throw SaveException(failure, cause)
    }

internal inline fun <T> providerCall(failure: SaveFailure, block: () -> T): T =
    try {
        block()
    } catch (cause: IOException) {
        throw SaveException(failure, cause)
    } catch (cause: RuntimeException) {
        throw SaveException(failure, cause)
    }
