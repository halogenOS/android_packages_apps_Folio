// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.core.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class ActionProgressTest {
    private val keys = (1..5).map { testItem(it).key }

    @Test
    fun `an action asks for consent batch by batch and completes with every item`() {
        val first = ActionProgress.start(ActionRequest(MediaAction.TRASH, keys + keys.first()), batchSize = 2)
        assertEquals(keys.take(2), first.pending)
        val second = (first.confirm() as ActionStep.Next).progress
        assertEquals(keys.subList(2, 4), second.pending)
        val third = (second.confirm() as ActionStep.Next).progress
        assertEquals(keys.drop(4), third.pending)
        val notice = (third.confirm() as ActionStep.Ended).notice
        assertEquals(ActionNotice(MediaAction.TRASH, ActionOutcome.COMPLETED, keys, emptyList()), notice)
        assertEquals(NextStep.Undo(ActionRequest(MediaAction.RESTORE, keys)), notice.nextStep)
    }

    @Test
    fun `a refusal after a confirmed batch offers to undo the confirmed items`() {
        val second = started(MediaAction.TRASH, batchSize = 3).confirm() as ActionStep.Next
        val notice = second.progress.end(ActionOutcome.CANCELLED)
        assertEquals(keys.take(3), notice.changed)
        assertEquals(keys.drop(3), notice.unchanged)
        assertEquals(NextStep.Undo(ActionRequest(MediaAction.RESTORE, keys.take(3))), notice.nextStep)
    }

    @Test
    fun `a failure offers to retry the unchanged items`() {
        val second = started(MediaAction.FAVORITE, batchSize = 2).confirm() as ActionStep.Next
        val notice = second.progress.end(ActionOutcome.FAILED)
        assertEquals(NextStep.Retry(ActionRequest(MediaAction.FAVORITE, keys.drop(2))), notice.nextStep)
    }

    @Test
    fun `a refusal before any change offers no next step`() {
        val refused = started(MediaAction.TRASH, batchSize = 10).end(ActionOutcome.CANCELLED)
        assertNull(refused.nextStep)
    }

    @Test
    fun `an action without items cannot be requested`() {
        assertThrows(IllegalArgumentException::class.java) { ActionRequest(MediaAction.FAVORITE, emptyList()) }
    }

    @Test
    fun `trashed items offer restore and delete, favorites offer to remove them`() {
        val trashed = keys.indices.map { testItem(it + 1, trashed = true) }
        assertEquals(listOf(MediaAction.RESTORE, MediaAction.DELETE), MediaAction.availableFor(trashed))
        val favorites = keys.indices.map { testItem(it + 1, favorite = true) }
        assertEquals(listOf(MediaAction.UNFAVORITE, MediaAction.TRASH), MediaAction.availableFor(favorites))
        val mixed = favorites.take(1) + testItem(9)
        assertEquals(listOf(MediaAction.FAVORITE, MediaAction.TRASH), MediaAction.availableFor(mixed))
    }

    private fun started(action: MediaAction, batchSize: Int) =
        ActionProgress.start(ActionRequest(action, keys), batchSize)
}
