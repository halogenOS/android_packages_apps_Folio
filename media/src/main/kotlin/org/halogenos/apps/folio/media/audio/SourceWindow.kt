// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.audio

data class SourceWindow(val offset: Int, val frames: Int, val timeUs: Long) {
    init {
        require(offset >= 0 && frames >= 0) { "A window of decoded PCM has a byte offset and a frame count" }
    }
}
