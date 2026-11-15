// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.store.publish

import java.io.File
import org.halogenos.apps.folio.core.media.MediaFile

private const val STEM_SEPARATOR = "-"
private const val FOLDER_REPLACEMENT = '_'

fun MediaFile.publishStem(suffix: String): String {
    val stem = name?.substringBeforeLast('.')
        ?.replace(File.separatorChar, FOLDER_REPLACEMENT)
        ?.takeIf(String::isNotBlank)
    return listOfNotNull(stem, suffix).joinToString(STEM_SEPARATOR)
}
