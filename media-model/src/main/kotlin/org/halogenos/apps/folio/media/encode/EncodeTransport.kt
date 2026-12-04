// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.encode

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.halogenos.apps.folio.media.decode.ProbeOutput

@Serializable
enum class EncodeTransport(val probedOutput: ProbeOutput) {
    @SerialName("plane")
    PLANE(ProbeOutput.PLANE),

    @SerialName("surface")
    SURFACE(ProbeOutput.SURFACE),

    @SerialName("gl")
    GL(ProbeOutput.SURFACE),
    ;

    val throughSurface: EncodeTransport get() = if (probedOutput == ProbeOutput.SURFACE) this else SURFACE
}
