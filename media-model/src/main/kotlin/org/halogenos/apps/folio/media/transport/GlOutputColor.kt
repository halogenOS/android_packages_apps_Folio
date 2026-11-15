// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.transport

import org.halogenos.apps.folio.edit.render.VideoGraphSpec
import org.halogenos.apps.folio.edit.video.ColorDescription
import org.halogenos.apps.folio.edit.video.ColorRange
import org.halogenos.apps.folio.edit.video.ColorStandard
import org.halogenos.apps.folio.edit.video.ColorTransfer
import org.halogenos.apps.folio.edit.video.SdrConversion

val SDR_BT709 = ColorDescription(ColorStandard.BT709, ColorRange.LIMITED, ColorTransfer.SDR_VIDEO)

fun VideoGraphSpec.outputColor(content: ColorDescription): ColorDescription =
    if (sdrConversion == SdrConversion.HDR_TONE_MAP) SDR_BT709 else content
