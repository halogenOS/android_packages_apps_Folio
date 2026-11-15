// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.video

import kotlinx.serialization.Required
import kotlinx.serialization.Serializable
import org.halogenos.apps.folio.core.video.MediaDuration

@Serializable
data class Fades(
    @Required @Serializable(with = MediaDurationSerializer::class) val fadeIn: MediaDuration = MediaDuration.ZERO,
    @Required @Serializable(with = MediaDurationSerializer::class) val fadeOut: MediaDuration = MediaDuration.ZERO,
) {
    init {
        require(fadeIn <= LONGEST && fadeOut <= LONGEST) { "A fade lasts up to ${LONGEST.inSeconds} s" }
    }

    val any: Boolean get() = !fadeIn.isZero || !fadeOut.isZero

    fun within(length: MediaDuration): Fades {
        val shownIn = minOf(fadeIn, length)
        return Fades(shownIn, minOf(fadeOut, length - shownIn))
    }

    companion object {
        val LONGEST = MediaDuration.ofSeconds(5)
    }
}
