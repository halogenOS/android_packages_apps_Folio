// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.library.screen

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.halogenos.apps.folio.core.library.ActionOutcome
import org.halogenos.apps.folio.core.library.ActionRequest
import org.halogenos.apps.folio.core.library.LibraryCollection
import org.halogenos.apps.folio.core.library.LibraryView
import org.halogenos.apps.folio.core.library.MediaAccess
import org.halogenos.apps.folio.core.library.MediaAction
import org.halogenos.apps.folio.core.library.MediaFilter
import org.halogenos.apps.folio.core.library.MediaPermissions
import org.halogenos.apps.folio.core.library.PickerRequest
import org.halogenos.apps.folio.core.media.MediaItem
import org.halogenos.apps.folio.library.R
import org.halogenos.apps.folio.library.grid.GridSelection
import org.halogenos.apps.folio.library.grid.MediaGrid
import org.halogenos.apps.folio.library.grid.rememberSystemZone
import org.halogenos.apps.folio.library.settings.SettingsScreen
import org.halogenos.apps.folio.ui.steps.label

class LibraryRequests(
    val onRequestAccess: () -> Unit,
    val onOpen: (MediaItem, LibraryView) -> Unit,
    val onPick: (List<MediaItem>) -> Unit,
)

@Composable
fun LibraryScreen(
    services: LibraryServices,
    permissions: MediaPermissions,
    picker: PickerRequest?,
    requests: LibraryRequests,
    actionRequests: ActionRequests,
    snackbarHost: @Composable () -> Unit,
) {
    val state = rememberSaveable(saver = LibraryScreenState.Saver) { LibraryScreenState() }
    val choice = remember(picker) { ChoiceMode.of(picker) }
    LaunchedEffect(services.actions, state) {
        services.actions.notices.collect { notice ->
            if (notice.outcome == ActionOutcome.COMPLETED) state.endSelection() else state.deselect(notice.changed)
        }
    }
    BackHandler(state.canGoBack, state::goBack)
    Surface(Modifier.fillMaxSize()) {
        when {
            state.route is LibraryRoute.Settings -> Box(Modifier.safeDrawingPadding()) {
                SettingsScreen(
                    services.settings,
                    permissions.request,
                    requests.onRequestAccess,
                    services.licenseTexts,
                    onBack = state::goBack,
                )
            }
            !permissions.access.showsLibrary -> Box(Modifier.safeDrawingPadding()) {
                val context = LocalContext.current
                val title = remember(context) { context.applicationInfo.loadLabel(context.packageManager).toString() }
                AccessScreen(title, permissions.request, requests.onRequestAccess, state::openSettings)
            }
            else -> LibraryContent(services, permissions, choice, requests, state, actionRequests, snackbarHost)
        }
    }
}

@Composable
private fun LibraryContent(
    services: LibraryServices,
    permissions: MediaPermissions,
    choice: ChoiceMode,
    requests: LibraryRequests,
    state: LibraryScreenState,
    actionRequests: ActionRequests,
    snackbarHost: @Composable () -> Unit,
) {
    val appearance by services.settings.appearance.collectAsStateWithLifecycle()
    val progress by services.actions.progress.collectAsStateWithLifecycle()
    val busy = progress != null
    val zone by rememberSystemZone()
    val presenter = remember(services) { LibraryPresenter(services.library, services.presentation) }
    val contentFlow = remember(presenter, state, choice) {
        presenter.content(
            snapshotFlow { LibraryQuery(state.page, state.filter, choice.accepted, zone) },
        )
    }
    val content by contentFlow.collectAsStateWithLifecycle(LibraryContent.INITIAL)
    val chosen = remember(state.selection, content.media) { state.selection.keys.mapNotNull(content.media::get) }
    Scaffold(
        topBar = {
            Column(Modifier.statusBarsPadding()) {
                LibraryToolbar(
                    title = libraryTitle(state, choice),
                    selectedCount = chosen.size,
                    state = state,
                    density = appearance.density,
                    onDensity = { services.settings.update(appearance.copy(density = it)) },
                    onSelectAll = { state.select(content.visible.mapTo(linkedSetOf(), MediaItem::key)) },
                )
                (state.page as? LibraryPage.Search)?.let { SearchField(it.text, state::search) }
                if (permissions.access == MediaAccess.PARTIAL) {
                    Notice(stringResource(R.string.partial_access), R.string.manage_access, requests.onRequestAccess)
                }
                when (content.notice) {
                    StatusNotice.ACCESS_DENIED -> Notice(
                        stringResource(R.string.error_access),
                        permissions.request.label,
                        requests.onRequestAccess,
                    )
                    StatusNotice.RETRYING -> LinearProgressIndicator(Modifier.fillMaxWidth())
                    null -> Unit
                }
                if (state.page.collection == LibraryCollection.Trash && content.visible.isNotEmpty()) {
                    TextButton(
                        onClick = {
                            actionRequests.ask(ActionRequest(MediaAction.DELETE, content.visible.map(MediaItem::key)))
                        },
                        modifier = Modifier.padding(horizontal = 16.dp),
                        enabled = !busy,
                    ) {
                        Text(stringResource(R.string.empty_trash))
                    }
                }
            }
        },
        bottomBar = { choice.BottomBar(state, ChoiceBar(chosen, busy, actionRequests::perform, requests.onPick)) },
        snackbarHost = snackbarHost,
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            val holder = rememberSaveableStateHolder()
            when (val body = content.body) {
                LibraryBody.Loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                LibraryBody.AccessDenied -> EmptyState(
                    R.string.error_access,
                    EmptyAction(permissions.request.label, requests.onRequestAccess),
                )
                is LibraryBody.Collections -> CollectionsScreen(body, services.thumbnails, state::open)
                is LibraryBody.Empty -> {
                    val showAll = EmptyAction(R.string.show_all) { state.filterBy(MediaFilter.ALL) }
                    EmptyState(body.reason.title, showAll.takeIf { body.reason.resetsFilter })
                }
                is LibraryBody.Grid -> holder.SaveableStateProvider(
                    "${state.page.destination}:${state.page.collection}:${state.filter}",
                ) {
                    MediaGrid(
                        days = body.days,
                        density = appearance.density,
                        thumbnails = services.thumbnails,
                        selection = GridSelection(
                            state.selection.keys,
                            state.selection is Selection.Active,
                            dragEnabled = choice.dragEnabled,
                        ),
                        fastScroll = state.page == LibraryPage.Timeline,
                        onOpen = { choice.open(it, state.page.view(state.filter, choice.accepted), state, requests) },
                        onToggle = { choice.toggle(it, state, requests) },
                        onSelectionStart = state::startSelection,
                        onSelectRange = state::select,
                    )
                }
            }
        }
    }
}

@Composable
private fun libraryTitle(state: LibraryScreenState, choice: ChoiceMode): String =
    when (val collection = state.page.collection) {
        LibraryCollection.Everything -> stringResource(choice.title(state.page))
        LibraryCollection.Favorites -> stringResource(R.string.favorites)
        LibraryCollection.Trash -> stringResource(R.string.trash)
        is LibraryCollection.InAlbum -> collection.album.name
    }
