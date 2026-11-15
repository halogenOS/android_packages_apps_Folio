// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.state

import org.halogenos.apps.folio.media.decode.DecodeFailure

internal val DecodeFailure.openFailure: OpenFailure
    get() = when (this) {
        is DecodeFailure.SourceUnreadable, is DecodeFailure.CodecFailed, is DecodeFailure.EndedBeforeFrame ->
            OpenFailure.UNREADABLE
        is DecodeFailure.WithoutVideo -> OpenFailure.NOT_A_VIDEO
        is DecodeFailure.Protected -> OpenFailure.PROTECTED
        is DecodeFailure.CodecUnavailable -> OpenFailure.NO_DECODER
    }
