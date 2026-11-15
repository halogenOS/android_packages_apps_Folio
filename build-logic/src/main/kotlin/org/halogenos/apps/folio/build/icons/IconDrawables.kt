// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.build.icons

import com.android.ide.common.vectordrawable.Svg2Vector
import java.io.ByteArrayOutputStream
import java.nio.file.Path
import java.util.Properties
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.transform.TransformerFactory
import javax.xml.transform.dom.DOMSource
import javax.xml.transform.stream.StreamResult
import kotlin.io.path.bufferedReader
import kotlin.io.path.createDirectories
import kotlin.io.path.nameWithoutExtension
import kotlin.io.path.outputStream
import org.w3c.dom.Document
import org.w3c.dom.Element

private const val SVG_CURRENT_COLOR = "currentColor"
private const val OPAQUE_COLOR_TINTED_BY_ICON = "#FF000000"
private val resourceName = Regex("[a-z][a-z0-9_]*")

private class IconChoice(val drawable: String, val icon: String) {
    init {
        require(resourceName.matches(drawable)) { "$drawable is not a resource name" }
    }
}

private fun readIconChoices(file: Path): List<IconChoice> {
    val choices = Properties().apply { file.bufferedReader().use(::load) }
    return choices.stringPropertyNames().sorted().map { IconChoice(it, choices.getProperty(it)) }
}

fun writeIconDrawables(choices: Path, icons: List<Path>, resDirectory: Path) {
    val iconsByName = icons.groupBy(Path::nameWithoutExtension).mapValues { (name, files) ->
        files.singleOrNull() ?: error("Several icons are named $name: $files")
    }
    val drawables = resDirectory.resolve("drawable").createDirectories()
    readIconChoices(choices).forEach { choice ->
        val svg = iconsByName[choice.icon] ?: error("No icon is named ${choice.icon}, chosen for ${choice.drawable}")
        drawables.resolve("${choice.drawable}.xml").outputStream().use { output ->
            TransformerFactory.newInstance().newTransformer().transform(
                DOMSource(vectorDrawableOf(svg)),
                StreamResult(output),
            )
        }
    }
}

private fun vectorDrawableOf(svg: Path): Document {
    val converted = ByteArrayOutputStream()
    val errors = Svg2Vector.parseSvgToXml(svg, converted)
    check(errors.isEmpty()) { "$svg does not convert into a vector drawable: $errors" }
    val document = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder()
        .parse(converted.toByteArray().inputStream())
    val elements = document.getElementsByTagName("*")
    (0 until elements.length).forEach { (elements.item(it) as Element).paintCurrentColor() }
    return document
}

private fun Element.paintCurrentColor() {
    (0 until attributes.length).map(attributes::item)
        .filter { it.nodeValue == SVG_CURRENT_COLOR }
        .forEach { it.nodeValue = OPAQUE_COLOR_TINTED_BY_ICON }
}
