// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.decode

import org.halogenos.apps.folio.core.failure.FailureClass
import org.halogenos.apps.folio.media.decode.plan.CandidateTrial

private enum class DecoderRejection {
    FOR_NOW,
    LASTING,
}

class NoUsableDecoder private constructor(val lasting: Boolean) : DecodeFailure.CodecUnavailable(
    "No decoder can read the source video format",
    cause = null,
    if (lasting) FailureClass.UNSUPPORTED_CONTENT else FailureClass.ENCODER,
) {
    constructor(rejections: List<Exception>) :
        this(lasting = rejections.all { it.decoderRejection == DecoderRejection.LASTING })
}

private val Exception.decoderRejection: DecoderRejection?
    get() = when (this) {
        is DecodeFailure.WithoutImage -> DecoderRejection.LASTING
        is DecodeFailure.Refused -> if (permanent) DecoderRejection.LASTING else DecoderRejection.FOR_NOW
        is DecodeFailure.CodecFailed -> DecoderRejection.LASTING.takeIf { permanent }
        else -> null
    }

internal fun decoderTrialOf(candidates: List<DeviceDecoder>): CandidateTrial<DeviceDecoder> =
    CandidateTrial(candidates, rejects = { it.decoderRejection != null }, exhausted = ::NoUsableDecoder)
