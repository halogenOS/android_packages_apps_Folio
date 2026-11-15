// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.store.library

import android.net.Uri
import org.halogenos.apps.folio.core.media.FileRevision
import org.halogenos.apps.folio.core.media.MediaFile

data class FileVersion(val uri: Uri, val revision: FileRevision)

val MediaFile.version: FileVersion get() = FileVersion(contentUri, revision)
