// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.inspection

import android.view.Surface
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.media.decode.DeviceDecoder

internal class PlayerParking {
    private var parked: ParkingOutput? = null
    private var refused = false

    fun surfaceFor(size: PixelSize?, decoder: DeviceDecoder, onFailed: () -> Unit): Surface? {
        if (refused || size == null || decoder.instances <= FrameOutputs.COUNT) return null
        val output = parked ?: ParkingOutput.create(size) { failed -> drop(failed, onFailed) }
        parked = output
        refused = output == null
        return output?.surface
    }

    fun stop(): Boolean {
        if (parked == null || refused) return false
        refused = true
        return true
    }

    fun release() {
        parked?.close()
        parked = null
        refused = false
    }

    private fun drop(failed: ParkingOutput, onFailed: () -> Unit) {
        if (parked !== failed) return
        refused = true
        parked = null
        onFailed()
        failed.close()
    }
}
