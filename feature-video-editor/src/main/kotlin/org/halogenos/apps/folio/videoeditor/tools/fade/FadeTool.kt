// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools.fade

import org.halogenos.apps.folio.edit.tools.fade.FadeModule
import org.halogenos.apps.folio.videoeditor.R
import org.halogenos.apps.folio.videoeditor.tools.HostAction
import org.halogenos.apps.folio.videoeditor.tools.ToolContext
import org.halogenos.apps.folio.videoeditor.tools.ToolContributions
import org.halogenos.apps.folio.videoeditor.tools.ToolKey
import org.halogenos.apps.folio.videoeditor.tools.VideoTool
import org.halogenos.apps.folio.videoeditor.tools.color.ColorToolKey
import org.halogenos.apps.folio.videoeditor.tools.pixelEffectAvailability

internal object FadeToolKey : ToolKey

internal class FadeTool : VideoTool {
    override val key = FadeToolKey
    override val modules = listOf(FadeModule)

    override fun contributions(context: ToolContext) = ToolContributions(
        tabActions = mapOf(
            ColorToolKey to listOf(
                HostAction(
                    R.string.video_fade_action,
                    availability = context.pixelEffectAvailability(),
                ) { stage.openTemporaryPanel(fadePanel()) },
            ),
        ),
        compare = true,
    )
}
