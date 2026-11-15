// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.build.rules

import java.nio.file.Path
import kotlin.io.path.extension
import kotlin.io.path.invariantSeparatorsPathString
import kotlin.io.path.name
import kotlin.io.path.nameWithoutExtension

internal const val MAX_LINES = 500
internal const val MAX_COLUMNS = 120
internal const val COPYRIGHT = "SPDX-FileCopyrightText: The halogenOS Project"
internal const val LICENSE = "SPDX-License-Identifier: Apache-2.0"
internal const val PACKAGE_ROOT = "org.halogenos.apps.folio"
private const val LAST_HEADER_START = 2
private const val EXTENSIONS_DIRECTORY = "extensions"

private val toolWrittenNames = setOf("Cargo.lock", "flake.lock", "verification-metadata.xml")
private val toolWrittenExtensions = setOf("lockfile")
private val thirdPartyTexts = setOf("LICENSE")
private val projectName = Regex("(?i)h[a]logen|(?<![a-z0-9])x[o]s(?![a-z0-9])")
private val packageRoot = Regex(PACKAGE_ROOT.split('.').joinToString("[./_]", transform = Regex::escape))

enum class Rule(val description: String) {
    MissingLicenceHeader("missing SPDX header"),
    TooManyLines("file reaches $MAX_LINES lines"),
    LineTooWide("line longer than $MAX_COLUMNS columns"),
    Comment("comment"),
    ProjectName("names the project"),
    UnknownFileType("no comment syntax known for this file type"),
    Suppression("silences a check"),
    GrabBagName("grab-bag name"),
    PackageCycle("import between packages that import each other"),
    TestHook("test hook in shipped code"),
    SkippedRecreation("activity skips recreation on configuration changes"),
    WallTimeBound("test bounded by wall time"),
    SleepingWait("waits by sleeping"),
    PollingWait("waits by polling a condition"),
    WallTimeMeasured("test measures wall time"),
    PlatformLog("logs through android.util.Log outside the logging module"),
    UnitRatio("ratio of two time or byte units written outside the unit types"),
    SecondPackageName("names a module package outside the AndroidManifest.xml of the module"),
    HandListedSource("names a single source file where a Soong module lists its sources"),
    PlatformIcon("shows a platform drawable in place of a project icon"),
    AdditionalManifest("lists an additional manifest, which Soong merges as a library manifest needing a package"),
    UnmergedSourceManifest("does not set manifest: to a module that merges src/main/AndroidManifest.xml"),
}

