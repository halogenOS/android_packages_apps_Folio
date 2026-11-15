// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools.color

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import org.halogenos.apps.folio.edit.tone.Adjustment
import org.halogenos.apps.folio.edit.tools.color.ColorModule
import org.halogenos.apps.folio.store.drafts.ClipboardState
import org.halogenos.apps.folio.ui.AppIcon
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.tools.AdjustmentSharing
import org.halogenos.apps.folio.videoeditor.tools.Availability
import org.halogenos.apps.folio.videoeditor.tools.HostAction
import org.halogenos.apps.folio.videoeditor.tools.TabDescriptor
import org.halogenos.apps.folio.videoeditor.tools.ToolBlocker
import org.halogenos.apps.folio.videoeditor.tools.ToolContext
import org.halogenos.apps.folio.videoeditor.tools.ToolContributions
import org.halogenos.apps.folio.videoeditor.tools.ToolHost
import org.halogenos.apps.folio.videoeditor.tools.ToolKey
import org.halogenos.apps.folio.videoeditor.tools.VideoTool
import org.halogenos.apps.folio.videoeditor.tools.partsWithOwnState
import org.halogenos.apps.folio.videoeditor.tools.pixelEffectAvailability

internal object ColorToolKey : ToolKey

internal class ColorTool(private val sharing: AdjustmentSharing) : VideoTool {
    private val chosen = MutableStateFlow(Adjustment.EXPOSURE)

    override val key = ColorToolKey
    override val tab = TabDescriptor(R.string.video_color_tab, AppIcon.PALETTE)
    override val modules = listOf(ColorModule)

    override fun availability(context: ToolContext): Availability = context.pixelEffectAvailability()

    override fun contributionFlow(context: ToolContext): Flow<ToolContributions> =
        sharing.clipboard.map { clipboard -> contributions(context, clipboard) }

    fun contributions(context: ToolContext, clipboard: ClipboardState) = ToolContributions(
        moreItems = listOf(
            HostAction(R.string.video_color_copy) { sharing.copy(this) },
            HostAction(
                R.string.video_color_paste,
                availability = clipboard.pasteRefusal ?: context.pixelEffectAvailability(),
            ) { sharing.paste(this) },
        ),
        compare = true,
        partBadge = context.partsWithOwnState(ColorModule),
    )

    @Composable
    override fun PinnedRow(host: ToolHost) {
        val adjustment by chosen.collectAsState()
        AdjustmentChoices(host, adjustment) { chosen.value = it }
    }

    @Composable
    override fun Panel(host: ToolHost) {
        val adjustment by chosen.collectAsState()
        AdjustmentControls(host, adjustment)
    }
}

private val ClipboardState.pasteRefusal: Availability.Unavailable?
    get() = when (this) {
        is ClipboardState.Unreadable -> Availability.Unavailable(PasteBlocker.UNREADABLE)
        ClipboardState.Empty, is ClipboardState.Holding, is ClipboardState.CopyFailed ->
            Availability.Unavailable(PasteBlocker.NOTHING_TO_PASTE).takeIf { pastable == null }
    }

internal enum class PasteBlocker(@param:StringRes private val text: Int) : ToolBlocker {
    UNREADABLE(R.string.video_color_paste_unreadable),
    NOTHING_TO_PASTE(R.string.video_color_paste_empty),
    ;

    @Composable
    override fun text() = stringResource(text)
}
