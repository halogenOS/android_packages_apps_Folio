// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.container.matroska

enum class MatroskaElement(val id: Long, val segmentChild: Boolean = false) {
    EBML(0x1A45DFA3),
    DOC_TYPE(0x4282),
    SEGMENT(0x18538067),
    SEEK_HEAD(0x114D9B74, segmentChild = true),
    INFO(0x1549A966, segmentChild = true),
    TIMESTAMP_SCALE(0x2AD7B1),
    TRACKS(0x1654AE6B, segmentChild = true),
    TRACK_ENTRY(0xAE),
    TRACK_NUMBER(0xD7),
    TRACK_TYPE(0x83),
    CODEC_ID(0x86),
    CODEC_PRIVATE(0x63A2),
    CODEC_DELAY(0x56AA),
    CONTENT_ENCODINGS(0x6D80),
    CLUSTER(0x1F43B675, segmentChild = true),
    TIMESTAMP(0xE7),
    SIMPLE_BLOCK(0xA3),
    BLOCK_GROUP(0xA0),
    BLOCK(0xA1),
    DISCARD_PADDING(0x75A2),
    CUES(0x1C53BB6B, segmentChild = true),
    CHAPTERS(0x1043A770, segmentChild = true),
    TAGS(0x1254C367, segmentChild = true),
    ATTACHMENTS(0x1941A469, segmentChild = true),
    ;

    companion object {
        private val byId = entries.associateBy(MatroskaElement::id)

        fun of(header: EbmlHeader): MatroskaElement? = byId[header.id]
    }
}

enum class MatroskaDocType(val text: String) {
    MATROSKA("matroska"),
    WEBM("webm"),
    ;

    companion object {
        fun of(text: String): MatroskaDocType? = entries.singleOrNull { it.text == text }
    }
}

enum class MatroskaLacing(val bits: Int) {
    NONE(0),
    XIPH(1),
    FIXED(2),
    EBML(3),
    ;

    companion object {
        fun of(flags: Int): MatroskaLacing = entries.single { it.bits == flags shr 1 and MASK }

        private const val MASK = 0x3
    }
}

const val MATROSKA_AUDIO_TRACK = 2L
const val MATROSKA_OPUS_CODEC = "A_OPUS"
