// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.viewer

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.io.File
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.halogenos.apps.folio.core.library.ViewerContent
import org.halogenos.apps.folio.core.media.MediaFile
import org.halogenos.apps.folio.core.media.MediaKind
import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.core.viewer.PageStep
import org.halogenos.apps.folio.store.library.contentUri
import org.halogenos.apps.folio.store.library.version
import org.halogenos.apps.folio.store.reads.MediaRead
import org.halogenos.apps.folio.ui.AppIcon
import org.halogenos.apps.folio.ui.AppTheme
import org.halogenos.apps.folio.ui.actions.MediaCommand
import org.halogenos.apps.folio.ui.extensions.androidx.compose.ui.unit.toPixelSize
import org.halogenos.apps.folio.ui.extensions.org.halogenos.apps.folio.core.viewer.toOffset

private const val DISMISS_SHRINK = 0.15f
private const val CHROME_FADE_RATE = 4f
internal val controlsIdle = 10.seconds

private enum class PageContent(val hidesControlsWhenIdle: Boolean) {
    VIDEO(hidesControlsWhenIdle = true),
    MOTION(hidesControlsWhenIdle = true),
    PHOTO(hidesControlsWhenIdle = false),
}

private fun contentOf(file: MediaFile, playingMotion: Boolean): PageContent = when {
    file.kind == MediaKind.VIDEO -> PageContent.VIDEO
    playingMotion -> PageContent.MOTION
    else -> PageContent.PHOTO
}

@Composable
fun MediaViewer(
    pages: ViewerContent.Pages,
    services: ViewerServices,
    requests: ViewerRequests,
    snackbar: SnackbarHostState,
    snackbarHost: @Composable () -> Unit,
    opening: PhotoOpening? = null,
    actionsEnabled: Boolean = true,
) {
    AppTheme(dark = true) {
        val pager = rememberPagerState(pages.current) { pages.files.size }
        ViewerPages(pages, pager, services, requests, snackbar, snackbarHost, opening, actionsEnabled)
    }
}

