// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.markup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class MarkupAnnotationTest {
    @Test
    fun `a drag applies the total displacement to the original points`() {
        val annotation = MarkupDrawing(
            shape = MarkupShape.PEN,
            points = listOf(MarkupPoint(2_500, 3_750), MarkupPoint(5_000, 6_250)),
        )
        val start = MarkupPoint(2_500, 5_000)
        annotation.drag(start, MarkupPoint(3_750, 6_250))
        assertEquals(
            listOf(MarkupPoint(5_000, 6_250), MarkupPoint(7_500, 8_750)),
            annotation.drag(start, MarkupPoint(5_000, 7_500)).points,
        )
        assertEquals(
            listOf(MarkupPoint(0, 7_500), MarkupPoint(2_500, 10_000)),
            annotation.drag(start, MarkupPoint(0, 10_000)).points,
        )
    }

    @Test
    fun `added annotations get the next id and an emptied overlay starts again`() {
        val pen = MarkupDrawing(shape = MarkupShape.PEN, points = listOf(MarkupPoint(0, 0)))
        val two = MarkupAnnotations().add(pen).add(pen)
        val (first, second) = listOf(1, 2).map(::AnnotationId)
        assertEquals(listOf(first, second), two.annotations.map { it.id })
        assertEquals(AnnotationId(3), two.nextId)
        assertEquals(listOf(second), two.remove(first).annotations.map { it.id })
        assertEquals(MarkupAnnotations(), two.remove(first).remove(second))
        assertThrows(IllegalArgumentException::class.java) { two.remove(AnnotationId(3)) }
        assertThrows(IllegalArgumentException::class.java) { AnnotationId(0) }
    }

    @Test
    fun `a text is cleaned to one line of whole characters and longer texts are refused`() {
        val anchor = listOf(MarkupPoint(5_000, 5_000))
        assertEquals("one two three", MarkupDrawing.cleanText("one\ntwo\r\nthree"))
        val emoji = "\uD83C\uDF9E"
        val cleaned = MarkupDrawing.cleanText(emoji.repeat(MarkupDrawing.TEXT_LIMIT + 1))
        assertEquals(emoji.repeat(MarkupDrawing.TEXT_LIMIT), cleaned)
        MarkupDrawing(shape = MarkupShape.TEXT, points = anchor, text = cleaned)
        assertThrows(IllegalArgumentException::class.java) {
            MarkupDrawing(shape = MarkupShape.TEXT, points = anchor, text = "a".repeat(MarkupDrawing.TEXT_LIMIT + 1))
        }
        assertThrows(IllegalArgumentException::class.java) {
            MarkupDrawing(shape = MarkupShape.TEXT, points = anchor, text = "two\nlines")
        }
    }
}
