// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.save

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import org.halogenos.apps.folio.engine.export.run.SavedMedia

internal fun SavedMedia.openIntent(): Intent = Intent(Intent.ACTION_VIEW)
    .setDataAndType(uri.toUri(), type.value)
    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)

internal fun Context.open(media: SavedMedia): Boolean = try {
    startActivity(media.openIntent())
    true
} catch (_: ActivityNotFoundException) {
    false
}
