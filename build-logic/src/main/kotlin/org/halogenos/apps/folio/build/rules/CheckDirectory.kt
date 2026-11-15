// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.build.rules

import kotlin.io.path.Path
import kotlin.io.path.isRegularFile
import kotlin.io.path.readLines
import kotlin.io.path.walk
import kotlin.system.exitProcess

fun main(arguments: Array<String>) {
    val root = Path(arguments.single())
    val files = root.walk().filter { it.isRegularFile() }.sorted()
        .map { RepositoryFile(root.relativize(it), it.readLines()) }
    val violations = checkRepository(files.toList())
    violations.forEach { System.err.println(it.describe()) }
    if (violations.isNotEmpty()) exitProcess(1)
}
