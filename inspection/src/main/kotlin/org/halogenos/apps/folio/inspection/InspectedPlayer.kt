// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.inspection

import android.view.Surface
import org.halogenos.apps.folio.core.video.SourceTime

interface InspectedPlayer {
    fun pause(): SourceTime?

    fun route(surface: Surface?)

    suspend fun seekClosest(time: SourceTime): Boolean
}
