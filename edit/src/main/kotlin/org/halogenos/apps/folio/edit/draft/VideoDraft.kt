// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.draft

import kotlinx.serialization.Required
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import org.halogenos.apps.folio.core.video.SourceInterval
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.document.ModuleId
import org.halogenos.apps.folio.edit.document.VideoDocument
import org.halogenos.apps.folio.edit.output.OutputPreset
import org.halogenos.apps.folio.edit.video.CutsMismatch
import org.halogenos.apps.folio.edit.video.SourceIntervalSerializer

@Serializable
enum class EditorView {
    @SerialName("edit")
    EDIT,

    @SerialName("review")
    REVIEW,
}

@Serializable
data class VideoDraftUi(
    @Required val view: EditorView = EditorView.EDIT,
    @Required val selection: @Serializable(with = SourceIntervalSerializer::class) SourceInterval? = null,
)

data class VideoDraft(
    val document: VideoDocument,
    val undo: List<VideoDocument> = emptyList(),
    val redo: List<VideoDocument> = emptyList(),
    val sourcePosition: SourceTime = SourceTime.START,
    val output: OutputPreset = OutputPreset.Original,
    val ui: VideoDraftUi = VideoDraftUi(),
)

sealed interface DraftPart {
    data object Output : DraftPart

    data object Position : DraftPart

    data object Workspace : DraftPart

    data object Selection : DraftPart

    data object UndoHistory : DraftPart

    data object RedoHistory : DraftPart

    data class UndoEntry(val index: Int) : DraftPart

    data class RedoEntry(val index: Int) : DraftPart

    data class Module(val id: ModuleId) : DraftPart

    data object UnreadableModule : DraftPart
}

sealed interface DecodeFailure {
    data class Syntax(val cause: SerializationException) : DecodeFailure

    data class Invariant(val cause: IllegalArgumentException) : DecodeFailure
}

inline fun <T> decodeOrElse(decode: () -> T, failed: (DecodeFailure) -> T): T =
    try {
        decode()
    } catch (syntax: SerializationException) {
        failed(DecodeFailure.Syntax(syntax))
    } catch (invariant: IllegalArgumentException) {
        failed(DecodeFailure.Invariant(invariant))
    }

sealed interface DropReason {
    data object Missing : DropReason

    data class Unreadable(val failure: DecodeFailure) : DropReason

    data object UnknownModule : DropReason

    data object ScopeNotOffered : DropReason

    data object NotAPart : DropReason

    data object Repeated : DropReason

    data object OutsideSource : DropReason

    data class CutsDoNotFit(val mismatch: CutsMismatch) : DropReason
}

data class DroppedPart(val part: DraftPart, val reason: DropReason)

sealed interface DraftRejection {
    data class UnknownVersion(val version: Int) : DraftRejection

    data object OtherSource : DraftRejection

    data class CutsDoNotFit(val mismatch: CutsMismatch) : DraftRejection

    data class Malformed(val failure: DecodeFailure) : DraftRejection
}

sealed interface DraftRead {
    data class Restored(val draft: VideoDraft, val dropped: List<DroppedPart> = emptyList()) : DraftRead

    data class Rejected(val rejection: DraftRejection) : DraftRead
}
