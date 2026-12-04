// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.decode

import android.media.MediaCodec
import org.halogenos.apps.folio.core.failure.ClassifiedFailure
import org.halogenos.apps.folio.core.failure.FailureClass
import org.halogenos.apps.folio.media.codec.CodecFailureKind
import org.halogenos.apps.folio.media.codec.codecFailureKind

sealed class DecodeFailure(message: String?, cause: Exception?, override val failureClass: FailureClass) :
    Exception(message, cause),
    ClassifiedFailure {
    class SourceUnreadable(cause: Exception) : DecodeFailure(message = null, cause, FailureClass.SOURCE_CHANGED)

    class WithoutVideo :
        DecodeFailure("The source has no video track", cause = null, FailureClass.UNSUPPORTED_CONTENT)

    class Protected : DecodeFailure("The video track is encrypted", cause = null, FailureClass.UNSUPPORTED_CONTENT)

    class CodecFailed(cause: Exception) : DecodeFailure(message = null, cause, FailureClass.ENCODER)

    class EndedBeforeFrame : DecodeFailure(
        "The video track ended before the requested frame",
        cause = null,
        FailureClass.UNSUPPORTED_CONTENT,
    )

    sealed class CodecUnavailable(message: String?, cause: Exception?, failureClass: FailureClass) :
        DecodeFailure(message, cause, failureClass)

    class Missing(mime: String?) :
        CodecUnavailable("The device lists no decoder for $mime", cause = null, FailureClass.UNSUPPORTED_CONTENT)

    class Refused(cause: Exception) : CodecUnavailable(message = null, cause, FailureClass.UNSUPPORTED_CONTENT)

    class WithoutImage(decoder: DeviceDecoder) : CodecUnavailable(
        "${decoder.name} gives no readable image of its frames",
        cause = null,
        FailureClass.ENCODER,
    )

    sealed class Scarce(message: String?, cause: Exception?) :
        CodecUnavailable(message, cause, FailureClass.INTERRUPTED)

    class ResourcesLost(cause: Exception) : Scarce(message = null, cause)

    class Exhausted(decoder: DeviceDecoder) : Scarce("Every instance of ${decoder.name} is leased", cause = null)
}

internal fun Exception.asStartFailure(): DecodeFailure.CodecUnavailable =
    if (codecFailureKind == CodecFailureKind.RESOURCES_LOST) {
        DecodeFailure.ResourcesLost(this)
    } else {
        DecodeFailure.Refused(this)
    }

internal fun MediaCodec.CodecException.asRunFailure(): DecodeFailure =
    if (codecFailureKind == CodecFailureKind.RESOURCES_LOST) {
        DecodeFailure.ResourcesLost(this)
    } else {
        DecodeFailure.CodecFailed(this)
    }

internal inline fun <R> reportingCodecFailures(block: () -> R): R =
    try {
        block()
    } catch (failure: MediaCodec.CodecException) {
        throw failure.asRunFailure()
    }
