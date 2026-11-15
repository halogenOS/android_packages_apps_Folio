// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.core.access

import org.halogenos.apps.folio.core.media.ContentUri

sealed interface GrantRelease {
    data object Released : GrantRelease

    data object NotHeld : GrantRelease

    data class Refused(val cause: SecurityException) : GrantRelease
}

interface PersistableReadGrants {
    fun take(uri: ContentUri): Boolean

    fun release(uri: ContentUri): GrantRelease

    fun persisted(): Set<ContentUri>
}
