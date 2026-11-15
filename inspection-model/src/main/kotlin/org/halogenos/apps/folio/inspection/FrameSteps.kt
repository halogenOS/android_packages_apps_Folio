// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.inspection

import org.halogenos.apps.folio.core.video.FrameStep

const val HOLD_SPEED = 0.1

interface FrameSteps {
    fun step(step: FrameStep)

    fun hold(step: FrameStep)

    fun endHold()
}
