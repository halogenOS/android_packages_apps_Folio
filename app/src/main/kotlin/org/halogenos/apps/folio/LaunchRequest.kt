// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio

import android.content.Intent
import org.halogenos.apps.folio.core.library.MimePattern
import org.halogenos.apps.folio.core.library.PickerRequest
import org.halogenos.apps.folio.core.media.ContentUri
import org.halogenos.apps.folio.store.library.of

sealed interface LaunchRequest {
    data object Browse : LaunchRequest

    data class Pick(val request: PickerRequest) : LaunchRequest

    data class View(val content: ContentUri?) : LaunchRequest

    companion object {
        fun of(intent: Intent): LaunchRequest = when (intent.action) {
            Intent.ACTION_PICK, Intent.ACTION_GET_CONTENT -> Pick(intent.pickerRequest())
            Intent.ACTION_VIEW -> View(intent.data?.let(ContentUri::of))
            else -> Browse
        }

        private fun Intent.pickerRequest(): PickerRequest {
            val types = getStringArrayExtra(Intent.EXTRA_MIME_TYPES)?.toList().orEmpty().ifEmpty { listOfNotNull(type) }
            val patterns = if (types.isEmpty()) listOf(MimePattern.ANY) else types.mapNotNull(MimePattern::parse)
            return PickerRequest(patterns, multiple = getBooleanExtra(Intent.EXTRA_ALLOW_MULTIPLE, false))
        }
    }
}
