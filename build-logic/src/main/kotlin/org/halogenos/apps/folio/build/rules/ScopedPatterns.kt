// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.build.rules

import kotlin.io.path.invariantSeparatorsPathString

private class ScopedPattern(
    val rule: Rule,
    val pattern: Regex,
    val searchesStrings: Boolean = false,
    val applies: (String) -> Boolean,
)

private fun String.isUnder(sourceSet: String) = contains("/src/$sourceSet/") || startsWith("src/$sourceSet/")

private val wallTimeBounds = Regex("""\bwithTimeout(?:OrNull)?\b|@Test\s*\(\s*timeout\b|\btimeoutMillis\b""")
private val sleeps = Regex("""\bsleep\s*\(|::sleep\b""")
private val delays = Regex("""\bdelay\s*\(""")
private val polls = Regex("""\bwaitUntil\s*[({]""")
private val wallClockReads =
    Regex("""\bSystemClock\.elapsedRealtime\w*|\bSystem\.currentTimeMillis\b|\bTimeSource\.Monotonic\b|\bmeasureTime""")

private val platformDrawable = Regex("""\bandroid\.R\.drawable\b""")

private val platformLog = Regex("""\bandroid\.util\.(?:Log\b|\*)""")

private val timeAndByteUnits = listOf(
    "NANOSECOND", "MICROSECOND", "MILLISECOND", "SECOND", "MINUTE", "HOUR", "DAY", "WEEK",
    "BIT", "BYTE", "KILOBYTE", "KIBIBYTE", "MEGABYTE", "MEBIBYTE", "GIGABYTE", "GIBIBYTE", "NS", "US", "MS",
).joinToString("|")
private val unitRatioConstant =
    Regex("""\b(?:val|const)\s+(?:[A-Z0-9]+_)*(?:$timeAndByteUnits)S?_(?:PER|IN)_(?:$timeAndByteUnits)\b""")
private const val UNIT_FACTOR = """(?:1_?000(?:_?000){0,2}|1_?048_?576|3_?600|86_?400)L?"""
private const val UNIT_VALUE = """\b(?:us|ms|ns|\w*(?:Us|Ms|Ns|Bytes|bytes))\b"""
private val unitRatioLiteral = Regex(
    """$UNIT_VALUE\s*[*/%]\s*$UNIT_FACTOR\b|\b$UNIT_FACTOR\s*[*/]\s*[\w.]*$UNIT_VALUE|\.us\s*[/%]\s*[\w.]+\.us\b""",
)

private val soongPackageName = Regex("""\bpackage_name\s*:""")
private val gradleNamespace = Regex("""\bnamespace\s*=""")
private val singleKotlinSource = Regex(""""[^"*]*\bsrc/[^"*]*\.kt"""")
private val soongAdditionalManifest = Regex("""\badditional_manifests\s*:""")

private fun String.isUnitType() = contains("/folio/core/time/") || contains("/folio/core/bytes/")

private fun String.isTest() = isUnder("test") || isUnder("androidTest")

private fun String.isSoongModule() = endsWith("Android.bp")

private val scopedPatterns = listOf(
    ScopedPattern(Rule.TestHook, Regex("""\btestTag\b""")) { it.isUnder("main") && it.endsWith(".kt") },
    ScopedPattern(Rule.PlatformIcon, platformDrawable) { it.isUnder("main") && it.endsWith(".kt") },
    ScopedPattern(Rule.SkippedRecreation, Regex("""android:configChanges\s*=""")) {
        it.substringAfterLast('/') == "AndroidManifest.xml"
    },
    ScopedPattern(Rule.WallTimeBound, wallTimeBounds) { it.isTest() },
    ScopedPattern(Rule.SleepingWait, sleeps) { it.endsWith(".kt") },
    ScopedPattern(Rule.SleepingWait, delays) { it.isTest() && it.endsWith(".kt") },
    ScopedPattern(Rule.PollingWait, polls) { it.isTest() && it.endsWith(".kt") },
    ScopedPattern(Rule.WallTimeMeasured, wallClockReads) { it.isTest() && it.endsWith(".kt") },
    ScopedPattern(Rule.PlatformLog, platformLog) { !it.startsWith("logging/") && it.endsWith(".kt") },
    ScopedPattern(Rule.UnitRatio, unitRatioConstant) { it.endsWith(".kt") || it.endsWith(".rs") },
    ScopedPattern(Rule.UnitRatio, unitRatioLiteral) { (it.endsWith(".kt") || it.endsWith(".rs")) && !it.isUnitType() },
    ScopedPattern(Rule.SecondPackageName, soongPackageName) { it.isSoongModule() },
    ScopedPattern(Rule.SecondPackageName, gradleNamespace) { it.endsWith("build.gradle.kts") },
    ScopedPattern(Rule.HandListedSource, singleKotlinSource, searchesStrings = true) { it.isSoongModule() },
    ScopedPattern(Rule.AdditionalManifest, soongAdditionalManifest) { it.isSoongModule() },
)

internal fun RepositoryFile.scopedPatternViolations(): List<Violation> {
    val location = path.invariantSeparatorsPathString
    val code = CommentSyntax.of(path)?.code(lines) ?: lines
    return scopedPatterns.filter { it.applies(location) }.flatMap { scoped ->
        (if (scoped.searchesStrings) lines else code).withIndex()
            .filter { scoped.pattern.containsMatchIn(it.value) }
            .map { Violation(path, it.index + 1, scoped.rule) }
    }
}
