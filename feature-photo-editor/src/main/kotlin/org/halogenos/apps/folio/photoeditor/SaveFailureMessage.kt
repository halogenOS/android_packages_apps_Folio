// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.photoeditor

import androidx.annotation.StringRes
import org.halogenos.apps.folio.photoeditor.save.SaveDestination
import org.halogenos.apps.folio.photoeditor.save.SaveFailure

@StringRes
internal fun SaveFailure.message(destination: SaveDestination): Int = when (this) {
    SaveFailure.UNREADABLE_SOURCE -> R.string.editor_save_unreadable_source
    SaveFailure.UNSUPPORTED_OUTPUT -> R.string.editor_save_unsupported_output
    SaveFailure.OUTPUT_IS_SOURCE -> R.string.editor_save_output_is_source
    SaveFailure.TOO_LARGE -> R.string.editor_save_too_large
    SaveFailure.NOT_WRITTEN -> when (destination) {
        SaveDestination.LibraryCopy -> R.string.editor_save_copy_not_written
        is SaveDestination.Requested -> R.string.editor_save_output_not_written
    }
}
