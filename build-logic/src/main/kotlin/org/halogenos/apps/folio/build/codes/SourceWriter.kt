// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.build.codes

internal class SourceWriter {
    private val lines = mutableListOf<String>()
    private var depth = 0

    fun line(text: String = "") {
        lines += if (text.isEmpty()) text else INDENT.repeat(depth) + text
    }

    fun indented(body: SourceWriter.() -> Unit) {
        depth++
        body()
        depth--
    }

    fun block(header: String, body: SourceWriter.() -> Unit) {
        line("$header {")
        indented(body)
        line("}")
    }

    fun text(): String = lines.joinToString("\n", postfix = "\n")

    private companion object {
        const val INDENT = "    "
    }
}

internal fun source(body: SourceWriter.() -> Unit): String = SourceWriter().apply(body).text()
