// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.screen

import android.content.ContentValues
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.annotation.StringRes
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.performScrollToNode
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.halogenos.apps.folio.core.media.ContentUri
import org.halogenos.apps.folio.core.video.MediaDuration
import org.halogenos.apps.folio.engine.export.run.SavedMedia
import org.halogenos.apps.folio.fixtures.InspectionClips
import org.halogenos.apps.folio.store.documents.PreferencesBuildDocuments
import org.halogenos.apps.folio.store.library.of
import org.halogenos.apps.folio.videoeditor.session.OpenedVideo
import org.halogenos.apps.folio.videoeditor.session.VideoEditorServices
import org.halogenos.apps.folio.videoeditor.session.VideoEditorSession
import org.halogenos.apps.folio.videoeditor.state.EditorState
import org.halogenos.apps.folio.videoeditor.tools.ToolKey
import org.junit.rules.ExternalResource

internal typealias EditorRule = AndroidComposeTestRule<ActivityScenarioRule<ComponentActivity>, ComponentActivity>

internal class EditorFixtures(private val compose: EditorRule) : ExternalResource() {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val resolver = context.contentResolver
    private val run = UUID.randomUUID().toString().take(8)
    private val directory = File(context.cacheDir, "video-editor-$run")
    private val created = CopyOnWriteArrayList<Uri>()
    private val scope = MainScope()
    private val finished = CompletableDeferred<SavedMedia?>()

    private val documents = PreferencesBuildDocuments(
        context.getSharedPreferences("video-editor-$run", Context.MODE_PRIVATE),
        Build.FINGERPRINT,
    )

    val services: VideoEditorServices by lazy {
        runBlocking { context.deviceVideoEditorServices(documents, directory, scope) }
    }

    fun text(@StringRes id: Int, vararg arguments: Any): String = context.getString(id, *arguments)

    fun video(): ContentUri {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "editor-$run-${created.size}.mp4")
            put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/fixtures-$run/")
        }
        val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val uri = requireNotNull(resolver.insert(collection, values)).also(created::add)
        instrumentation.context.assets.open(InspectionClips.WITH_AUDIO).use { clip ->
            requireNotNull(resolver.openOutputStream(uri)).use(clip::copyTo)
        }
        return requireNotNull(ContentUri.of(uri))
    }

    fun open(content: ContentUri): VideoEditorSession {
        compose.setContent {
            VideoEditor(compose.activity, content, CompletableDeferred(services)) { finished.complete(it) }
        }
        compose.waitForIdle()
        val session = compose.runOnUiThread {
            ViewModelProvider(compose.activity)[content.text, VideoEditorSession::class.java]
        }
        scope.launch {
            session.state.filterIsInstance<EditorState.Saved>().collect { created += Uri.parse(it.media.uri) }
        }
        return session
    }

    fun openTab(tab: ToolKey): OpenedVideo {
        val session = open(video())
        session.reached<EditorState.Editing>()
        session.awaitOperablePreview()
        compose.runOnUiThread { session.choice.select(tab) }
        compose.waitForIdle()
        return session.openedVideo()
    }

    fun scrollThroughChoices(labels: List<String>) {
        val strip = compose.onNode(hasScrollToNodeAction() and hasAnyDescendant(radioChoice(labels.first())))
        labels.forEach { label -> strip.performScrollToNode(radioChoice(label)) }
    }

    fun finishedWith(): SavedMedia? = runBlocking { finished.await() }

    fun durationOf(media: SavedMedia): MediaDuration =
        MediaMetadataRetriever().use { retriever ->
            retriever.setDataSource(context, Uri.parse(media.uri))
            val millis = requireNotNull(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION))
            MediaDuration.ofMilliseconds(millis.toLong())
        }

    override fun after() {
        created.forEach { resolver.delete(it, null, null) }
        scope.cancel()
        directory.deleteRecursively()
    }
}

internal fun <T, R : Any> VideoEditorSession.firstBeforeClose(values: Flow<T>, match: (T) -> R?): R = runBlocking {
    combine(values, closed, ::Pair).mapNotNull { (value, ended) ->
        match(value) ?: if (ended) throw AssertionError("The editor closed while showing $value") else null
    }.first()
}

internal fun VideoEditorSession.openedVideo(): OpenedVideo = firstBeforeClose(opened) { it }

internal inline fun <reified T : EditorState> VideoEditorSession.reached(): T = firstBeforeClose(state) { it as? T }

internal fun VideoEditorSession.awaitState(expected: EditorState) =
    firstBeforeClose(state) { it.takeIf { it == expected } }

@OptIn(ExperimentalCoroutinesApi::class)
internal fun VideoEditorSession.awaitOperablePreview() = firstBeforeClose(
    playbacks.clocks.filterNotNull().flatMapLatest { it.source.state },
) { shown -> shown.takeIf { it.health.operable } }

internal fun radioChoice(label: String): SemanticsMatcher =
    hasText(label) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)
