// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.photoeditor

import android.graphics.Bitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.halogenos.apps.folio.core.media.AspectRatio
import org.halogenos.apps.folio.core.media.MediaFile
import org.halogenos.apps.folio.dsp.extensions.android.graphics.toArgbImage
import org.halogenos.apps.folio.dsp.image.estimateColor
import org.halogenos.apps.folio.edit.geometry.CropAspect
import org.halogenos.apps.folio.edit.history.EditHistory
import org.halogenos.apps.folio.edit.history.HistoryState
import org.halogenos.apps.folio.edit.markup.AnnotationId
import org.halogenos.apps.folio.edit.markup.MarkupAnnotation
import org.halogenos.apps.folio.edit.markup.MarkupAnnotations
import org.halogenos.apps.folio.edit.markup.MarkupDrawing
import org.halogenos.apps.folio.edit.photo.PhotoRecipe
import org.halogenos.apps.folio.logging.warn
import org.halogenos.apps.folio.photoeditor.draft.DraftKeeper
import org.halogenos.apps.folio.photoeditor.save.PhotoSaver
import org.halogenos.apps.folio.photoeditor.save.SaveDestination
import org.halogenos.apps.folio.photoeditor.save.SaveResult
import org.halogenos.apps.folio.photoeditor.save.SaveState
import org.halogenos.apps.folio.photoeditor.save.SavedPhoto
import org.halogenos.apps.folio.store.drafts.AdjustmentClipboard
import org.halogenos.apps.folio.store.drafts.ClipboardState
import org.halogenos.apps.folio.store.photos.DecodedPhoto
import org.halogenos.apps.folio.ui.edit.MarkupAction
import org.halogenos.apps.folio.ui.edit.MarkupPen

class PhotoEdit internal constructor(
    val file: MediaFile,
    private val decoded: DecodedPhoto,
    private val target: EditTarget,
    restored: HistoryState<PhotoRecipe>,
    private val drafts: DraftKeeper,
    private val clipboard: AdjustmentClipboard,
    private val saver: PhotoSaver,
    private val scope: CoroutineScope,
    private val onFinished: (SavedPhoto?) -> Unit,
) {
    private val edits = EditHistory(restored)
    private val mutableSaveState = MutableStateFlow<SaveState>(SaveState.Idle)
    private val mutablePen = MutableStateFlow(MarkupPen())
    private val mutableSelected = MutableStateFlow<AnnotationId?>(null)
    private val mutableSection = MutableStateFlow(EditorSection.ADJUST)
    private val mutableTextPlacement = MutableStateFlow<TextPlacement?>(null)
    private val keepingDraft = scope.launch(start = CoroutineStart.UNDISPATCHED) { drafts.keep(edits.steps) }

    val photo: Bitmap get() = decoded.bitmap
    val previews = PreviewCopies(decoded.bitmap)
    val destination: SaveDestination get() = target.destination
    val history: StateFlow<HistoryState<PhotoRecipe>> = edits.state
    val saveState: StateFlow<SaveState> = mutableSaveState.asStateFlow()
    val clipboardState: StateFlow<ClipboardState> = clipboard.state
    val pen: StateFlow<MarkupPen> = mutablePen.asStateFlow()
    val selectedAnnotation: StateFlow<AnnotationId?> = mutableSelected.asStateFlow()
    val section: StateFlow<EditorSection> = mutableSection.asStateFlow()
    val textPlacement: StateFlow<TextPlacement?> = mutableTextPlacement.asStateFlow()

    val notices: StateFlow<List<EditNotice>> = combine(clipboard.state, drafts.state) { copied, kept ->
        listOfNotNull(copied.notice, kept.notice)
    }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    val canSave: StateFlow<Boolean> = combine(history, saveState) { state, saving ->
        saving != SaveState.Saving && (state.current.changed || destination is SaveDestination.Requested)
    }.stateIn(scope, SharingStarted.Eagerly, initialValue = false)

    internal val markup: MarkupAnnotations get() = edits.current.markup

    fun hasChanges(): Boolean = edits.state.value.committed.changed

    fun update(change: (PhotoRecipe) -> PhotoRecipe) = edits.change(change(edits.current))

    fun beginGesture(): EditHistory<PhotoRecipe>.Gesture = edits.beginGesture()

    fun commitGestures() = edits.commitGestures()

    fun undo(): Boolean {
        edits.commitGestures()
        return edits.undo()
    }

    fun redo(): Boolean {
        edits.commitGestures()
        return edits.redo()
    }

    fun selectSection(section: EditorSection) {
        edits.commitGestures()
        mutableSection.value = section
    }

    fun chooseAspect(aspect: CropAspect) = update { recipe ->
        val original = AspectRatio.of(recipe.geometry.rotation.turn(decoded.fileSize))
        recipe.copy(geometry = recipe.geometry.withAspect(aspect, original))
    }

    fun changePen(change: (MarkupPen) -> MarkupPen) = mutablePen.update(change)

    fun chooseAction(action: MarkupAction) {
        edits.commitGestures()
        mutablePen.update { it.copy(action = action) }
        mutableSelected.value = null
    }

    internal fun select(annotation: AnnotationId?) {
        mutableSelected.value = annotation
    }

    internal fun replaceAnnotation(id: AnnotationId, change: (MarkupDrawing) -> MarkupDrawing) = update { recipe ->
        val annotations = recipe.markup.annotations.map { annotation ->
            if (annotation.id == id) MarkupAnnotation(id, change(annotation.drawing)) else annotation
        }
        recipe.copy(markup = recipe.markup.withAnnotations(annotations))
    }

    fun deleteSelected() {
        val selected = mutableSelected.value ?: return
        update { it.copy(markup = it.markup.remove(selected)) }
        select(null)
    }

    internal fun placeText(placement: TextPlacement) {
        mutableTextPlacement.value = placement
    }

    fun addText(placement: TextPlacement, text: String) {
        mutableTextPlacement.value = null
        val drawing = pen.value.drawing(placement.shape, listOf(placement.anchor), text)
        update { it.copy(markup = it.markup.add(drawing)) }
    }

    fun dismissText() {
        mutableTextPlacement.value = null
    }

    fun reset() = edits.change(PhotoRecipe())

    fun copyAdjustments() {
        val adjustments = edits.current.withoutGeometry()
        scope.launch { clipboard.copy(adjustments) }
    }

    fun pasteAdjustments() {
        clipboard.state.value.pastable?.let { copied -> update { it.withAdjustmentsOf(copied) } }
    }

    fun autoAdjust() {
        scope.launch {
            val estimate = withContext(Dispatchers.Default) { photo.toArgbImage().estimateColor() } ?: return@launch
            update { it.copy(color = it.color.withEstimate(estimate)) }
        }
    }

    fun save() {
        edits.commitGestures()
        val recipe = edits.current
        mutableSaveState.value = SaveState.Saving
        scope.launch {
            when (val result = saver.save(file, recipe, target.destination, target.caller.location)) {
                is SaveResult.Saved -> finish(result.photo)
                is SaveResult.Failed -> {
                    this@PhotoEdit.warn("The edited photo was not saved: ${result.failure}", result.cause)
                    mutableSaveState.value = SaveState.Failed(result.failure, result.cause)
                }
            }
        }
    }

    fun close() {
        scope.launch { finish(saved = null) }
    }

    fun trimMemory() = previews.trim()

    private suspend fun finish(saved: SavedPhoto?) {
        keepingDraft.cancelAndJoin()
        drafts.discard()
        onFinished(saved)
    }
}
