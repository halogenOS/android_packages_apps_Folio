// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.store.access

import android.content.ContentResolver
import android.content.Intent
import org.halogenos.apps.folio.core.access.GrantRelease
import org.halogenos.apps.folio.core.access.PersistableReadGrants
import org.halogenos.apps.folio.core.media.ContentUri
import org.halogenos.apps.folio.store.library.of
import org.halogenos.apps.folio.store.library.toUri

class ResolverReadGrants(private val resolver: ContentResolver) : PersistableReadGrants {
    override fun take(uri: ContentUri): Boolean = try {
        resolver.takePersistableUriPermission(uri.toUri(), Intent.FLAG_GRANT_READ_URI_PERMISSION)
        true
    } catch (_: SecurityException) {
        false
    }

    override fun release(uri: ContentUri): GrantRelease {
        if (uri !in persisted()) return GrantRelease.NotHeld
        return try {
            resolver.releasePersistableUriPermission(uri.toUri(), Intent.FLAG_GRANT_READ_URI_PERMISSION)
            GrantRelease.Released
        } catch (refusal: SecurityException) {
            GrantRelease.Refused(refusal)
        }
    }

    override fun persisted(): Set<ContentUri> =
        resolver.persistedUriPermissions.filter { it.isReadPermission }
            .mapNotNullTo(HashSet()) { ContentUri.of(it.uri) }
}
