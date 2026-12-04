// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.filmstrip

import org.halogenos.apps.folio.media.decode.DecodeFailure
import org.halogenos.apps.folio.media.decode.NoUsableDecoder

internal enum class AfterTileFailure {
    NEXT_GROUP,
    NEXT_FILL,
    NEVER,
}

internal val DecodeFailure.afterTileFailure: AfterTileFailure
    get() = when (this) {
        is DecodeFailure.CodecFailed, is DecodeFailure.EndedBeforeFrame -> AfterTileFailure.NEXT_GROUP
        is NoUsableDecoder -> if (lasting) AfterTileFailure.NEVER else AfterTileFailure.NEXT_FILL
        is DecodeFailure.Missing, is DecodeFailure.Protected, is DecodeFailure.WithoutVideo -> AfterTileFailure.NEVER
        is DecodeFailure.CodecUnavailable, is DecodeFailure.SourceUnreadable -> AfterTileFailure.NEXT_FILL
    }
