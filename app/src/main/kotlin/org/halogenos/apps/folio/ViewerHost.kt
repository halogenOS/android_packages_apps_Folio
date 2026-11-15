// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalResources
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import org.halogenos.apps.folio.core.library.AccessRequest
import org.halogenos.apps.folio.core.library.ViewerContent
import org.halogenos.apps.folio.core.media.MediaFile
import org.halogenos.apps.folio.library.details.MediaDetailsDialog
import org.halogenos.apps.folio.library.screen.ActionRequests
import org.halogenos.apps.folio.library.screen.LibraryServices
import org.halogenos.apps.folio.ui.AppTheme
import org.halogenos.apps.folio.viewer.MediaViewer
import org.halogenos.apps.folio.viewer.PhotoOpening
import org.halogenos.apps.folio.viewer.ViewerRequests
import org.halogenos.apps.folio.viewer.ViewerServices

internal class ViewerDependencies(
    val services: LibraryServices,
    val viewer: ViewerServices,
    val actionRequests: ActionRequests,
    val snackbar: SnackbarHostState,
    val snackbarHost: @Composable () -> Unit,
    val access: AccessRequest,
    val onRequestAccess: () -> Unit,
)

@Composable
internal fun ViewerHost(
    pages: ViewerContent.Pages,
    opening: PhotoOpening?,
    dependencies: ViewerDependencies,
    onShown: (MediaFile) -> Unit,
    onClose: () -> Unit,
) {
    val services = dependencies.services
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val progress by services.actions.progress.collectAsStateWithLifecycle()
    var information by remember { mutableStateOf<MediaFile?>(null) }
    val editor = rememberLauncherForActivityResult(EditMedia) { saved ->
        saved?.let { scope.launch { dependencies.snackbar.showSnackbar(resources.getString(R.string.saved_copy)) } }
    }
    val requests = ViewerRequests(
        onClose = onClose,
        onShown = onShown,
        onEdit = editor::launch,
        onCommand = dependencies.actionRequests::perform,
        onInformation = { information = it },
        access = dependencies.access,
        onRequestAccess = dependencies.onRequestAccess,
    )
    MediaViewer(
        pages,
        dependencies.viewer,
        requests,
        dependencies.snackbar,
        dependencies.snackbarHost,
        opening,
        actionsEnabled = progress == null,
    )
    AppTheme(dark = true) {
        information?.let { MediaDetailsDialog(it, services.photoDetails, services.descriptions) { information = null } }
    }
}
