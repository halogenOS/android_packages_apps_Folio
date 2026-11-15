// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio

import android.app.Activity
import android.app.ActivityManager
import android.app.Application
import android.app.WallpaperManager
import android.content.Context
import android.os.PowerManager
import android.os.storage.StorageManager
import android.util.AtomicFile
import java.io.File
import java.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.halogenos.apps.folio.core.bytes.mebibytes
import org.halogenos.apps.folio.core.library.MediaLibrary
import org.halogenos.apps.folio.core.library.MediaPermissions
import org.halogenos.apps.folio.core.library.ViewerContent
import org.halogenos.apps.folio.engine.export.power.PartialExportWakeLock
import org.halogenos.apps.folio.engine.export.registry.ExportRegistry
import org.halogenos.apps.folio.engine.export.registry.FileActiveExportMarkers
import org.halogenos.apps.folio.engine.export.registry.logDefects
import org.halogenos.apps.folio.engine.export.staged.ResultSweeper
import org.halogenos.apps.folio.engine.export.staged.RetainedRender
import org.halogenos.apps.folio.engine.export.staged.exportResultsDirectory
import org.halogenos.apps.folio.logging.warn
import org.halogenos.apps.folio.photoeditor.PhotoEditorServices
import org.halogenos.apps.folio.photoeditor.save.PhotoSaver
import org.halogenos.apps.folio.store.descriptions.DescriptionStore
import org.halogenos.apps.folio.store.details.PhotoDetailsReader
import org.halogenos.apps.folio.store.drafts.AdjustmentClipboardStore
import org.halogenos.apps.folio.store.drafts.PhotoDraftStore
import org.halogenos.apps.folio.store.library.MediaResolver
import org.halogenos.apps.folio.store.library.MediaStoreSource
import org.halogenos.apps.folio.store.memory.BitmapCache
import org.halogenos.apps.folio.store.memory.MemoryBudget
import org.halogenos.apps.folio.store.motion.MotionClips
import org.halogenos.apps.folio.store.photos.PhotoCache
import org.halogenos.apps.folio.store.photos.PhotoDecoder
import org.halogenos.apps.folio.store.photos.PhotoVersion
import org.halogenos.apps.folio.store.positions.PlaybackPositions
import org.halogenos.apps.folio.store.publish.MediaStorePublisher
import org.halogenos.apps.folio.store.publish.PublishJournal
import org.halogenos.apps.folio.store.settings.SettingsStore
import org.halogenos.apps.folio.store.thumbnails.ContentThumbnails
import org.halogenos.apps.folio.store.thumbnails.ThumbnailCache
import org.halogenos.apps.folio.store.thumbnails.ThumbnailVersion
import org.halogenos.apps.folio.store.wallpapers.Wallpapers
import org.halogenos.apps.folio.videoeditor.session.VideoEditorServices

private const val BITMAP_CACHES = 2
private const val EDITED_PHOTOS = 1
private const val LICENSE_ASSETS = "licenses"
private const val PLAYBACK_POSITIONS_DATABASE = "playback-positions.db"
private const val EXPORT_MARKERS = "video-export/active"

private val Context.memoryClass: MemoryBudget
    get() = MemoryBudget(Math.toIntExact(getSystemService(ActivityManager::class.java).memoryClass.mebibytes.bytes))

