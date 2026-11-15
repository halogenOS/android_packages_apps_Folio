// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.save

import org.halogenos.apps.folio.engine.export.run.SavedMedia

internal sealed interface SaveNotice {
    data class AudioSaved(val media: SavedMedia) : SaveNotice

    data class FrameSaved(val media: SavedMedia) : SaveNotice

    data object FrameFailed : SaveNotice

    data object AnotherExportRunning : SaveNotice
}
