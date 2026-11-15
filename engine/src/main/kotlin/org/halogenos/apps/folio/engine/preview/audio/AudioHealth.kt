// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.preview.audio

import org.halogenos.apps.folio.media.decode.DecodeFailure

sealed interface AudioHealth {
    data object Playable : AudioHealth

    data class Failed(val cause: DecodeFailure) : AudioHealth
}
