// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.editortest.client

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import java.io.File
import java.security.MessageDigest
import java.util.HexFormat
import kotlin.random.Random
import org.halogenos.apps.folio.editortest.CLIENT_AUTHORITY
import org.halogenos.apps.folio.editortest.OutputFixture
import org.halogenos.apps.folio.editortest.SourceFixture

private const val JPEG_QUALITY = 90
private const val PNG_QUALITY = 100
private const val JPEG_WIDTH = 2048
private const val JPEG_HEIGHT = 1536
private const val PNG_WIDTH = 640
private const val PNG_HEIGHT = 480
private const val PNG_INSET = 40f
private const val PNG_CIRCLE_RADIUS = 100f
private const val NOISE_SEED = 7
private val invalidBytes = byteArrayOf(1, 2, 3)

internal val OutputFixture.storedName: String get() = aliasOf?.fileName ?: fileName

internal fun fixtureUri(fileName: String): Uri =
    Uri.Builder().scheme(ContentResolver.SCHEME_CONTENT).authority(CLIENT_AUTHORITY).appendPath(fileName).build()

internal fun Context.fixtureFile(fileName: String) = File(filesDir, fileName)

internal fun SourceFixture.writeTo(file: File) = file.outputStream().use { output ->
    when (this) {
        SourceFixture.JPEG -> noisyPhoto().compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, output)
        SourceFixture.PNG -> shapesWithTransparentCorners().compress(Bitmap.CompressFormat.PNG, PNG_QUALITY, output)
        SourceFixture.INVALID -> output.write(invalidBytes)
    }
}

internal fun File.sha256(): String = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(readBytes()))

private fun noisyPhoto(): Bitmap {
    val random = Random(NOISE_SEED)
    val row = IntArray(JPEG_WIDTH)
    return Bitmap.createBitmap(JPEG_WIDTH, JPEG_HEIGHT, Bitmap.Config.ARGB_8888).apply {
        for (y in 0 until height) {
            for (x in row.indices) row[x] = Color.rgb(x * 255 / width, y * 255 / height, random.nextInt(256))
            setPixels(row, 0, width, 0, y, width, 1)
        }
    }
}

private fun shapesWithTransparentCorners(): Bitmap =
    Bitmap.createBitmap(PNG_WIDTH, PNG_HEIGHT, Bitmap.Config.ARGB_8888).apply {
        val canvas = Canvas(this)
        val paint = Paint().apply { color = Color.rgb(0x50, 0x80, 0x70) }
        canvas.drawRect(PNG_INSET, PNG_INSET, width - PNG_INSET, height - PNG_INSET, paint)
        paint.color = Color.rgb(0xe0, 0x90, 0x50)
        canvas.drawCircle(width / 2f, height / 2f, PNG_CIRCLE_RADIUS, paint)
    }
