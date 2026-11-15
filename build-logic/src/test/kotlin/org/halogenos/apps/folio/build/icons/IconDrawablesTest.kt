// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.build.icons

import java.nio.file.Path
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.io.path.createDirectories
import kotlin.io.path.writeText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.w3c.dom.Element

private const val ANDROID_NAMESPACE = "http://schemas.android.com/apk/res/android"

class IconDrawablesTest {
    @get:Rule val folder = TemporaryFolder()

    private val root: Path get() = folder.root.toPath()

    private fun icon(name: String, vararg shapes: String): Path =
        root.resolve("icons").createDirectories().resolve("$name.svg").apply {
            writeText(
                """
                <svg xmlns="http://www.w3.org/2000/svg" width="24" height="24" viewBox="0 0 24 24" fill="none"
                  stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
                ${shapes.joinToString("\n")}
                </svg>
                """.trimIndent(),
            )
        }

    private fun choices(vararg lines: String): Path = root.resolve("icons.properties").apply {
        writeText(lines.joinToString("\n"))
    }

    private fun paths(drawable: String): List<Element> {
        val document = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder()
            .parse(root.resolve("res/drawable/$drawable.xml").toFile())
        val paths = document.getElementsByTagName("path")
        return (0 until paths.length).map { paths.item(it) as Element }
    }

    private fun Element.android(name: String): String = getAttributeNS(ANDROID_NAMESPACE, name)

    @Test
    fun `strokes and fills drawn in the current colour become opaque, so the icon tint shows them`() {
        val dot = icon("dot", """<path d="M2 2h20" />""", """<circle cx="12" cy="12" r="1" fill="currentColor" />""")
        writeIconDrawables(choices("icon_dot=dot"), listOf(dot), root.resolve("res"))

        val (line, circle) = paths("icon_dot").map { listOf(it.android("strokeColor"), it.android("fillColor")) }
        assertEquals(listOf("#FF000000", "#00000000"), line)
        assertEquals(listOf("#FF000000", "#FF000000"), circle)
    }

    @Test
    fun `an icon is drawn under the resource name chosen for it`() {
        val arrow = icon("arrow-left", """<path d="m12 19-7-7 7-7" />""")
        writeIconDrawables(choices("icon_back=arrow-left"), listOf(arrow), root.resolve("res"))

        assertEquals(1, paths("icon_back").size)
    }

    @Test
    fun `a chosen icon missing from the source fails the build`() {
        val arrow = icon("arrow-left", """<path d="m12 19-7-7 7-7" />""")

        assertThrows(IllegalStateException::class.java) {
            writeIconDrawables(choices("icon_back=arrow-right"), listOf(arrow), root.resolve("res"))
        }
    }
}
