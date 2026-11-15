// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.encode

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import org.halogenos.apps.folio.edit.output.EncoderInput
import org.halogenos.apps.folio.edit.output.ShortSide
import org.halogenos.apps.folio.edit.video.VideoCodec
import org.halogenos.apps.folio.media.memory.DeviceMemory

@Serializable
data class EncoderCombination(
    val encoder: String,
    val codec: VideoCodec,
    val profile: Int?,
    val shortSide: ShortSide,
    val input: EncoderInput,
) {
    init {
        require(encoder.isNotBlank()) { "A combination names its encoder" }
    }
}

class UnusableEncoders private constructor(
    private val memory: DeviceMemory<EncoderCombination>,
    stored: Set<EncoderCombination>,
) {
    private val marked = MutableStateFlow(stored)
    private val writes = Mutex()

    operator fun contains(combination: EncoderCombination): Boolean = combination in marked.value

    suspend fun mark(combination: EncoderCombination) = writes.withLock {
        val next = marked.value + combination
        memory.save(next.toList())
        marked.value = next
    }

    companion object {
        suspend fun load(memory: DeviceMemory<EncoderCombination>) = UnusableEncoders(memory, memory.load().toSet())
    }
}
