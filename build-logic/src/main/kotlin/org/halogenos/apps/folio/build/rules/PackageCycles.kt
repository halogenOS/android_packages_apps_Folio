// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.build.rules

import java.nio.file.Path
import kotlin.io.path.extension
import kotlin.io.path.name

private val packageLine = Regex("""^package\s+([\w.]+)""")
private val importLine = Regex("""^import\s+([\w.*]+)""")

private class KotlinSource(val file: RepositoryFile, val packageName: String, val imports: List<IndexedValue<String>>)

private class PackageImport(val source: KotlinSource, val line: Int, val target: String)

private fun RepositoryFile.asKotlinSource(): KotlinSource? {
    if (path.extension != "kt") return null
    val packageName = lines.firstNotNullOfOrNull { packageLine.find(it)?.groupValues?.get(1) } ?: return null
    val imports = lines.withIndex().mapNotNull { (index, line) ->
        importLine.find(line)?.let { IndexedValue(index, it.groupValues[1]) }
    }
    return KotlinSource(this, packageName, imports)
}

private val Path.mainSources: Path?
    get() {
        val start = map(Path::name).windowed(2).indexOf(listOf("src", "main"))
        return subpath(0, start + 2).takeIf { start >= 0 }
    }

private fun Set<String>.packageOf(import: String): String? {
    val segments = import.split('.')
    return (segments.size - 1 downTo 1).firstNotNullOfOrNull { size ->
        segments.take(size).joinToString(".").takeIf { it in this }
    }
}

private class StrongComponents(private val edges: Map<String, List<String>>) {
    private val order = mutableMapOf<String, Int>()
    private val lowest = mutableMapOf<String, Int>()
    private val open = ArrayDeque<String>()
    private val component = mutableMapOf<String, Int>()

    init {
        for (node in edges.keys) if (node !in order) visit(node)
    }

    operator fun get(node: String): Int = component.getValue(node)

    private fun visit(node: String) {
        order[node] = order.size
        lowest[node] = order.getValue(node)
        open.addLast(node)
        for (next in edges[node].orEmpty()) {
            if (next !in order) visit(next)
            if (next !in component) lowest[node] = minOf(lowest.getValue(node), lowest.getValue(next))
        }
        if (lowest[node] == order[node]) {
            do {
                val member = open.removeLast()
                component[member] = order.getValue(node)
            } while (member != node)
        }
    }
}

private fun cycleViolations(sources: List<KotlinSource>, knownPackages: Set<String>): List<Violation> {
    val packages = sources.mapTo(mutableSetOf(), KotlinSource::packageName)
    val imports = sources.flatMap { source ->
        source.imports.mapNotNull { (line, import) ->
            knownPackages.packageOf(import)?.takeIf { it in packages && it != source.packageName }
                ?.let { PackageImport(source, line, it) }
        }
    }
    val components = StrongComponents(imports.groupBy({ it.source.packageName }, PackageImport::target))
    return imports.filter { components[it.source.packageName] == components[it.target] }
        .map { Violation(it.source.file.path, it.line + 1, Rule.PackageCycle) }
}

internal fun packageCycleViolations(files: List<RepositoryFile>): List<Violation> {
    val sources = files.mapNotNull { it.asKotlinSource() }
    val knownPackages = sources.mapTo(mutableSetOf(), KotlinSource::packageName)
    return sources.groupBy { it.file.path.mainSources }.filterKeys { it != null }.values
        .flatMap { cycleViolations(it, knownPackages) }
}
