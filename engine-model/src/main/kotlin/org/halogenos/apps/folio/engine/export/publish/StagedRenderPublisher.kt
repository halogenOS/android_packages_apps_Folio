// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.publish

import org.halogenos.apps.folio.core.media.MediaFile
import org.halogenos.apps.folio.engine.export.run.SavedMedia
import org.halogenos.apps.folio.engine.export.staged.StagedRender

fun interface StagedRenderPublisher {
    suspend fun publish(source: MediaFile, staged: StagedRender, copied: (bytes: Long) -> Unit): SavedMedia
}
