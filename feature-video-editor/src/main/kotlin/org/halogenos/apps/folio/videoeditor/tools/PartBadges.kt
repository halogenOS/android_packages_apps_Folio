// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools

import org.halogenos.apps.folio.core.video.SourceInterval
import org.halogenos.apps.folio.edit.document.EditModule
import org.halogenos.apps.folio.edit.document.partScope

internal fun ToolContext.partsWithOwnState(module: EditModule<*>): (SourceInterval) -> Boolean =
    { part -> document.modules[module, document.cuts.partScope(part.start)] != null }
