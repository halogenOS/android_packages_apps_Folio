// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.dsp.image

import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.halogenos.apps.folio.dsp.nativeCode
import org.halogenos.apps.folio.edit.tone.Adjustment
import org.halogenos.apps.folio.edit.tone.ColorState

internal fun ColorState.nativeAmounts(): ByteBuffer =
    ByteBuffer.allocateDirect(Adjustment.entries.size * Float.SIZE_BYTES).order(ByteOrder.nativeOrder()).apply {
        Adjustment.entries.forEach { putFloat(it.nativeCode * Float.SIZE_BYTES, amount(it)) }
    }
