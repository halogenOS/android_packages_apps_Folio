// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.viewer

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import org.halogenos.apps.folio.core.library.AccessRequest
import org.halogenos.apps.folio.store.reads.MediaRead
import org.halogenos.apps.folio.ui.steps.label

internal class FileSteps(val access: AccessRequest, val onRequestAccess: () -> Unit, val onOpenWith: () -> Unit)

@Composable
internal fun FileUnavailable(failure: MediaRead.Failure, steps: FileSteps) =
    FailureOverlay(failure.message, failure.stepWith(steps))

@get:StringRes
internal val MediaRead.Failure.message: Int
    get() = when (this) {
        MediaRead.Missing -> R.string.file_missing
        is MediaRead.Denied -> R.string.file_denied
        is MediaRead.Unsupported -> R.string.file_unsupported
        is MediaRead.Failed -> R.string.file_unreadable
    }

private fun MediaRead.Failure.stepWith(steps: FileSteps): FailureStep? = when (this) {
    is MediaRead.Denied -> FailureStep(steps.access.label, steps.onRequestAccess)
    is MediaRead.Unsupported -> FailureStep(R.string.open_with, steps.onOpenWith)
    MediaRead.Missing, is MediaRead.Failed -> null
}
