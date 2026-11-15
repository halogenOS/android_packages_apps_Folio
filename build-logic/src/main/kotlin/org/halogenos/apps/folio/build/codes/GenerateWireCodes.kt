// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.build.codes

import kotlin.io.path.Path

fun main(arguments: Array<String>) {
    require(arguments.size >= 3) { "Usage: <kotlin|rust> <output directory> <definition files...>" }
    val language = Language.entries.singleOrNull { it.argument == arguments[0] }
        ?: error("${arguments[0]} names no language; the languages are ${Language.entries.map(Language::argument)}")
    writeWireCodes(language, arguments.drop(2).map(::Path), Path(arguments[1]))
}
