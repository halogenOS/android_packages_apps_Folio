// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.audio.analysis

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.halogenos.apps.folio.core.digest.digestToHex
import org.halogenos.apps.folio.core.digest.sha256Digest
import org.halogenos.apps.folio.edit.plan.AudioGraphSpec
import org.halogenos.apps.folio.edit.video.ResultTimeline

@Serializable
data class LoudnessKey private constructor(private val timeline: ResultTimeline, private val mixed: AudioGraphSpec) {
    val digest: String by lazy {
        sha256Digest().apply { update(Json.encodeToString(this@LoudnessKey).toByteArray()) }.digestToHex()
    }

    companion object {
        fun of(timeline: ResultTimeline, graph: AudioGraphSpec) =
            LoudnessKey(timeline, graph.copy(master = emptyList()))
    }
}
