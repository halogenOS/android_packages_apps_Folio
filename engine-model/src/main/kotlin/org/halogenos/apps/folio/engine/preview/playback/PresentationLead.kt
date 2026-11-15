// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.preview.playback

import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.ResultTime

internal class PresentationLead(private val initial: MediaDuration) {
    @Volatile private var measuredUs: Long? = null

    val lead: MediaDuration get() = measuredUs?.let(::MediaDuration) ?: initial

    fun deadline(result: ResultTime): ResultTime = if (result.us <= lead.us) ResultTime.START else result - lead

    fun record(latency: MediaDuration) {
        measuredUs = measuredUs?.let { it + (latency.us - it) / SMOOTHING_SAMPLES } ?: latency.us
    }

    private companion object {
        const val SMOOTHING_SAMPLES = 4L
    }
}
