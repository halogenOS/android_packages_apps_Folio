// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.library.screen

import kotlin.coroutines.CoroutineContext
import org.halogenos.apps.folio.core.library.MediaLibrary
import org.halogenos.apps.folio.store.actions.MediaActions
import org.halogenos.apps.folio.store.descriptions.DescriptionStore
import org.halogenos.apps.folio.store.details.PhotoDetailsReader
import org.halogenos.apps.folio.store.settings.SettingsStore
import org.halogenos.apps.folio.store.thumbnails.ThumbnailCache

class LibraryServices(
    val library: MediaLibrary,
    val thumbnails: ThumbnailCache,
    val settings: SettingsStore,
    val descriptions: DescriptionStore,
    val photoDetails: PhotoDetailsReader,
    val actions: MediaActions,
    val licenseTexts: suspend () -> List<String>,
    val presentation: CoroutineContext,
)