@Composable
private fun ViewerPages(
    pages: ViewerContent.Pages,
    pager: PagerState,
    services: ViewerServices,
    requests: ViewerRequests,
    snackbar: SnackbarHostState,
    snackbarHost: @Composable () -> Unit,
    opening: PhotoOpening?,
    actionsEnabled: Boolean,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val close by rememberUpdatedState(requests.onClose)
    val dismiss = remember(scope) { ViewerDismiss(scope) { close() } }
    val settings by services.settings.collectAsStateWithLifecycle()
    val transforms = remember { mutableMapOf<Uri, PhotoTransform>() }
    val controls = remember { ViewerControls() }
    var menuOpen by remember { mutableStateOf(false) }
    var wallpaper by remember { mutableStateOf<MediaFile?>(null) }
    var hasMotion by remember { mutableStateOf(false) }
    var playingMotion by remember { mutableStateOf(false) }
    var viewportOrigin by remember(opening) { mutableStateOf(opening?.launch?.frame?.windowOrigin?.toOffset()) }
    var viewport by remember { mutableStateOf<PixelSize?>(null) }
    var largestBitmap by remember { mutableStateOf<PixelSize?>(null) }
    var bottomChrome by remember { mutableStateOf(0.dp) }
    val bounds = viewport?.let { measured -> largestBitmap?.let { StillBounds(measured, it) } }
    val files = pages.files
    val current = pages.shown
    fun stillsOf(file: MediaFile) = if (file.kind == MediaKind.IMAGE) services.photos else services.posters
    fun stepsFor(file: MediaFile) = FileSteps(requests.access, requests.onRequestAccess) {
        context.startActivity(openWith(context, file))
    }
    fun transformOf(file: MediaFile) = transforms.getOrPut(file.contentUri, ::PhotoTransform)
    fun move(step: PageStep) {
        val target = pager.currentPage + step.delta
        if (target in files.indices) scope.launch { pager.scrollToPage(target) }
    }
    fun tapsFor(transform: PhotoTransform) = PageTaps(
        edgeStep = { fromStart -> PageStep.atEdge(fromStart)?.takeIf { settings.edgeNavigation && transform.fitted } },
        onStep = ::move,
        onToggle = controls::toggle,
    )
    val fitted by remember(current.contentUri) { derivedStateOf { transformOf(current).fitted } }
    val openingDone by remember(opening) { derivedStateOf { opening?.finished != false } }
    val chrome = ChromeState(interactive = dismiss.resting && openingDone, onInteraction = controls::interact)
    val timedControls = contentOf(current, playingMotion).hidesControlsWhenIdle
    ViewerSystemBars(hidden = !controls.visible)
    BackHandler(onBack = dismiss::close)
    LaunchedEffect(current.version) {
        playingMotion = false
        menuOpen = false
        hasMotion = false
        hasMotion = services.motion.hasClip(current)
    }
    val motionClip by produceState<MediaRead<File>?>(null, playingMotion, current.version) {
        value = null
        if (playingMotion) value = services.motion.clipOf(current)
    }
    LaunchedEffect(timedControls, current.version) { if (timedControls) controls.visible = true }
    LaunchedEffect(timedControls, controls.visible, controls.interactions, controls.pressed, menuOpen) {
        if (timedControls && controls.visible && !controls.pressed && !menuOpen) {
            delay(controlsIdle)
            controls.visible = false
        }
    }
    val inReach = pages.inReach
    LifecycleStartEffect(inReach, bounds) {
        val warming = bounds?.let { measured -> scope.launch { inReach.forEach { stillsOf(it).load(it, measured) } } }
        onStopOrDispose { warming?.cancel() }
    }
    fun runCommand(command: ViewerCommand) {
        menuOpen = false
        when (command) {
            ViewerCommand.INFORMATION -> requests.onInformation(current)
            ViewerCommand.WALLPAPER -> wallpaper = current
            ViewerCommand.ZOOM_IN, ViewerCommand.ZOOM_OUT -> scope.launch { transformOf(current).toggle() }
            ViewerCommand.VIEW_MOTION -> playingMotion = true
            ViewerCommand.VIEW_STILL -> playingMotion = false
            ViewerCommand.OPEN_WITH -> context.startActivity(openWith(context, current))
        }
    }
    Box(
        Modifier.fillMaxSize()
            .reportsInteractions(controls)
            .onSizeChanged {
                dismiss.measure(it.height)
                viewport = it.toPixelSize()
            }
            .onGloballyPositioned { viewportOrigin = it.positionInWindow() }
            .drawBehind {
                val canvas = drawContext.canvas.nativeCanvas
                largestBitmap = PixelSize(canvas.maximumBitmapWidth, canvas.maximumBitmapHeight)
                drawRect(Color.Black, alpha = (opening?.progress ?: 1f) * (1f - dismiss.progress))
            },
    ) {
        HorizontalPager(
            state = pager,
            key = { files[it].contentUri },
            userScrollEnabled = dismiss.offset == 0f && fitted,
            modifier = Modifier.fillMaxSize()
                .swipeToDismiss(dismiss, enabled = !playingMotion && fitted && openingDone)
                .graphicsLayer {
                    translationY = dismiss.offset
                    scaleX = 1f - dismiss.progress * DISMISS_SHRINK
                    scaleY = scaleX
                    alpha = 1f - dismiss.progress
                },
        ) { page ->
            val file = files[page]
            key(file.version) {
                val active = page == pager.currentPage
                if (active) LaunchedEffect(file) { requests.onShown(file) }
                val transform = transformOf(file)
                when (contentOf(file, playingMotion = active && playingMotion)) {
                    PageContent.VIDEO -> VideoPage(
                        file = file,
                        positions = services.playbackPositions,
                        settings = services.settings,
                        transform = transform,
                        active = active,
                        taps = tapsFor(transform),
                        chrome = VideoChrome(controls.visible, chrome, bottomChrome, onToggle = controls::toggle),
                        steps = stepsFor(file),
                        onInteraction = controls::interact,
                    )
                    PageContent.MOTION -> MotionPage(
                        clip = motionClip,
                        name = file.name,
                        steps = stepsFor(file),
                        onShowStill = { playingMotion = false },
                        modifier = Modifier.pageTaps(tapsFor(transform)),
                    )
                    PageContent.PHOTO -> PhotoPage(
                        file = file,
                        stills = stillsOf(file),
                        bounds = bounds,
                        transform = transform,
                        active = active,
                        taps = tapsFor(transform),
                        steps = stepsFor(file),
                        opening = opening,
                        viewportOrigin = viewportOrigin,
                        onInteraction = controls::interact,
                    )
                }
            }
        }
        val fade = Modifier.graphicsLayer {
            alpha = (opening?.progress ?: 1f) * (1f - dismiss.progress * CHROME_FADE_RATE).coerceAtLeast(0f)
        }
        if (controls.visible) {
            ViewerTopBar(
                title = current.name,
                chrome = chrome,
                commands = commandsFor(current, fitted, hasMotion, playingMotion),
                menuOpen = menuOpen,
                onMenu = { menuOpen = it },
                onCommand = ::runCommand,
                onClose = dismiss::close,
                modifier = Modifier.align(Alignment.TopCenter).then(fade),
            )
        }
        Column(
            Modifier.align(Alignment.BottomCenter).onSizeChanged { bottomChrome = with(density) { it.height.toDp() } },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            snackbarHost()
            if (controls.visible) {
                ViewerBottomBar(buttonsFor(pages, actionsEnabled, requests, ::move), chrome, modifier = fade)
            } else {
                Spacer(Modifier.navigationBarsPadding())
            }
        }
    }
    wallpaper?.let { file ->
        WallpaperDialog(file, services.wallpapers, onDismiss = { wallpaper = null }) { result ->
            scope.launch { snackbar.showSnackbar(resources.getString(result.message)) }
        }
    }
}

