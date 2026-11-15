// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.workspace

import androidx.compose.ui.Modifier
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.halogenos.apps.folio.videoeditor.tools.PreviewStage
import org.halogenos.apps.folio.videoeditor.tools.TemporaryPanel
import org.halogenos.apps.folio.videoeditor.tools.ToolChoice

internal enum class PreviewGestureTier(val precedence: Int) {
    ACTIVE_TAB(precedence = 0),
    TEMPORARY_PANEL(precedence = 1),
}

internal class PreviewGestureArbiter {
    private class Claim(val tier: PreviewGestureTier, val gestures: Modifier)

    private var claims = emptyList<Claim>()
    private val mutableActive = MutableStateFlow<Modifier?>(null)

    val active: StateFlow<Modifier?> = mutableActive.asStateFlow()

    fun claim(tier: PreviewGestureTier, gestures: Modifier): AutoCloseable {
        val claim = Claim(tier, gestures)
        change { it + claim }
        return AutoCloseable { change { it - claim } }
    }

    private fun change(edit: (List<Claim>) -> List<Claim>) {
        claims = edit(claims)
        val highest = claims.maxOfOrNull { it.tier.precedence }
        mutableActive.value = claims.lastOrNull { it.tier.precedence == highest }?.gestures
    }
}

internal class WorkspacePreviewStage private constructor(
    private val tier: PreviewGestureTier,
    private val arbiter: PreviewGestureArbiter,
    private val choice: ToolChoice,
) : PreviewStage {
    constructor(choice: ToolChoice) : this(PreviewGestureTier.ACTIVE_TAB, PreviewGestureArbiter(), choice)

    val temporaryPanel: StateFlow<TemporaryPanel?> get() = choice.temporaryPanel

    val claimedGestures: StateFlow<Modifier?> get() = arbiter.active

    override val insideTemporaryPanel: PreviewStage by lazy {
        WorkspacePreviewStage(PreviewGestureTier.TEMPORARY_PANEL, arbiter, choice)
    }

    override fun openTemporaryPanel(panel: TemporaryPanel) = choice.openTemporaryPanel(panel)

    override fun closeTemporaryPanel() = choice.closeTemporaryPanel()

    override fun claimPreviewGestures(gestures: Modifier): AutoCloseable = arbiter.claim(tier, gestures)
}
