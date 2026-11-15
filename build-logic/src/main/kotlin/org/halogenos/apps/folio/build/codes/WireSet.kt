// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.build.codes

internal enum class RustAccess {
    Code,
    Lookup,
    Index,
}

internal sealed interface KotlinForm {
    data class GeneratedEnum(val name: String) : KotlinForm

    data class ExtensionOn(val type: String) : KotlinForm
}

internal enum class WireSet(val rust: RustAccess, val kotlin: KotlinForm) {
    Failure(RustAccess.Code, KotlinForm.GeneratedEnum("NativeFailure")),
    FilterStyle(RustAccess.Lookup, KotlinForm.ExtensionOn("org.halogenos.apps.folio.edit.tone.FilterStyle")),
    Adjustment(RustAccess.Index, KotlinForm.ExtensionOn("org.halogenos.apps.folio.edit.tone.Adjustment")),
    Speaker(RustAccess.Lookup, KotlinForm.ExtensionOn("org.halogenos.apps.folio.dsp.audio.Speaker")),
}
