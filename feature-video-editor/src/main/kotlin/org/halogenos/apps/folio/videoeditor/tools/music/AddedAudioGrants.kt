// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools.music

import org.halogenos.apps.folio.core.access.GrantRelease
import org.halogenos.apps.folio.core.access.PersistableReadGrants
import org.halogenos.apps.folio.core.media.ContentUri

internal class AddedAudioGrants(private val grants: PersistableReadGrants) {
    fun take(uri: ContentUri): Boolean = grants.take(uri)

    fun releaseExcept(kept: Set<ContentUri>): List<GrantRelease.Refused> =
        (grants.persisted() - kept).mapNotNull { grants.release(it) as? GrantRelease.Refused }
}
