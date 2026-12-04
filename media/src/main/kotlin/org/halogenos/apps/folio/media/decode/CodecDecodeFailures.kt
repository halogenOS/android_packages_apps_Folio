// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.decode

import android.media.MediaCodec
import org.halogenos.apps.folio.media.codec.CodecFailureKind
import org.halogenos.apps.folio.media.codec.codecFailureKind
import org.halogenos.apps.folio.media.codec.isPermanentCodecFailure

internal fun Exception.asStartFailure(): DecodeFailure.CodecUnavailable =
    if (codecFailureKind == CodecFailureKind.RESOURCES_LOST) {
        DecodeFailure.ResourcesLost(this)
    } else {
        DecodeFailure.Refused(this, permanent = isPermanentCodecFailure)
    }

internal fun MediaCodec.CodecException.asRunFailure(): DecodeFailure =
    if (codecFailureKind == CodecFailureKind.RESOURCES_LOST) {
        DecodeFailure.ResourcesLost(this)
    } else {
        DecodeFailure.CodecFailed(this, permanent = isPermanentCodecFailure)
    }

internal inline fun <R> reportingCodecFailures(block: () -> R): R =
    try {
        block()
    } catch (failure: MediaCodec.CodecException) {
        throw failure.asRunFailure()
    }
