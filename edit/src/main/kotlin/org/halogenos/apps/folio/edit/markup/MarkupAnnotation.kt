// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.markup

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Required
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.IntArraySerializer
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import org.halogenos.apps.folio.edit.Argb
import org.halogenos.apps.folio.edit.FIXED_POINT_UNIT
import org.halogenos.apps.folio.edit.document.ModuleState
import org.halogenos.apps.folio.edit.plan.PixelPass
import org.halogenos.apps.folio.edit.plan.PixelStage

@Serializable(with = MarkupPointSerializer::class)
data class MarkupPoint(val x: Int, val y: Int) {
    init {
        require(x in COORDINATES && y in COORDINATES) { "A markup point lies inside the frame" }
    }

    companion object {
        val COORDINATES = 0..FIXED_POINT_UNIT
    }
}

@Serializable
@JvmInline
value class AnnotationId(val value: Int) : Comparable<AnnotationId> {
    init {
        require(value > 0) { "Annotation ids start at one" }
    }

    val next: AnnotationId get() = AnnotationId(Math.addExact(value, 1))

    override fun compareTo(other: AnnotationId): Int = value.compareTo(other.value)

    companion object {
        val FIRST = AnnotationId(1)
    }
}

@Serializable
data class MarkupDrawing(
    val shape: MarkupShape,
    val points: List<MarkupPoint>,
    @Required val color: Argb = DEFAULT_MARKUP_COLOR,
    @Required val widthPerMille: Int = DEFAULT_WIDTH_PER_MILLE,
    @Required val opacityPerMille: Int = MAX_OPACITY_PER_MILLE,
    @Required val text: String? = null,
) {
    init {
        require(widthPerMille in WIDTH_RANGE) { "A width lies in $WIDTH_RANGE per mille" }
        require(opacityPerMille in OPACITY_RANGE) { "An opacity lies in $OPACITY_RANGE per mille" }
        require(shape == MarkupShape.TEXT || text == null) { "Only a text annotation has text" }
        require(text == null || text == cleanText(text)) { "A text is one line of at most $TEXT_LIMIT characters" }
        when (shape.points) {
            ShapePoints.FREEHAND -> require(points.isNotEmpty()) { "A stroke has a point" }
            ShapePoints.ANCHOR ->
                require(points.size == 1 && !text.isNullOrBlank()) { "A text has one anchor and text" }
            ShapePoints.TWO_ENDS -> require(points.size == 2) { "A shape has two ends" }
        }
    }

    val widthShare: Float get() = widthPerMille / PER_MILLE

    val opacity: Float get() = opacityPerMille / PER_MILLE

    fun drag(start: MarkupPoint, current: MarkupPoint): MarkupDrawing {
        val dx = (current.x - start.x).coerceIn(-points.minOf { it.x }, FIXED_POINT_UNIT - points.maxOf { it.x })
        val dy = (current.y - start.y).coerceIn(-points.minOf { it.y }, FIXED_POINT_UNIT - points.maxOf { it.y })
        return copy(points = points.map { MarkupPoint(it.x + dx, it.y + dy) })
    }

    companion object {
        const val DEFAULT_WIDTH_PER_MILLE = 8
        const val MAX_OPACITY_PER_MILLE = 1_000
        val WIDTH_RANGE = 2..50
        val OPACITY_RANGE = 100..MAX_OPACITY_PER_MILLE
        const val TEXT_LIMIT = 250
        private const val PER_MILLE = 1_000f
        private val lineBreak = Regex("""\R""")

        fun cleanText(text: String): String {
            val line = text.replace(lineBreak, " ")
            if (line.codePointCount(0, line.length) <= TEXT_LIMIT) return line
            return line.substring(0, line.offsetByCodePoints(0, TEXT_LIMIT))
        }
    }
}

@Serializable
data class MarkupAnnotation(val id: AnnotationId, val drawing: MarkupDrawing)

@Serializable
data class MarkupAnnotations(
    @Required val annotations: List<MarkupAnnotation> = emptyList(),
    @Required val nextId: AnnotationId = AnnotationId.FIRST,
) : ModuleState {
    init {
        require(annotations.all { it.id < nextId }) { "Every annotation has an id below the next id" }
        require(annotations.distinctBy { it.id }.size == annotations.size) { "Annotation ids are unique" }
        require(annotations.isNotEmpty() || nextId == AnnotationId.FIRST) { "An empty overlay starts its ids again" }
    }

    fun add(drawing: MarkupDrawing): MarkupAnnotations =
        MarkupAnnotations(annotations + MarkupAnnotation(nextId, drawing), nextId.next)

    fun remove(id: AnnotationId): MarkupAnnotations {
        val remaining = annotations.filterNot { it.id == id }
        require(remaining.size < annotations.size) { "No annotation has id $id" }
        return if (remaining.isEmpty()) MarkupAnnotations() else copy(annotations = remaining)
    }

    fun withAnnotations(next: List<MarkupAnnotation>): MarkupAnnotations =
        if (next.isEmpty()) MarkupAnnotations() else MarkupAnnotations(next, maxOf(nextId, next.maxOf { it.id }.next))
}

data class OverlayPass(val annotations: List<MarkupAnnotation>) : PixelPass {
    override val stage: PixelStage get() = PixelStage.OVERLAY
}

internal object MarkupPointSerializer : KSerializer<MarkupPoint> {
    private val coordinates = IntArraySerializer()

    override val descriptor: SerialDescriptor = coordinates.descriptor

    override fun serialize(encoder: Encoder, value: MarkupPoint) =
        encoder.encodeSerializableValue(coordinates, intArrayOf(value.x, value.y))

    override fun deserialize(decoder: Decoder): MarkupPoint {
        val read = decoder.decodeSerializableValue(coordinates)
        if (read.size != 2) throw SerializationException("A point has two coordinates, not ${read.size}")
        return MarkupPoint(read[0], read[1])
    }
}
