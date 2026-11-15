// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.dsp.image

import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.halogenos.apps.folio.dsp.checkNativeSuccess
import org.halogenos.apps.folio.edit.geometry.ProjectiveMatrix

fun ArgbImage.warpInto(target: ArgbImage, outputToSource: ProjectiveMatrix) {
    ImageNative.warp(
        source = bytes,
        sourceWidth = width,
        sourceHeight = height,
        target = target.bytes,
        targetWidth = target.width,
        targetHeight = target.height,
        outputToSource = outputToSource.nativeValues(),
    ).checkNativeSuccess()
}

private fun ProjectiveMatrix.nativeValues(): ByteBuffer =
    ByteBuffer.allocateDirect(values.size * Double.SIZE_BYTES).order(ByteOrder.nativeOrder()).apply {
        asDoubleBuffer().put(values.toDoubleArray())
    }
