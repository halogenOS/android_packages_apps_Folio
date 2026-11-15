// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.document

import org.halogenos.apps.folio.edit.video.InputRef
import org.halogenos.apps.folio.edit.video.SplitResult
import org.halogenos.apps.folio.edit.video.VideoCuts

data class VideoDocument(val cuts: VideoCuts, val modules: ModuleStates = ModuleStates.EMPTY) {
    init {
        require(modules.parts.all(cuts::hasPart)) { "Every part state refers to a part of the cuts" }
    }

    val inputs: List<InputRef>
        get() = modules.stored.map { it.state }.filterIsInstance<ReadsInputs>().flatMap { it.inputs }
            .distinctBy(InputRef::uri)

    val changed: Boolean get() = cuts.changed || modules.isNotEmpty()

    fun split(cut: SplitResult.Splits): VideoDocument {
        val divided = cuts.partAt(cut.at)
        return copy(cuts = cuts.split(cut), modules = modules.split(divided, cut.at))
    }

    fun <S : ModuleState> with(module: EditModule<S>, scope: EditScope, state: S): VideoDocument =
        copy(modules = modules.with(module, scope, state))

    fun withoutModules(modules: Iterable<EditModule<*>>): VideoDocument =
        copy(modules = modules.fold(this.modules, ModuleStates::without))
}
