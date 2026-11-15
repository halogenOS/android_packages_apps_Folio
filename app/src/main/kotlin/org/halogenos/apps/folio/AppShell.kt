// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.serialization.builtins.nullable
import org.halogenos.apps.folio.core.library.MediaPermissions
import org.halogenos.apps.folio.core.library.OpenedView
import org.halogenos.apps.folio.core.library.ViewerContent
import org.halogenos.apps.folio.core.library.contentIn
import org.halogenos.apps.folio.core.media.MediaFile
import org.halogenos.apps.folio.core.media.MediaItem
import org.halogenos.apps.folio.library.screen.LibraryRequests
import org.halogenos.apps.folio.library.screen.LibraryScreen
import org.halogenos.apps.folio.library.screen.LibraryServices
import org.halogenos.apps.folio.library.screen.MediaActionEffects
import org.halogenos.apps.folio.library.screen.rememberActionRequests
import org.halogenos.apps.folio.library.screen.saver
import org.halogenos.apps.folio.store.library.MediaResolver
import org.halogenos.apps.folio.store.library.Resolution
import org.halogenos.apps.folio.ui.AppTheme
import org.halogenos.apps.folio.ui.anchors.LocalTileAnchors
import org.halogenos.apps.folio.ui.anchors.TileAnchors
import org.halogenos.apps.folio.viewer.HideOpeningTile
import org.halogenos.apps.folio.viewer.PhotoLaunch
import org.halogenos.apps.folio.viewer.PhotoOpening
import org.halogenos.apps.folio.viewer.ViewerLoading
import org.halogenos.apps.folio.viewer.ViewerServices

class ShellRequests(
    val onRequestAccess: () -> Unit,
    val onPick: (List<MediaItem>) -> Unit,
    val onFinish: () -> Unit,
)

@Composable
internal fun AppShell(
    services: LibraryServices,
    viewer: ViewerServices,
    resolver: MediaResolver,
    permissions: MediaPermissions,
    launch: LaunchRequest,
    requests: ShellRequests,
) {
    val anchors = remember { TileAnchors() }
    val snackbar = remember { SnackbarHostState() }
    val snackbarHost: @Composable () -> Unit = remember(snackbar) { { SnackbarHost(snackbar) } }
    val actionRequests = rememberActionRequests(services.actions, snackbar)
    MediaActionEffects(services.actions, snackbar, actionRequests::run)
    val dependencies = ViewerDependencies(
        services,
        viewer,
        actionRequests,
        snackbar,
        snackbarHost,
        permissions.request,
        requests.onRequestAccess,
    )
    var opened by rememberSaveable(stateSaver = OpenedView.serializer().nullable.saver()) {
        mutableStateOf<OpenedView?>(null)
    }
    var opening by remember { mutableStateOf<PhotoOpening?>(null) }
    val viewing = opened != null || launch is LaunchRequest.View
    val focus = LocalFocusManager.current
    LaunchedEffect(viewing) { if (viewing) focus.clearFocus(force = true) }
    HideOpeningTile(anchors, opening)
    fun close() {
        opened = null
        opening = null
    }
    CompositionLocalProvider(LocalTileAnchors provides anchors) {
        Box(Modifier.fillMaxSize()) {
            Box(if (viewing) Modifier.behindViewer() else Modifier) {
                LibraryScreen(
                    services = services,
                    permissions = permissions,
                    picker = (launch as? LaunchRequest.Pick)?.request,
                    requests = LibraryRequests(
                        onRequestAccess = requests.onRequestAccess,
                        onOpen = { item, view ->
                            opening = PhotoLaunch.capture(item, anchors)?.let(::PhotoOpening)
                            opened = OpenedView(view, item.key)
                        },
                        onPick = requests.onPick,
                    ),
                    actionRequests = actionRequests,
                    snackbarHost = if (viewing) ({}) else snackbarHost,
                )
            }
            when (launch) {
                is LaunchRequest.View -> ViewedMedia(dependencies, resolver, launch, requests.onFinish)
                LaunchRequest.Browse, is LaunchRequest.Pick -> opened?.let { view ->
                    val onShown: (MediaFile) -> Unit = { file ->
                        file.libraryItem?.let { opened = view.copy(current = it.key) }
                    }
                    OpenedMedia(dependencies, view, opening, onShown, ::close)
                }
            }
        }
        if (viewing) AppTheme(dark = true) { actionRequests.Confirmation() } else actionRequests.Confirmation()
    }
}

private fun Modifier.behindViewer(): Modifier =
    clearAndSetSemantics {}.focusProperties { onEnter = { cancelFocusChange() } }.focusGroup()

@Composable
private fun OpenedMedia(
    dependencies: ViewerDependencies,
    view: OpenedView,
    opening: PhotoOpening?,
    onShown: (MediaFile) -> Unit,
    onClose: () -> Unit,
) {
    val library by dependencies.services.library.state.collectAsStateWithLifecycle()
    when (val content = remember(library, view) { view.contentIn(library) }) {
        ViewerContent.Loading -> ViewerLoading(onClose)
        ViewerContent.Gone -> LaunchedEffect(Unit) { onClose() }
        is ViewerContent.Pages -> ViewerHost(content, opening, dependencies, onShown, onClose)
    }
}

@Composable
private fun ViewedMedia(
    dependencies: ViewerDependencies,
    resolver: MediaResolver,
    launch: LaunchRequest.View,
    onClose: () -> Unit,
) {
    val library by dependencies.services.library.state.collectAsStateWithLifecycle()
    val viewed by produceState<Resolution?>(null, launch) {
        value = launch.content?.let { resolver.resolve(it) } ?: Resolution.NotMedia
    }
    when (val shown = viewed) {
        null -> ViewerLoading(onClose)
        is Resolution.Found -> when (val content = remember(library, shown) { shown.file.contentIn(library) }) {
            ViewerContent.Loading -> ViewerLoading(onClose)
            ViewerContent.Gone -> MissingMedia(R.string.media_missing, onClose)
            is ViewerContent.Pages -> ViewerHost(content, null, dependencies, onShown = {}, onClose)
        }
        is Resolution.Failed -> MissingMedia(shown.message, onClose)
    }
}

private val Resolution.Failed.message: Int
    get() = when (this) {
        Resolution.Missing -> R.string.media_missing
        Resolution.NotMedia -> R.string.media_not_media
        is Resolution.Denied -> R.string.media_denied
        Resolution.Unavailable -> R.string.media_unavailable
    }
