// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.fixtures

import java.io.OutputStream
import java.nio.file.Path
import kotlinx.serialization.DeserializationStrategy

internal class MediaTools {
    fun encode(vararg arguments: String, frames: (OutputStream) -> Unit) {
        run(listOf(FFMPEG, *QUIET, *arguments), frames)
    }

    fun convert(vararg arguments: String) {
        run(listOf(FFMPEG, *QUIET, "-nostdin", *arguments)) {}
    }

    fun <T> probe(path: Path, result: DeserializationStrategy<T>, vararg arguments: String): T {
        val output = run(listOf(FFPROBE, "-v", "error", *arguments, "-of", "json", path.toString())) {}
        return probeJson.decodeFromString(result, output)
    }

    private fun run(command: List<String>, input: (OutputStream) -> Unit): String {
        val process = ProcessBuilder(command).redirectError(ProcessBuilder.Redirect.INHERIT).start()
        process.outputStream.use(input)
        val output = process.inputStream.use { it.readBytes().decodeToString() }
        check(process.waitFor() == 0) { "${command.first()} failed: ${command.joinToString(" ")}" }
        return output
    }

    private companion object {
        const val FFMPEG = "ffmpeg"
        const val FFPROBE = "ffprobe"
        val QUIET = arrayOf("-hide_banner", "-loglevel", "error", "-y")
    }
}
