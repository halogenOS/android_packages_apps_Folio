// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.build.rules

import java.nio.file.Path
import kotlin.io.path.name

private const val SOONG_FILE = "Android.bp"
private const val SOURCE_MANIFEST = "src/main/AndroidManifest.xml"
private const val MERGING_DEFAULTS = "folio-manifest-defaults"

private val manifestPropertyLine = Regex("""\bmanifest\s*:(?:\s*":([^"]+)")?""")
private val moduleBlock = Regex("""^\w+ \{$.*?^\}$""", setOf(RegexOption.MULTILINE, RegexOption.DOT_MATCHES_ALL))
private val moduleName = Regex("""\bname\s*:\s*"([^"]+)"""")
private val mergingDefaultsUse = Regex("""\bdefaults\s*:\s*\[[^\]]*"$MERGING_DEFAULTS"""")

private class ManifestProperty(val line: Int, val module: String?)

private val Path.soongFileOfModule: Path
    get() = resolveSibling("../../$SOONG_FILE").normalize()

private fun List<String>.findManifestProperty(): ManifestProperty? =
    withIndex().firstNotNullOfOrNull { (index, text) ->
        manifestPropertyLine.find(text)?.let { ManifestProperty(index + 1, it.groups[1]?.value) }
    }

private fun List<String>.mergingModules(): Set<String> =
    moduleBlock.findAll(joinToString("\n")).map { it.value }
        .filter { mergingDefaultsUse.containsMatchIn(it) }
        .mapNotNull { moduleName.find(it)?.groupValues?.get(1) }
        .toSet()

private fun List<String>.unmergedManifestViolation(soongFile: Path): Violation? {
    val property = findManifestProperty()
    return Violation(soongFile, property?.line ?: 0, Rule.UnmergedSourceManifest)
        .takeUnless { property?.module in mergingModules() }
}

internal fun unmergedSourceManifestViolations(files: List<RepositoryFile>): List<Violation> {
    val soongLines = files.filter { it.path.name == SOONG_FILE }.associate { it.path to it.lines }
    return files.filter { it.path.endsWith(SOURCE_MANIFEST) }
        .map { it.path.soongFileOfModule }
        .mapNotNull { soongFile -> soongLines[soongFile].orEmpty().unmergedManifestViolation(soongFile) }
}
