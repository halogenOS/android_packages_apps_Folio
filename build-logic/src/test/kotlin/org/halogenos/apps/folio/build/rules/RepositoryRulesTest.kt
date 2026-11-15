// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.build.rules

import kotlin.io.path.Path
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class RepositoryRulesTest {
    private val projectWord = PACKAGE_ROOT.split('.')[1]

    private fun file(name: String, vararg lines: String) = RepositoryFile(Path(name), lines.toList())

    private fun slashFile(vararg body: String) = file("A.kt", "// $COPYRIGHT", "// $LICENSE", *body)

    private fun violationsOf(vararg files: RepositoryFile) = checkRepository(files.toList()).map { it.line to it.rule }

    private fun sourceManifest(module: String) =
        file("$module/src/main/AndroidManifest.xml", "<!--", COPYRIGHT, LICENSE, "-->", "<manifest />")

    private fun soongFile(module: String, vararg body: String) =
        file("$module/Android.bp", "// $COPYRIGHT", "// $LICENSE", *body)

    private fun commentLinesOf(file: RepositoryFile) =
        checkRepository(listOf(file)).filter { it.rule == Rule.Comment }.map(Violation::line)

    @Test
    fun `a file with header and plain code passes`() {
        assertEquals(emptyList<Pair<Int, Rule>>(), violationsOf(slashFile("", "val url = \"https://example.org\"")))
    }

    @Test
    fun `a file without header is reported`() {
        assertEquals(listOf(1 to Rule.MissingLicenceHeader), violationsOf(file("A.kt", "val a = 1")))
    }

    @Test
    fun `slash comments are reported, also directly after code`() {
        assertEquals(listOf(3, 4), commentLinesOf(slashFile("f();// trailing", "/* block */")))
    }

    @Test
    fun `comment tokens inside quoted text are no comments`() {
        val quoted = slashFile("srcs: [\"src/**/*.kt\"],", "val url = \"https://example.org\" + \"\\\"//\"")
        assertEquals(emptyList<Int>(), commentLinesOf(quoted))
    }

    @Test
    fun `comment tokens inside kotlin raw strings are no comments, also over several lines`() {
        val raw = "\"\"\""
        val kotlin = slashFile(
            "val json = $raw{\"source\":\"content://a\"}$raw",
            "val text = $raw",
            "  // text /* text",
            "\"$raw // comment",
        )
        assertEquals(listOf(6), commentLinesOf(kotlin))
    }

    @Test
    fun `nix comments are reported`() {
        val nix = file("a.nix", "# $COPYRIGHT", "# $LICENSE", "{ } # trailing", "/* block */")
        assertEquals(listOf(3, 4), commentLinesOf(nix))
    }

    @Test
    fun `text inside a nix indented string over several lines is no comment`() {
        val nix = file(
            "a.nix",
            "# $COPYRIGHT",
            "# $LICENSE",
            "script = ''",
            "  cp a/*.txt out # text",
            "  echo \"unbalanced",
            "'';",
            "name = \"x\"; # comment",
        )
        assertEquals(listOf(7), commentLinesOf(nix))
    }

    @Test
    fun `a nix indented string ends at the first two quotes that are no escape`() {
        val nix = file("a.nix", "# $COPYRIGHT", "# $LICENSE", "text = '' it''' # text", "'' # comment")
        assertEquals(listOf(4), commentLinesOf(nix))
    }

    @Test
    fun `suppression markers inside a nix indented string are no suppressions`() {
        val nix = file("a.nix", "# $COPYRIGHT", "# $LICENSE", "text = ''", "  @Suppress(\"X\")", "'';")
        assertEquals(emptyList<Pair<Int, Rule>>(), violationsOf(nix))
    }

    @Test
    fun `shader comments are reported`() {
        val shader = file("a.frag", "// $COPYRIGHT", "// $LICENSE", "float half = 0.5; // trailing", "/* block */")
        assertEquals(listOf(3, 4), commentLinesOf(shader))
    }

    @Test
    fun `toml comments are reported`() {
        assertEquals(listOf(3), commentLinesOf(file("a.toml", "# $COPYRIGHT", "# $LICENSE", "key = 1 # trailing")))
    }

    @Test
    fun `makefile comments are reported anywhere on a line, an escaped hash is no comment`() {
        val make = file("a.mk", "# $COPYRIGHT", "# $LICENSE", "# note", "A := \"x\" # trailing", "B := \\#kept")
        assertEquals(listOf(3, 4), commentLinesOf(make))
    }

    @Test
    fun `properties comments start a line, a hash inside a value is no comment`() {
        val properties = file("a.properties", "# $COPYRIGHT", "# $LICENSE", "! bang", "key=value#kept", " # hash")
        assertEquals(listOf(3, 5), commentLinesOf(properties))
    }

    @Test
    fun `markup comments after the header block are reported`() {
        val xml = file("a.xml", "<!--", COPYRIGHT, LICENSE, "-->", "<a><!-- note --></a>")
        assertEquals(listOf(5), commentLinesOf(xml))
    }

    @Test
    fun `lines and files past the limits are reported`() {
        val wide = "x".repeat(MAX_COLUMNS + 1)
        val long = Array(MAX_LINES - 2) { "val a$it = $it" }
        assertEquals(listOf(3 to Rule.LineTooWide), violationsOf(slashFile(wide)))
        assertEquals(listOf(MAX_LINES to Rule.TooManyLines), violationsOf(slashFile(*long)))
    }

    @Test
    fun `the project name is reported outside the copyright line and the package root`() {
        val jniPrefix = PACKAGE_ROOT.replace('.', '_')
        assertEquals(
            listOf(4 to Rule.ProjectName, 0 to Rule.ProjectName),
            violationsOf(
                slashFile("package $PACKAGE_ROOT", "val name = \"$projectWord\"", "val jni = \"$jniPrefix\""),
                file("$projectWord/LICENSE", "terms"),
            ),
        )
    }

    @Test
    fun `tool-written files and third-party texts are exempt from the authoring rules`() {
        val wide = "x".repeat(MAX_COLUMNS + 1)
        assertEquals(
            listOf(1 to Rule.ProjectName),
            violationsOf(file("app/gradle.lockfile", wide), file("Cargo.lock", "# note"), file("LICENSE", projectWord)),
        )
    }

    @Test
    fun `a file type without known comment syntax is reported`() {
        assertEquals(listOf(1 to Rule.UnknownFileType), violationsOf(file("a.yaml", "# $COPYRIGHT", "# $LICENSE")))
    }

    @Test
    fun `suppressed checks are reported outside quoted text`() {
        val kotlin = slashFile("@Suppress(\"X\") val a = 1", "#![allow(dead_code)]", "val text = \"@Suppress\"")
        val xml = file("a.xml", "<!--", COPYRIGHT, LICENSE, "-->", "<a tools:ignore=\"X\" />")
        assertEquals(listOf(3 to Rule.Suppression, 4 to Rule.Suppression), violationsOf(kotlin))
        assertEquals(listOf(5 to Rule.Suppression), violationsOf(xml))
    }

    @Test
    fun `grab-bag file and directory names are reported`() {
        val names = listOf("a/StringUtils.kt", "util/A.kt", "a/ViewHelper.kt", "Utility.kt", "a/Miscount.kt")
        val violations = checkRepository(names.map { file(it, "// $COPYRIGHT", "// $LICENSE") })
        assertEquals(names.take(3), violations.map { it.path.toString() })
        assertEquals(setOf(0 to Rule.GrabBagName), violations.map { it.line to it.rule }.toSet())
    }

    @Test
    fun `packages mirrored under an extensions directory are no grab-bag names`() {
        val names = listOf("m/extensions/android/util/AtomicFile.kt", "m/util/extensions/android/A.kt")
        val violations = checkRepository(names.map { file(it, "// $COPYRIGHT", "// $LICENSE") })
        assertEquals(names.drop(1), violations.map { it.path.toString() })
    }

    @Test
    fun `imports between packages that import each other are reported`() {
        val violations = checkRepository(
            listOf(
                file("m/src/main/kotlin/a/A.kt", "package a", "import b.B"),
                file("m/src/main/kotlin/b/B.kt", "package b", "import c.C.Nested", "import d.*"),
                file("m/src/main/kotlin/c/C.kt", "package c", "import a.A as First"),
                file("m/src/main/kotlin/d/D.kt", "package d", "import kotlin.io.path.name"),
                file("m/src/test/kotlin/b/BTest.kt", "package b", "import a.A"),
            ),
        ).filter { it.rule == Rule.PackageCycle }
        val places = violations.map { it.path.fileName.toString() to it.line }
        assertEquals(listOf("A.kt" to 2, "B.kt" to 2, "C.kt" to 2), places)
    }

    @Test
    fun `an import from a package of another module is no import of its parent package`() {
        val violations = checkRepository(
            listOf(
                file("m/src/main/kotlin/p/P.kt", "package p", "import q.Q"),
                file("m/src/main/kotlin/q/Q.kt", "package q", "import p.r.R"),
                file("n/src/main/kotlin/p/r/R.kt", "package p.r"),
            ),
        )
        assertEquals(emptyList<Violation>(), violations.filter { it.rule == Rule.PackageCycle })
    }

    @Test
    fun `test tags are reported in shipped sources only`() {
        val line = "Modifier.testTag(TAG)"
        val shipped = file("ui/src/main/kotlin/A.kt", "// $COPYRIGHT", "// $LICENSE", line)
        val test = file("ui/src/androidTest/kotlin/A.kt", "// $COPYRIGHT", "// $LICENSE", line)
        assertEquals(listOf(3 to Rule.TestHook), violationsOf(shipped))
        assertEquals(emptyList<Pair<Int, Rule>>(), violationsOf(test))
    }

    @Test
    fun `platform drawables are reported in shipped sources only`() {
        val line = "PLAY(android.R.drawable.ic_media_play),"
        val shipped = file("ui/src/main/kotlin/A.kt", "// $COPYRIGHT", "// $LICENSE", line)
        val test = file("ui/src/androidTest/kotlin/A.kt", "// $COPYRIGHT", "// $LICENSE", line)
        assertEquals(listOf(3 to Rule.PlatformIcon), violationsOf(shipped))
        assertEquals(emptyList<Pair<Int, Rule>>(), violationsOf(test))
    }

    @Test
    fun `platform logging is reported outside the logging module only`() {
        val line = "import android.util.Log"
        val engine = file("engine/src/main/kotlin/A.kt", "// $COPYRIGHT", "// $LICENSE", line)
        val logging = file("logging/src/main/kotlin/A.kt", "// $COPYRIGHT", "// $LICENSE", line)
        assertEquals(listOf(3 to Rule.PlatformLog), violationsOf(engine))
        assertEquals(emptyList<Pair<Int, Rule>>(), violationsOf(logging))
    }

    @Test
    fun `constants holding the ratio of two time or byte units are reported`() {
        val kotlin = file(
            "media/src/test/kotlin/A.kt",
            "// $COPYRIGHT",
            "// $LICENSE",
            "private const val NANOSECONDS_PER_SECOND = 1_000_000_000L",
            "const val MUXER_BYTES_PER_MEBIBYTE = 1_048_576",
            "const val SAMPLES_PER_PACKET = 1_024L",
            "const val FRAMES_PER_SECOND = 10",
        )
        val rust = file(
            "dsp/native/src/lib.rs",
            "// $COPYRIGHT",
            "// $LICENSE",
            "const NANOSECONDS_PER_MICROSECOND: u64 = 1_000;",
        )
        assertEquals(listOf(3 to Rule.UnitRatio, 4 to Rule.UnitRatio), violationsOf(kotlin))
        assertEquals(listOf(3 to Rule.UnitRatio), violationsOf(rust))
    }

    @Test
    fun `unit ratios written as literals or raw divisions are reported outside the unit types`() {
        val lines = arrayOf(
            "private const val US_IN_SECOND = 1_000_000L",
            "val seconds = durationUs / 1_000_000",
            "val bytes = 1_048_576 * sizeMebibytes",
            "val tenths = time.us % SECOND.us",
            "val frames = 60 * frameUs",
            "val items = count * 1_000",
        )
        val feature = file("feature/src/main/kotlin/A.kt", "// $COPYRIGHT", "// $LICENSE", *lines)
        val timePath = "core/src/main/kotlin/org/halogenos/apps/folio/core/time/A.kt"
        val time = file(timePath, "// $COPYRIGHT", "// $LICENSE", lines[1])
        assertEquals((3..6).map { it to Rule.UnitRatio }, violationsOf(feature))
        assertEquals(emptyList<Pair<Int, Rule>>(), violationsOf(time))
    }

    @Test
    fun `skipped recreation is reported in manifests`() {
        val manifest = file(
            "app/src/debug/AndroidManifest.xml",
            "<!--",
            COPYRIGHT,
            LICENSE,
            "-->",
            "<activity android:configChanges=\"orientation\" />",
        )
        assertEquals(listOf(5 to Rule.SkippedRecreation), violationsOf(manifest))
    }

    @Test
    fun `a package named in a build file instead of the module manifest is reported`() {
        val soong = file("ui/Android.bp", "// $COPYRIGHT", "// $LICENSE", "    package_name: \"a.b\",")
        val gradle = file("ui/build.gradle.kts", "// $COPYRIGHT", "// $LICENSE", "    namespace = \"a.b\"")
        val applicationId = file("app/build.gradle.kts", "// $COPYRIGHT", "// $LICENSE", "applicationId = namespace")
        assertEquals(listOf(3 to Rule.SecondPackageName), violationsOf(soong))
        assertEquals(listOf(3 to Rule.SecondPackageName), violationsOf(gradle))
        assertEquals(emptyList<Pair<Int, Rule>>(), violationsOf(applicationId))
    }

    @Test
    fun `a single source file listed in a Soong module is reported`() {
        val soong = file(
            "engine/Android.bp",
            "// $COPYRIGHT",
            "// $LICENSE",
            "        \"src/main/kotlin/org/halogenos/apps/folio/engine/A.kt\",",
            "    srcs: [\"src/main/kotlin/**/*.kt\"],",
        )
        assertEquals(listOf(3 to Rule.HandListedSource), violationsOf(soong))
    }

    @Test
    fun `an additional manifest in a Soong module is reported`() {
        val soong = file(
            "store/Android.bp",
            "// $COPYRIGHT",
            "// $LICENSE",
            "    additional_manifests: [\"src/main/AndroidManifest.xml\"],",
            "    manifest: \":folio-store-manifest\",",
        )
        assertEquals(listOf(3 to Rule.AdditionalManifest), violationsOf(soong))
    }

    @Test
    fun `a source manifest merged into the manifest of the Soong module passes`() {
        val soong = soongFile(
            "store",
            "genrule {",
            "    name: \"folio-store-manifest\",",
            "    defaults: [\"folio-manifest-defaults\"],",
            "}",
            "android_library {",
            "    manifest: \":folio-store-manifest\",",
            "}",
        )
        assertEquals(emptyList<Pair<Int, Rule>>(), violationsOf(sourceManifest("store"), soong))
    }

    @Test
    fun `a source manifest that the manifest of the Soong module does not merge is reported`() {
        val unmergedModule = soongFile(
            "store",
            "genrule {",
            "    name: \"folio-store-manifest\",",
            "}",
            "android_library {",
            "    manifest: \":folio-store-manifest\",",
            "}",
        )
        val plainFile = soongFile("store", "android_library {", "    manifest: \"AndroidManifest.xml\",", "}")
        assertEquals(listOf(7 to Rule.UnmergedSourceManifest), violationsOf(sourceManifest("store"), unmergedModule))
        assertEquals(listOf(4 to Rule.UnmergedSourceManifest), violationsOf(sourceManifest("store"), plainFile))
    }

    @Test
    fun `a source manifest is reported at line 0 without a manifest property to merge it`() {
        val withoutProperty = soongFile("store", "android_library {", "}")
        assertEquals(listOf(0 to Rule.UnmergedSourceManifest), violationsOf(sourceManifest("store"), withoutProperty))
        assertEquals(listOf(0 to Rule.UnmergedSourceManifest), violationsOf(sourceManifest("store")))
    }

    @Test
    fun `wall time bounds are reported in tests only`() {
        val line = "withTimeout(bound) { done.await() }"
        val test = file("app/src/test/kotlin/A.kt", "// $COPYRIGHT", "// $LICENSE", line)
        val shipped = file("app/src/main/kotlin/A.kt", "// $COPYRIGHT", "// $LICENSE", line)
        assertEquals(listOf(3 to Rule.WallTimeBound), violationsOf(test))
        assertEquals(emptyList<Pair<Int, Rule>>(), violationsOf(shipped))
    }

    @Test
    fun `sleeping waits are reported in shipped code and tests`() {
        val shipped = file("app/src/main/kotlin/A.kt", "// $COPYRIGHT", "// $LICENSE", "Thread.sleep(50)")
        val test = file("app/src/androidTest/kotlin/A.kt", "// $COPYRIGHT", "// $LICENSE", "SystemClock.sleep(50)")
        assertEquals(listOf(3 to Rule.SleepingWait), violationsOf(shipped))
        assertEquals(listOf(3 to Rule.SleepingWait), violationsOf(test))
    }

    @Test
    fun `every sleep form is reported, delays only in tests`() {
        val lines = arrayOf("TimeUnit.SECONDS.sleep(1)", "sleep(50)", "delay(retryWait(1))")
        val shipped = file("app/src/main/kotlin/A.kt", "// $COPYRIGHT", "// $LICENSE", *lines)
        val test = file("app/src/test/kotlin/A.kt", "// $COPYRIGHT", "// $LICENSE", *lines)
        assertEquals(listOf(3 to Rule.SleepingWait, 4 to Rule.SleepingWait), violationsOf(shipped))
        assertEquals((3..5).map { it to Rule.SleepingWait }, violationsOf(test))
    }

    @Test
    fun `polling a condition is reported in tests only`() {
        val line = "compose.waitUntil { done }"
        val test = file("app/src/androidTest/kotlin/A.kt", "// $COPYRIGHT", "// $LICENSE", line)
        val shipped = file("app/src/main/kotlin/A.kt", "// $COPYRIGHT", "// $LICENSE", line)
        assertEquals(listOf(3 to Rule.PollingWait), violationsOf(test))
        assertEquals(emptyList<Pair<Int, Rule>>(), violationsOf(shipped))
    }

    @Test
    fun `wall time measured in tests is reported, shipped code may read the clock`() {
        val lines = arrayOf(
            "val began = SystemClock.elapsedRealtime()",
            "val now = System.currentTimeMillis()",
            "val mark = TimeSource.Monotonic.markNow()",
            "val took = measureTime { play() }",
        )
        val test = file("app/src/androidTest/kotlin/A.kt", "// $COPYRIGHT", "// $LICENSE", *lines)
        val shipped = file("app/src/main/kotlin/A.kt", "// $COPYRIGHT", "// $LICENSE", *lines)
        assertEquals((3..6).map { it to Rule.WallTimeMeasured }, violationsOf(test))
        assertEquals(emptyList<Pair<Int, Rule>>(), violationsOf(shipped))
    }

    @Test
    fun `test timeouts and timeout arguments are wall time bounds`() {
        val test = file(
            "app/src/androidTest/kotlin/A.kt",
            "// $COPYRIGHT",
            "// $LICENSE",
            "@Test(timeout = 5_000)",
            "compose.waitUntil(timeoutMillis = bound) { done }",
        )
        assertEquals(
            listOf(3 to Rule.WallTimeBound, 4 to Rule.WallTimeBound, 4 to Rule.PollingWait),
            violationsOf(test),
        )
    }

    @Test
    fun `an empty file list is refused`() {
        assertThrows(IllegalArgumentException::class.java) { checkRepository(emptyList()) }
    }
}
