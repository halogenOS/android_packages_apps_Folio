// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.testing

import java.io.ByteArrayOutputStream
import org.halogenos.apps.folio.edit.document.EditModule
import org.halogenos.apps.folio.edit.document.ModuleRegistry
import org.halogenos.apps.folio.edit.draft.DraftRead
import org.halogenos.apps.folio.edit.draft.VideoDraft
import org.halogenos.apps.folio.edit.draft.VideoDraftCodec
import org.halogenos.apps.folio.edit.video.SourceFacts

fun SourceFacts.reread(draft: VideoDraft, vararg modules: EditModule<*>): DraftRead {
    val stored = ByteArrayOutputStream().also { VideoDraftCodec.write(draft, identity, it) }
    return VideoDraftCodec.read(stored.toByteArray().inputStream(), this, ModuleRegistry(modules.toList()))
}
