// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.session

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import org.halogenos.apps.folio.core.media.ContentUri
import org.halogenos.apps.folio.videoeditor.tools.VideoTools

internal fun videoEditorSessionFactory(
    content: ContentUri,
    services: VideoEditorServices,
    toolsOf: (ToolServices) -> VideoTools,
): ViewModelProvider.Factory = viewModelFactory {
    initializer { VideoEditorSession(content, services, toolsOf) }
}
