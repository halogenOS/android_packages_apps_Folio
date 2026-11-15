// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio

import android.content.ClipData
import android.content.Intent
import android.net.Uri
import org.halogenos.apps.folio.core.media.MimeType

internal fun editResultOf(saved: Uri, type: MimeType): Intent = Intent().setDataAndType(saved, type.value).apply {
    clipData = ClipData.newRawUri(null, saved)
    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
}
