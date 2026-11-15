// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.document

import org.halogenos.apps.folio.edit.geometry.CanvasSlot
import org.halogenos.apps.folio.edit.testing.Level
import org.halogenos.apps.folio.edit.testing.LevelModule
import org.halogenos.apps.folio.edit.tools.canvas.CanvasModule
import org.halogenos.apps.folio.edit.tools.speed.SpeedModule
import org.halogenos.apps.folio.edit.tools.speed.SpeedState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class ModuleRegistryTest {
    private object SecondCanvas : EditModule<Level> by LevelModule {
        override val id = ModuleId("canvas.second")
        override val fills = setOf(CanvasSlot)
    }

    private object SecondRate : EditModule<SpeedState> by SpeedModule, ChangesRate by SpeedModule {
        override val id = ModuleId("speed.second")
    }

    @Test
    fun `a registry finds its one rate module`() {
        assertEquals(SpeedModule, ModuleRegistry(listOf(LevelModule, SpeedModule)).rate)
        assertNull(ModuleRegistry(listOf(LevelModule)).rate)
    }

    @Test
    fun `a registry rejects two modules for the rate`() {
        assertThrows(IllegalArgumentException::class.java) { ModuleRegistry(listOf(SpeedModule, SecondRate)) }
    }

    @Test
    fun `a registry rejects two modules for one exclusive slot`() {
        ModuleRegistry(listOf(CanvasModule, LevelModule))
        assertThrows(IllegalArgumentException::class.java) { ModuleRegistry(listOf(CanvasModule, SecondCanvas)) }
    }
}