class AppServices(private val application: Application) {
    private val started = Clock.systemUTC().instant()
    internal val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val source = MediaStoreSource(application.contentResolver)
    private val mutablePermissions = MutableStateFlow<MediaPermissions?>(null)
    val permissions: StateFlow<MediaPermissions?> = mutablePermissions.asStateFlow()
    val library = MediaLibrary(source, permissions.filterNotNull().map { it.access }, scope)
    val resolver = MediaResolver(application.contentResolver, source)
    private val bitmapShare = application.memoryClass.splitEvenly(BITMAP_CACHES + EDITED_PHOTOS)
    private val thumbnailBitmaps = BitmapCache<ThumbnailVersion>(bitmapShare)
    private val photoBitmaps = BitmapCache<PhotoVersion>(bitmapShare)
    val photoBudget = bitmapShare.splitEvenly(ViewerContent.Pages.mostInReach)
    val bitmapCaches = listOf(thumbnailBitmaps, photoBitmaps)
    val thumbnails = ThumbnailCache(ContentThumbnails(application.contentResolver), thumbnailBitmaps, scope)
    val settings = SettingsStore(application.getSharedPreferences("settings", Context.MODE_PRIVATE))
    val descriptions = DescriptionStore(application)
    val playbackPositions = PlaybackPositions(application, PLAYBACK_POSITIONS_DATABASE)
    val photoDetails = PhotoDetailsReader(application)
    private val photoDecoder = PhotoDecoder(application.contentResolver)
    val photos = PhotoCache(photoDecoder, photoBitmaps, scope)
    val wallpapers = Wallpapers(application.getSystemService(WallpaperManager::class.java), photoDecoder, photoBudget)
    private val motionFolder = File(application.cacheDir, "motion")
    private val storage = application.getSystemService(StorageManager::class.java)
    val motionClips = MotionClips(
        open = { uri -> application.contentResolver.openFileDescriptor(uri, "r") },
        folder = motionFolder,
        cacheQuotaBytes = { storage.getCacheQuotaBytes(storage.getUuidForPath(motionFolder)) },
    )
    internal val publisher = MediaStorePublisher(
        application.contentResolver,
        PublishJournal(application),
        Clock.systemUTC(),
        scope,
    )
    val exports = ExportRegistry(
        FileActiveExportMarkers(File(application.filesDir, EXPORT_MARKERS)),
        scope,
        Clock.systemUTC(),
    )
    private val exportResults = application.exportResultsDirectory
    internal val retainedResult = RetainedRender(exportResults, Dispatchers.IO)
    internal val exportSaving = ExportSaving(application)
    val exportWakeLock = PartialExportWakeLock(application.getSystemService(PowerManager::class.java))
    val exportLinks = ExportDeepLinks(application)
    private val exportNotifications = ExportNotifications(application, exportLinks)
    private val drafts = PhotoDraftStore(File(application.filesDir, "editor-drafts"))
    internal val clipboard = AdjustmentClipboardStore(AtomicFile(File(application.filesDir, "editor-adjustments.json")))
    val photoEditor = PhotoEditorServices(
        resolver = resolver,
        decoder = photoDecoder,
        budget = bitmapShare,
        drafts = drafts,
        clipboard = clipboard,
        saver = PhotoSaver(application.contentResolver, publisher, application.cacheDir),
    )
    val videoEditor: Deferred<VideoEditorServices> = scope.async { composeVideoEditor(application) }

    init {
        exportNotifications.createChannel()
        scope.launch { exports.finished.collect { exportNotifications.show(it.outcome.noticeFor(it.identity)) } }
        scope.launch { exports.logDefects() }
        scope.launch { exportSaving.costRecorder.recordCostsOf(exports) }
        scope.launch { drafts.deleteDraftsOfLostPhotos(resolver) }
        scope.launch { videoEditor.await().drafts.deleteDraftsOfLostVideos(resolver) }
        scope.launch { playbackPositions.forgetVideosLeaving(source.changes(), resolver) }
        scope.launch(Dispatchers.IO) {
            val stayed = ResultSweeper(exportResults).deleteEntriesOlderThan(started)
            if (stayed.isNotEmpty()) this@AppServices.warn("Results of earlier exports stay in the cache: $stayed")
        }
    }

    suspend fun licenseTexts(): List<String> = withContext(Dispatchers.IO) {
        val assets = application.assets
        assets.list(LICENSE_ASSETS).orEmpty().sorted().map { name ->
            assets.open("$LICENSE_ASSETS/$name").bufferedReader().use { it.readText() }
        }
    }

    fun refreshPermissions(activity: Activity): MediaPermissions =
        activity.readMediaPermissions(settings).also { mutablePermissions.value = it }
}

internal val Context.appServices: AppServices get() = (applicationContext as FolioApplication).services

class FolioApplication : Application() {
    lateinit var services: AppServices
        private set

    override fun onCreate() {
        super.onCreate()
        services = AppServices(this)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        services.bitmapCaches.forEach { it.trimMemory(level) }
    }
}
