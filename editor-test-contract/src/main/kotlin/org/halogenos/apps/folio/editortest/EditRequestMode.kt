// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.editortest

const val EDITOR_PACKAGE = "org.halogenos.apps.folio"
const val EDITOR_ACTIVITY = "$EDITOR_PACKAGE.EditorActivity"
const val CLIENT_PACKAGE = "org.halogenos.apps.folio.editortest.client"
const val CLIENT_AUTHORITY = "$CLIENT_PACKAGE.files"
const val REQUEST_ACTIVITY = "$CLIENT_PACKAGE.RequestActivity"
const val MODE_EXTRA = "mode"

const val RECEIPT_ACTION = "$CLIENT_PACKAGE.action.RECEIPT"
const val RECEIPT_EXTRA = "receipt"

const val PIPE_WRITE_STARTED_ACTION = "$CLIENT_PACKAGE.action.PIPE_WRITE_STARTED"
const val RELEASE_FILE = "release"
private const val PNG_TYPE = "image/png"
private const val JPEG_TYPE = "image/jpeg"

enum class SourceFixture(val fileName: String, val type: String) {
    JPEG("source.jpg", JPEG_TYPE),
    PNG("source.png", PNG_TYPE),
    INVALID("invalid.png", PNG_TYPE),
}

enum class OutputFixture(
    val fileName: String,
    val type: String,
    val writtenType: String = type,
    val writesThroughPipe: Boolean = false,
    val aliasOf: SourceFixture? = null,
) {
    PNG("output.png", PNG_TYPE),
    JPEG("output.jpg", JPEG_TYPE),
    WEBP("output.webp", "image/webp"),
    UNKNOWN("output.bin", "application/octet-stream"),
    UNSUPPORTED("output.heic", "image/heic"),
    TYPED_BY_CONTENT("output.dynamic", PNG_TYPE, writtenType = "image/webp"),
    SOURCE_ALIAS("alias.png", PNG_TYPE, aliasOf = SourceFixture.PNG),
    PIPE("pipe.png", PNG_TYPE, writesThroughPipe = true),
    HELD_PIPE("held.jpg", JPEG_TYPE, writesThroughPipe = true),
}

enum class EditRequestMode(val source: SourceFixture, val output: OutputFixture? = null) {
    JPEG(SourceFixture.JPEG),
    PNG(SourceFixture.PNG),
    INVALID(SourceFixture.INVALID),
    OUTPUT(SourceFixture.PNG, OutputFixture.PNG),
    SOURCE_ALIAS(SourceFixture.PNG, OutputFixture.SOURCE_ALIAS),
    OUTPUT_JPEG(SourceFixture.PNG, OutputFixture.JPEG),
    OUTPUT_WEBP(SourceFixture.PNG, OutputFixture.WEBP),
    OUTPUT_UNKNOWN(SourceFixture.PNG, OutputFixture.UNKNOWN),
    OUTPUT_UNSUPPORTED(SourceFixture.PNG, OutputFixture.UNSUPPORTED),
    OUTPUT_TYPED_BY_CONTENT(SourceFixture.PNG, OutputFixture.TYPED_BY_CONTENT),
    PIPE(SourceFixture.PNG, OutputFixture.PIPE),
    HELD_PIPE(SourceFixture.JPEG, OutputFixture.HELD_PIPE),
}