private val quotedText = Regex(""""(?:[^"\\\n]|\\.)*"""")
private val kotlinRawText = Regex(""""{3}[\s\S]*?"{3}(?!")""")
private val kotlinStringText = Regex("${kotlinRawText.pattern}|${quotedText.pattern}")
private val slashComment = Regex("""//|/\*""")
private val nixIndentedText = Regex("""''(?:'''|''\$|''\\[\s\S]|[^']|'(?!'))*+''""")
private val nixStringText = Regex("${nixIndentedText.pattern}|${quotedText.pattern}")
private val suppression = Regex("""@(?:file:)?Suppress(?:Lint|Warnings)?\b|#!?\[(?:allow|expect)\(|tools:ignore=""")
private val grabBagName = Regex("""(?:Utils?|Helpers?|Misc)$|^(?:utils?|helpers?|misc)$""")

internal enum class CommentSyntax(
    val extensions: Set<String>,
    private val comment: Regex,
    private val stringLiteral: Regex?,
) {
    Kotlin(setOf("kt", "kts"), slashComment, kotlinStringText),
    Slashes(setOf("rs", "bp", "frag", "vert", "glsl"), slashComment, quotedText),
    Nix(setOf("nix"), Regex("""#|/\*"""), nixStringText),
    Toml(setOf("toml"), Regex("#"), quotedText),
    Make(setOf("mk"), Regex("""(?<!\\)#"""), stringLiteral = null),
    LineStart(setOf("properties", "gitignore"), Regex("""^\s*[#!]"""), stringLiteral = null),
    Markup(setOf("xml", "md"), Regex("<!--"), stringLiteral = null),
    ;

    fun code(lines: List<String>): List<String> =
        stringLiteral?.let { literal ->
            lines.joinToString("\n").replace(literal) { match -> match.value.filter { it == '\n' } }.split('\n')
        } ?: lines

    fun opensComment(codeLine: String) = comment.containsMatchIn(codeLine)

    companion object {
        fun of(path: Path): CommentSyntax? = entries.singleOrNull { path.extension in it.extensions }
    }
}

class RepositoryFile(val path: Path, val lines: List<String>)

data class Violation(val path: Path, val line: Int, val rule: Rule)

fun Violation.describe(): String = "${path.invariantSeparatorsPathString}:$line: ${rule.description}"

fun checkRepository(files: List<RepositoryFile>): List<Violation> {
    require(files.isNotEmpty()) { "The repository rules need at least one file to check" }
    return files.flatMap { file ->
        file.projectNameViolations() + file.grabBagViolations() + file.scopedPatternViolations() +
            if (file.isAuthored) file.authoredViolations() else emptyList()
    } + packageCycleViolations(files) + unmergedSourceManifestViolations(files)
}

private val RepositoryFile.isAuthored: Boolean
    get() = path.name !in toolWrittenNames + thirdPartyTexts && path.extension !in toolWrittenExtensions

private fun RepositoryFile.violation(index: Int, rule: Rule) = Violation(path, index + 1, rule)

private fun RepositoryFile.projectNameViolations(): List<Violation> {
    val pathViolation = Violation(path, 0, Rule.ProjectName)
        .takeIf { path.invariantSeparatorsPathString.namesProject() }
    return listOfNotNull(pathViolation) + lines.withIndex()
        .filter { it.value.namesProject() }
        .map { violation(it.index, Rule.ProjectName) }
}

private fun RepositoryFile.grabBagViolations(): List<Violation> {
    val ownNames = path.takeWhile { it.name != EXTENSIONS_DIRECTORY }
    val grabBag = ownNames.any { it.nameWithoutExtension.isGrabBag() }
    return listOfNotNull(Violation(path, 0, Rule.GrabBagName).takeIf { grabBag })
}

private fun String.isGrabBag() = grabBagName.containsMatchIn(this)

private fun String.namesProject() = projectName.containsMatchIn(replace(COPYRIGHT, "").replace(packageRoot, ""))

private fun RepositoryFile.authoredViolations(): List<Violation> {
    val headerStart = lines.indexOfFirst { it.endsWith(COPYRIGHT) }
        .takeIf { it in 0..LAST_HEADER_START && lines.getOrNull(it + 1)?.endsWith(LICENSE) == true }
    val syntax = CommentSyntax.of(path)
    val body = syntax?.code(lines).orEmpty().withIndex().drop(headerStart?.plus(2) ?: 0).let { rest ->
        if (headerStart != null && rest.firstOrNull()?.value?.trim() == "-->") rest.drop(1) else rest
    }
    return listOfNotNull(
        violation(0, Rule.MissingLicenceHeader).takeIf { headerStart == null },
        violation(MAX_LINES - 1, Rule.TooManyLines).takeIf { lines.size >= MAX_LINES },
        violation(0, Rule.UnknownFileType).takeIf { syntax == null },
    ) + lines.withIndex().filter { it.value.length > MAX_COLUMNS }.map { violation(it.index, Rule.LineTooWide) } +
        body.filter { line -> syntax?.opensComment(line.value) == true }
            .map { violation(it.index, Rule.Comment) } +
        body.filter { line -> suppression.containsMatchIn(line.value) }
            .map { violation(it.index, Rule.Suppression) }
}
