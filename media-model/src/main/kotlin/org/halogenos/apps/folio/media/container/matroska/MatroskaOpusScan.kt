// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.container.matroska

import java.io.InputStream
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

class OpusTrackIdentity(val header: ByteArray, val codecDelayNs: Long, val packets: Long, val digest: ByteArray)

private class OpusTrackEntry(val number: Long, val header: ByteArray, val codecDelayNs: Long)

private class OpusTrackScan(val entry: OpusTrackEntry, timestampScaleNs: Long) {
    val identity = PacketIdentity()
    val tail = OpusTail(timestampScaleNs)

    fun add(block: MatroskaBlock) {
        val padding = block.padding
        if (padding != null && padding.declarations > 1) tail.reject(OpusTailProblem.DUPLICATE_PADDING)
        val paddingNs = padding?.nanoseconds ?: 0L
        if (paddingNs != 0L && block.laced) tail.reject(OpusTailProblem.LACED_PADDING)
        block.packets.forEachIndexed { index, packet ->
            identity.append(block.timeUs, packet)
            val packetPaddingNs = if (index == block.packets.lastIndex) paddingNs else 0L
            tail.append(block.timeUs, OpusPacket.frames(packet), packetPaddingNs)
        }
    }
}

class MatroskaOpusTracks internal constructor(private val scans: List<OpusTrackScanResult>) {
    fun endOf(expected: OpusTrackIdentity): MatroskaOpusEnd {
        val matching = scans.filter { it.matches(expected) }
        check(matching.size == 1) { "The platform Opus packets match ${matching.size} Matroska tracks, not one" }
        return matching.single().tail.end(expected.codecDelayNs)
    }
}

internal class OpusTrackScanResult(private val identity: OpusTrackIdentity, val tail: OpusTail) {
    fun matches(expected: OpusTrackIdentity): Boolean =
        identity.packets == expected.packets && identity.header.contentEquals(expected.header) &&
            identity.codecDelayNs == expected.codecDelayNs && identity.digest.contentEquals(expected.digest)
}

class MatroskaOpusScan private constructor(private val input: EbmlInput) {
    private var timestampScaleNs: Long? = null
    private val entries = mutableMapOf<Long, OpusTrackEntry>()
    private val scans = mutableMapOf<Long, OpusTrackScan>()
    private var blocksStarted = false

    private suspend fun scan(): MatroskaOpusTracks {
        readDocType()
        val segment = input.readHeader()
        require(MatroskaElement.of(segment) == MatroskaElement.SEGMENT) { "A Matroska file holds a Segment" }
        var pending: EbmlHeader? = null
        while (within(segment.dataEnd)) {
            currentCoroutineContext().ensureActive()
            val header = pending ?: input.readHeader()
            pending = null
            when (MatroskaElement.of(header)) {
                MatroskaElement.INFO -> readChildren(header) { child -> readInfo(child) }
                MatroskaElement.TRACKS -> readChildren(header) { child -> readTrack(child) }
                MatroskaElement.CLUSTER -> pending = readCluster(header)
                else -> input.skip(sized(header))
            }
        }
        val results = scans.values.sortedBy { it.entry.number }.map { scan ->
            val identity = OpusTrackIdentity(
                header = scan.entry.header,
                codecDelayNs = scan.entry.codecDelayNs,
                packets = scan.identity.count,
                digest = scan.identity.finish(),
            )
            OpusTrackScanResult(identity, scan.tail)
        }
        return MatroskaOpusTracks(results)
    }

    private fun readDocType() {
        val ebml = input.readHeader()
        require(MatroskaElement.of(ebml) == MatroskaElement.EBML) { "The source is no EBML file" }
        var docType: MatroskaDocType? = null
        readChildren(ebml) { child ->
            if (MatroskaElement.of(child) == MatroskaElement.DOC_TYPE) {
                docType = MatroskaDocType.of(input.readString(sized(child)))
            } else {
                input.skip(sized(child))
            }
        }
        requireNotNull(docType) { "The EBML file is no Matroska file" }
    }

    private fun readInfo(child: EbmlHeader) {
        if (MatroskaElement.of(child) != MatroskaElement.TIMESTAMP_SCALE) return input.skip(sized(child))
        val scale = input.readUnsigned(sized(child))
        require(scale > 0) { "A Matroska TimestampScale is positive" }
        check(timestampScaleNs == null && !blocksStarted) { "A Matroska TimestampScale comes once, before blocks" }
        timestampScaleNs = scale
    }

