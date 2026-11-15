// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.document

import org.halogenos.apps.folio.edit.testing.BrokenModule
import org.halogenos.apps.folio.core.video.SourceInterval
import org.halogenos.apps.folio.edit.testing.LayerModule
import org.halogenos.apps.folio.edit.testing.Level
import org.halogenos.apps.folio.edit.testing.LevelModule
import org.halogenos.apps.folio.edit.testing.source
import org.halogenos.apps.folio.edit.testing.sourceSpan
import org.halogenos.apps.folio.edit.testing.testModules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ModuleStatesTest {
    private val first = EditScope.Part(sourceSpan(0, 10))
    private val second = EditScope.Part(sourceSpan(10, 20))
    private val empty = ModuleStates.EMPTY

    @Test
    fun `an absent entry means the default even when the default changes output`() {
        assertNull(empty[LevelModule, EditScope.Whole])
        assertEquals(Level(2_500), empty.effective(LevelModule, EditScope.Whole))
        assertEquals(Level(2_500), empty.effective(LevelModule, first))
    }

    @Test
    fun `a whole entry equal to the default is removed`() {
        val neutral = empty.with(LevelModule, EditScope.Whole, Level(0))
        assertTrue(neutral.isNotEmpty())
        assertEquals(Level(0), neutral[LevelModule, EditScope.Whole])
        assertEquals(empty, neutral.with(LevelModule, EditScope.Whole, Level(2_500)))
        assertEquals(empty.hashCode(), neutral.with(LevelModule, EditScope.Whole, Level(2_500)).hashCode())
    }

    @Test
    fun `a part entry equal to the whole state is removed and a different one stays`() {
        val whole = empty.with(LevelModule, EditScope.Whole, Level(7_000))
        assertEquals(whole, whole.with(LevelModule, first, Level(7_000)))
        val overridden = whole.with(LevelModule, first, Level(2_500))
        assertEquals(Level(2_500), overridden[LevelModule, first])
        assertEquals(Level(7_000), overridden.effective(LevelModule, second))
    }

    @Test
    fun `a whole change removes parts that now equal it`() {
        val part = empty.with(LevelModule, first, Level(7_000))
        assertEquals(setOf(first.source), part.parts)
        val whole = part.with(LevelModule, EditScope.Whole, Level(7_000))
        assertEquals(empty.with(LevelModule, EditScope.Whole, Level(7_000)), whole)
        assertEquals(emptySet<SourceInterval>(), whole.parts)
    }

    @Test
    fun `an adding part keeps the whole state and drops only the default`() {
        val whole = empty.with(LayerModule, EditScope.Whole, Level(300))
        val part = whole.with(LayerModule, first, Level(300))
        assertEquals(Level(300), part[LayerModule, first])
        assertEquals(Level(0), part.effective(LayerModule, second))
        assertEquals(whole, part.with(LayerModule, first, Level(0)))
    }

    @Test
    fun `entries iterate by module then whole then parts in source order`() {
        val states = empty.with(LevelModule, second, Level(1))
            .with(LayerModule, first, Level(2))
            .with(LevelModule, EditScope.Whole, Level(3))
            .with(LevelModule, first, Level(4))
        assertEquals(
            listOf(
                ModuleKey(LayerModule.id, first),
                ModuleKey(LevelModule.id, EditScope.Whole),
                ModuleKey(LevelModule.id, first),
                ModuleKey(LevelModule.id, second),
            ),
            states.stored.map { it.key },
        )
    }

    @Test
    fun `equal entries in any order are equal states`() {
        val one = empty.with(LevelModule, first, Level(1)).with(LayerModule, EditScope.Whole, Level(2))
        val other = empty.with(LayerModule, EditScope.Whole, Level(2)).with(LevelModule, first, Level(1))
        assertEquals(one, other)
        assertEquals(one.hashCode(), other.hashCode())
        assertNotEquals(one, other.with(LevelModule, first, Level(9)))
    }

    @Test
    fun `a scope the module does not allow is rejected`() {
        assertThrows(IllegalArgumentException::class.java) { empty.with(BrokenModule, first, Level(1)) }
    }

    @Test
    fun `splitting a part gives both halves its entries`() {
        val whole = EditScope.Part(sourceSpan(0, 20))
        val states = empty.with(LevelModule, whole, Level(1)).with(LayerModule, second, Level(2))
        val split = states.split(whole.source, source(10))
        assertEquals(Level(1), split[LevelModule, first])
        assertEquals(Level(1), split[LevelModule, second])
        assertNull(split[LevelModule, whole])
        assertEquals(Level(2), split[LayerModule, second])
        assertEquals(states, states.split(sourceSpan(20, 30), source(25)))
    }

    @Test
    fun `a registry rejects duplicate ids and finds modules by id`() {
        assertThrows(IllegalArgumentException::class.java) { ModuleRegistry(listOf(LevelModule, LevelModule)) }
        assertEquals(LayerModule, testModules[ModuleId("layer")])
        assertNull(testModules[ModuleId("unknown")])
    }

    @Test
    fun `a module is present while any scope holds a non default state`() {
        assertFalse(empty.has(LevelModule))
        assertTrue(empty.with(LevelModule, first, Level(7_000)).has(LevelModule))
        assertTrue(empty.with(LevelModule, EditScope.Whole, Level(7_000)).has(LevelModule))
        assertFalse(empty.with(LevelModule, EditScope.Whole, Level(2_500)).has(LevelModule))
        assertFalse(empty.with(LevelModule, EditScope.Whole, Level(7_000)).has(LayerModule))
    }
}
