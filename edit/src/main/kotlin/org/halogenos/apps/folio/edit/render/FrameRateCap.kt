// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.render

import org.halogenos.apps.folio.edit.video.FrameRate

val PlanTarget.frameRateCap: FrameRate?
    get() = when (this) {
        PlanTarget.Preview -> null
        is PlanTarget.Export -> output.settings.fpsCap
    }
