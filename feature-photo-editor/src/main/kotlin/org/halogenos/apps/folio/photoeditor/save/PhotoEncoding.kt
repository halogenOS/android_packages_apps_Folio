// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.photoeditor.save

import android.graphics.Bitmap
import org.halogenos.apps.folio.core.media.MediaKind
import org.halogenos.apps.folio.core.media.MimeType

private const val ARTEFACT_FREE_JPEG_QUALITY = 95
private const val IGNORED_LOSSLESS_QUALITY = 100

enum class PhotoEncoding(
    val type: MimeType,
    val extension: String,
    val format: Bitmap.CompressFormat,
    val quality: Int,
    val alpha: Boolean,
) {
    JPEG(MimeType("image/jpeg"), "jpg", Bitmap.CompressFormat.JPEG, ARTEFACT_FREE_JPEG_QUALITY, alpha = false),
    PNG(MimeType("image/png"), "png", Bitmap.CompressFormat.PNG, IGNORED_LOSSLESS_QUALITY, alpha = true),
    WEBP(MimeType("image/webp"), "webp", Bitmap.CompressFormat.WEBP_LOSSLESS, IGNORED_LOSSLESS_QUALITY, alpha = true),
    ;

    companion object {
        fun copying(source: MimeType?): PhotoEncoding = if (source == PNG.type) PNG else JPEG

        fun requested(output: MimeType?, source: MimeType?): PhotoEncoding? =
            when (val image = output?.takeIf { it.kind == MediaKind.IMAGE }) {
                null -> copying(source)
                else -> entries.singleOrNull { it.type == image }
            }
    }
}
