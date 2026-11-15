// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.build.icons

import kotlin.io.path.Path

fun main(arguments: Array<String>) {
    require(arguments.size >= 3) { "Usage: <res directory> <icon choices file> <icon SVG files...>" }
    writeIconDrawables(
        choices = Path(arguments[1]),
        icons = arguments.drop(2).map(::Path),
        resDirectory = Path(arguments[0]),
    )
}
