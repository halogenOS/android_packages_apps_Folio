// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.transport

import org.halogenos.apps.folio.edit.video.ColorDescription
import org.halogenos.apps.folio.gpu.AcceptedTransports
import org.halogenos.apps.folio.media.decode.DeviceDecoder

fun interface ProbedTransports {
    suspend fun acceptedFor(decoder: DeviceDecoder, color: ColorDescription): AcceptedTransports
}
