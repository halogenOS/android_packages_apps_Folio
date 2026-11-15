// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.video

import java.time.Instant
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.LongArraySerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.core.video.ResultTime
import org.halogenos.apps.folio.core.video.SourceInterval
import org.halogenos.apps.folio.core.video.SourceTime

internal abstract class MicrosecondSerializer<T : Any>(
    name: String,
    private val create: (Long) -> T,
    private val microseconds: (T) -> Long,
) : KSerializer<T> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor(name, PrimitiveKind.LONG)

    override fun serialize(encoder: Encoder, value: T) = encoder.encodeLong(microseconds(value))

    override fun deserialize(decoder: Decoder): T = create(decoder.decodeLong())
}

object EpochMillisecondSerializer : KSerializer<Instant> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("EpochMillisecond", PrimitiveKind.LONG)

    override fun serialize(encoder: Encoder, value: Instant) = encoder.encodeLong(value.toEpochMilli())

    override fun deserialize(decoder: Decoder): Instant = Instant.ofEpochMilli(decoder.decodeLong())
}

internal object SourceTimeSerializer : MicrosecondSerializer<SourceTime>("SourceTime", ::SourceTime, SourceTime::us)

internal object ResultTimeSerializer : MicrosecondSerializer<ResultTime>("ResultTime", ::ResultTime, ResultTime::us)

internal object MediaDurationSerializer :
    MicrosecondSerializer<MediaDuration>("MediaDuration", ::MediaDuration, MediaDuration::us)

internal object SourceIntervalSerializer : KSerializer<SourceInterval> {
    private val bounds = LongArraySerializer()

    override val descriptor: SerialDescriptor = bounds.descriptor

    override fun serialize(encoder: Encoder, value: SourceInterval) =
        encoder.encodeSerializableValue(bounds, longArrayOf(value.start.us, value.end.us))

    override fun deserialize(decoder: Decoder): SourceInterval {
        val read = decoder.decodeSerializableValue(bounds)
        if (read.size != 2) throw SerializationException("An interval has a start and an end, not ${read.size} values")
        return SourceInterval(SourceTime(read[0]), SourceTime(read[1]))
    }
}

internal object SourceIntervalSetSerializer : KSerializer<Set<SourceInterval>> {
    private val list = ListSerializer(SourceIntervalSerializer)

    override val descriptor: SerialDescriptor = list.descriptor

    override fun serialize(encoder: Encoder, value: Set<SourceInterval>) =
        encoder.encodeSerializableValue(list, value.sortedBy(SourceInterval::start))

    override fun deserialize(decoder: Decoder): Set<SourceInterval> {
        val read = decoder.decodeSerializableValue(list)
        return read.toSet().also { if (it.size != read.size) throw SerializationException("An interval repeats") }
    }
}