private fun commandsFor(file: MediaFile, fitted: Boolean, hasMotion: Boolean, playingMotion: Boolean) = listOfNotNull(
    ViewerCommand.INFORMATION,
    ViewerCommand.WALLPAPER.takeIf { file.kind == MediaKind.IMAGE },
    if (fitted) ViewerCommand.ZOOM_IN else ViewerCommand.ZOOM_OUT,
    (if (playingMotion) ViewerCommand.VIEW_STILL else ViewerCommand.VIEW_MOTION).takeIf { hasMotion },
    ViewerCommand.OPEN_WITH,
)

private fun buttonsFor(
    pages: ViewerContent.Pages,
    actionsEnabled: Boolean,
    requests: ViewerRequests,
    move: (PageStep) -> Unit,
): List<ChromeButton> {
    fun stepButton(step: PageStep, icon: AppIcon, label: Int) =
        ChromeButton(icon, label, enabled = pages.after(step) != null) { move(step) }
    val previous = stepButton(PageStep.PREVIOUS, AppIcon.PREVIOUS, R.string.previous)
    val next = stepButton(PageStep.NEXT, AppIcon.NEXT, R.string.next)
    val edit = ChromeButton(AppIcon.EDIT, R.string.edit) { requests.onEdit(pages.shown) }
        .takeIf { pages.shown.kind == MediaKind.IMAGE }
    val commands = MediaCommand.availableFor(listOf(pages.shown)).map { command ->
        ChromeButton(
            command.icon,
            command.label,
            enabled = actionsEnabled || command.runsWhileBusy,
            selected = command.highlighted,
        ) { requests.onCommand(command) }
    }
    return listOfNotNull(previous, edit) + commands + next
}

private fun openWith(context: Context, file: MediaFile): Intent {
    val view = Intent(Intent.ACTION_VIEW).setDataAndType(file.contentUri, file.type?.value)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    return Intent.createChooser(view, context.getString(R.string.open_with))
}
