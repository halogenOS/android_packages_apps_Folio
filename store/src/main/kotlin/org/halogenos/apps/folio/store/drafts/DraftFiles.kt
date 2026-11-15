// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.store.drafts

import android.util.AtomicFile
import java.io.File
import java.security.MessageDigest
import java.util.HexFormat
import org.halogenos.apps.folio.core.media.ContentUri

private const val DIGEST = "SHA-256"

internal fun File.draftOf(source: ContentUri, extension: String): AtomicFile {
    val digest = MessageDigest.getInstance(DIGEST).digest(source.text.encodeToByteArray())
    return AtomicFile(File(this, "${HexFormat.of().formatHex(digest)}.$extension"))
}
