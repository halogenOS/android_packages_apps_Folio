// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.save

import org.halogenos.apps.folio.edit.output.OutputPreset
import org.halogenos.apps.folio.edit.render.RenderPlan
import org.halogenos.apps.folio.edit.video.SdrConversion
import org.halogenos.apps.folio.videoeditor.output.SheetOutput
import org.halogenos.apps.folio.videoeditor.tools.SaveBadge
import org.halogenos.apps.folio.videoeditor.tools.SaveNote
import org.halogenos.apps.folio.videoeditor.tools.SaveRow

internal enum class SaveBlock(val inFooter: Boolean) {
    HELD(inFooter = true),
    STORAGE_SHORT(inFooter = false),
    UNSUPPORTED_OUTPUT(inFooter = false),
    RESOLVING(inFooter = true),
}

internal data class SaveSheetModel(
    val output: SheetOutput,
    val preset: OutputPreset,
    val availability: SaveAvailability,
    val rows: List<SaveRow>,
    val notes: List<SaveNote>,
    val badges: List<SaveBadge>,
) {
    val block: SaveBlock?
        get() = SaveBlock.HELD.takeIf { availability is SaveAvailability.Blocked } ?: when (output) {
            is SheetOutput.Resolving -> SaveBlock.RESOLVING
            is SheetOutput.Unwritable -> SaveBlock.UNSUPPORTED_OUTPUT
            is SheetOutput.Writable -> SaveBlock.STORAGE_SHORT.takeUnless { output.preflight.allowed }
        }

    val canSave: Boolean get() = block == null
}

internal fun saveBadges(tools: List<SaveBadge>, pixelPasses: Boolean, plan: RenderPlan<*>): List<SaveBadge> =
    buildList {
        addAll(tools)
        if (!pixelPasses && !plan.video.pixelIdentity) add(EditorSaveBadge.PREVIEW_WITHOUT_EFFECTS)
        if (plan.video.sdrConversion == SdrConversion.HDR_TONE_MAP) add(EditorSaveBadge.HDR_CONVERSION)
    }.distinct()
