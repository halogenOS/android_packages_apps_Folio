// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.power

import android.os.PowerManager
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThermalStatusTest {
    @Test
    fun severeAndHigherStatusesAreHot() {
        assertFalse(thermalStatusIsHot(PowerManager.THERMAL_STATUS_MODERATE))
        assertTrue(thermalStatusIsHot(PowerManager.THERMAL_STATUS_SEVERE))
        assertTrue(thermalStatusIsHot(PowerManager.THERMAL_STATUS_CRITICAL))
        assertTrue(thermalStatusIsHot(PowerManager.THERMAL_STATUS_SHUTDOWN))
    }
}
