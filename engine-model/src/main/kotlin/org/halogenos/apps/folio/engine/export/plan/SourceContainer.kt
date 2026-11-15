// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.plan

import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.SourceTime

enum class SourceContainer(val declaresTrackEnd: Boolean, val rebuildsOpusClock: Boolean) {
    MP4(declaresTrackEnd = true, rebuildsOpusClock = false),
    MATROSKA(declaresTrackEnd = false, rebuildsOpusClock = true),
    OTHER(declaresTrackEnd = false, rebuildsOpusClock = false),
    ;

    fun presentationEnd(trackDuration: MediaDuration?): SourceTime? =
        trackDuration?.takeIf { declaresTrackEnd }?.let { SourceTime.START + it }
}