    private fun readTrack(child: EbmlHeader) {
        if (MatroskaElement.of(child) != MatroskaElement.TRACK_ENTRY) return input.skip(sized(child))
        var number: Long? = null
        var type: Long? = null
        var codec: String? = null
        var header: ByteArray? = null
        var delayNs = 0L
        var encoded = false
        readChildren(child) { field ->
            when (MatroskaElement.of(field)) {
                MatroskaElement.TRACK_NUMBER -> number = input.readUnsigned(sized(field))
                MatroskaElement.TRACK_TYPE -> type = input.readUnsigned(sized(field))
                MatroskaElement.CODEC_ID -> codec = input.readString(sized(field))
                MatroskaElement.CODEC_PRIVATE -> header = input.readBytes(sized(field))
                MatroskaElement.CODEC_DELAY -> delayNs = input.readUnsigned(sized(field))
                MatroskaElement.CONTENT_ENCODINGS -> {
                    encoded = true
                    input.skip(sized(field))
                }
                else -> input.skip(sized(field))
            }
        }
        val opus = type == MATROSKA_AUDIO_TRACK && codec == MATROSKA_OPUS_CODEC && !encoded
        val track = number
        val codecHeader = header
        if (opus && track != null && codecHeader != null) {
            require(delayNs >= 0) { "An Opus codec delay is never negative" }
            check(entries.put(track, OpusTrackEntry(track, codecHeader, delayNs)) == null) {
                "Two Matroska tracks carry the number $track"
            }
        }
    }

    private suspend fun readCluster(cluster: EbmlHeader): EbmlHeader? {
        var timestamp: Long? = null
        while (within(cluster.dataEnd)) {
            currentCoroutineContext().ensureActive()
            val child = input.readHeader()
            val element = MatroskaElement.of(child)
            if (cluster.size == null && element?.segmentChild == true) return child
            when (element) {
                MatroskaElement.TIMESTAMP -> timestamp = input.readUnsigned(sized(child))
                MatroskaElement.SIMPLE_BLOCK -> add(input.readBytes(sized(child)), timestamp, padding = null)
                MatroskaElement.BLOCK_GROUP -> readGroup(child, timestamp)
                else -> input.skip(sized(child))
            }
        }
        return null
    }

    private fun readGroup(group: EbmlHeader, timestamp: Long?) {
        var block: ByteArray? = null
        val paddings = mutableListOf<Long>()
        readChildren(group) { child ->
            when (MatroskaElement.of(child)) {
                MatroskaElement.BLOCK -> {
                    check(block == null) { "A BlockGroup holds one Block" }
                    block = input.readBytes(sized(child))
                }
                MatroskaElement.DISCARD_PADDING -> paddings += input.readSigned(sized(child))
                else -> input.skip(sized(child))
            }
        }
        val padding = paddings.lastOrNull()?.let { BlockPadding(it, paddings.size) }
        add(checkNotNull(block) { "A BlockGroup holds a Block" }, timestamp, padding)
    }

    private fun add(bytes: ByteArray, timestamp: Long?, padding: BlockPadding?) {
        blocksStarted = true
        val scale = timestampScaleNs ?: MatroskaOpusClock.DEFAULT_TIMESTAMP_SCALE_NS
        val clusterTimestamp = checkNotNull(timestamp) { "A block precedes its cluster Timestamp" }
        val block = MatroskaBlock.parse(bytes, clusterTimestamp, scale, padding)
        val entry = entries[block.track] ?: return
        scans.getOrPut(block.track) { OpusTrackScan(entry, scale) }.add(block)
    }

    private inline fun readChildren(parent: EbmlHeader, read: (EbmlHeader) -> Unit) {
        val end = requireNotNull(parent.dataEnd) { "Only a Segment or a Cluster can have an unknown size" }
        while (input.position < end) read(input.readHeader())
        check(input.position == end) { "A Matroska element overruns its parent" }
    }

    private fun within(end: Long?): Boolean = if (end == null) !input.atEnd() else input.position < end

    private fun sized(header: EbmlHeader): Long =
        requireNotNull(header.size) { "Only a Segment or a Cluster can have an unknown size" }

    companion object {
        suspend fun scan(stream: InputStream): MatroskaOpusTracks = MatroskaOpusScan(EbmlInput(stream)).scan()
    }
}
