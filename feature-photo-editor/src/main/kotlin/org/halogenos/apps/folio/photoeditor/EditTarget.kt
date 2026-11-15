// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.photoeditor

import org.halogenos.apps.folio.core.media.ContentUri
import org.halogenos.apps.folio.edit.draft.DraftOrigin
import org.halogenos.apps.folio.photoeditor.save.SaveDestination
import org.halogenos.apps.folio.store.photos.LocationTags

enum class EditCaller(val draftOrigin: DraftOrigin, val location: LocationTags) {
    THIS_APP(DraftOrigin.LIBRARY, LocationTags.KEEP),
    OTHER_APP_WITH_LOCATION(DraftOrigin.GRANT, LocationTags.KEEP),
    OTHER_APP(DraftOrigin.GRANT, LocationTags.DROP),
}

data class EditTarget(val source: ContentUri, val destination: SaveDestination, val caller: EditCaller)
