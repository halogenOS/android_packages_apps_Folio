// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.codec

import android.media.MediaCodec
import java.io.IOException

private val lostResourceErrors =
    setOf(MediaCodec.CodecException.ERROR_INSUFFICIENT_RESOURCE, MediaCodec.CodecException.ERROR_RECLAIMED)

enum class CodecFailureKind {
    TRANSIENT,
    RESOURCES_LOST,
    PERMANENT,
}

val Throwable.codecFailureKind: CodecFailureKind
    get() = when {
        this is MediaCodec.CodecException && errorCode in lostResourceErrors -> CodecFailureKind.RESOURCES_LOST
        this is MediaCodec.CodecException ->
            if (isTransient || isRecoverable) CodecFailureKind.TRANSIENT else CodecFailureKind.PERMANENT
        this is IOException -> CodecFailureKind.RESOURCES_LOST
        this is IllegalArgumentException -> CodecFailureKind.PERMANENT
        else -> CodecFailureKind.TRANSIENT
    }

val Throwable.isPermanentCodecFailure: Boolean get() = codecFailureKind == CodecFailureKind.PERMANENT

val RuntimeException.rejectsConfiguration: Boolean
    get() = this is IllegalArgumentException || this is MediaCodec.CodecException
