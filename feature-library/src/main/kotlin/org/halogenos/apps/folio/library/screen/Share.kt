// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.library.screen

import android.content.ClipData
import android.content.ContentResolver
import android.content.Intent
import org.halogenos.apps.folio.core.library.MimePattern
import org.halogenos.apps.folio.core.media.MediaFile
import org.halogenos.apps.folio.store.library.contentUri

fun List<MediaFile>.toClipData(resolver: ContentResolver): ClipData {
    val clip = ClipData.newUri(resolver, first().name, first().contentUri)
    drop(1).forEach { clip.addItem(ClipData.Item(it.contentUri)) }
    return clip
}

fun shareIntent(resolver: ContentResolver, files: List<MediaFile>): Intent {
    val shared = files.distinctBy(MediaFile::contentUri)
    require(shared.isNotEmpty()) { "Sharing needs at least one file" }
    val uris = shared.map(MediaFile::contentUri)
    val send = uris.singleOrNull()?.let { Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, it) }
        ?: Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
    send.type = MimePattern.covering(shared).value
    send.clipData = shared.toClipData(resolver)
    send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    return Intent.createChooser(send, null)
}
