// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.publish

import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.time.Duration.Companion.microseconds
import kotlin.time.Duration.Companion.nanoseconds
import org.halogenos.apps.folio.core.video.SourceTime

private const val UTC_OFFSET = "+00:00"
private const val SUBSECOND_DIGITS = 3
private const val FRAME_SUFFIX_FORMAT = "frame-%02dm%02ds%03d"
private val EXIF_DATE_TIME = DateTimeFormatter.ofPattern("yyyy:MM:dd HH:mm:ss", Locale.ROOT).withZone(ZoneOffset.UTC)

data class ExifDate(val dateTime: String, val offset: String, val subsecond: String)

fun frameTaken(sourceTaken: Instant?, time: SourceTime): Instant? =
    sourceTaken?.plus(time.us, ChronoUnit.MICROS)?.truncatedTo(ChronoUnit.MILLIS)

fun Instant.toExifDate() = ExifDate(
    dateTime = EXIF_DATE_TIME.format(this),
    offset = UTC_OFFSET,
    subsecond = nano.nanoseconds.inWholeMilliseconds.toString().padStart(SUBSECOND_DIGITS, '0'),
)

fun frameSuffix(time: SourceTime): String = time.us.microseconds.toComponents { minutes, seconds, nanoseconds ->
    String.format(Locale.ROOT, FRAME_SUFFIX_FORMAT, minutes, seconds, nanoseconds.nanoseconds.inWholeMilliseconds)
}
