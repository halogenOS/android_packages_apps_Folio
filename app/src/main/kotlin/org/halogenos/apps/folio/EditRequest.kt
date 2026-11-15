// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Process
import android.provider.MediaStore
import androidx.activity.result.contract.ActivityResultContract
import org.halogenos.apps.folio.core.media.ContentUri
import org.halogenos.apps.folio.core.media.MediaFile
import org.halogenos.apps.folio.core.media.MediaKind
import org.halogenos.apps.folio.photoeditor.EditCaller
import org.halogenos.apps.folio.photoeditor.EditTarget
import org.halogenos.apps.folio.photoeditor.OpenFailure
import org.halogenos.apps.folio.photoeditor.save.SaveDestination
import org.halogenos.apps.folio.photoeditor.save.SavedPhoto
import org.halogenos.apps.folio.store.library.contentUri
import org.halogenos.apps.folio.store.library.of

internal object EditMedia : ActivityResultContract<MediaFile, Uri?>() {
    override fun createIntent(context: Context, input: MediaFile) =
        Intent(Intent.ACTION_EDIT, input.contentUri, context, input.kind.editor)

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? =
        intent?.data?.takeIf { resultCode == Activity.RESULT_OK }
}

private val MediaKind.editor: Class<out Activity>
    get() = when (this) {
        MediaKind.IMAGE -> EditorActivity::class.java
        MediaKind.VIDEO -> VideoEditorActivity::class.java
    }

internal sealed interface EditRequest {
    data class Ready(val target: EditTarget) : EditRequest

    data class Refused(val failure: OpenFailure) : EditRequest
}

internal fun Activity.readEditRequestCheckedByManifest(): EditRequest {
    val source = intent.data?.takeIf { intent.action == Intent.ACTION_EDIT }
        ?: return EditRequest.Refused(OpenFailure.NOT_AN_EDIT_REQUEST)
    val content = ContentUri.of(source) ?: return EditRequest.Refused(OpenFailure.SOURCE_NOT_CONTENT)
    val destination = intent.saveDestination() ?: return EditRequest.Refused(OpenFailure.INVALID_OUTPUT)
    return EditRequest.Ready(EditTarget(content, destination, editCaller()))
}

private fun Activity.editCaller(): EditCaller {
    val readsLocation = launchedFromPackage?.let { caller ->
        packageManager.checkPermission(Manifest.permission.ACCESS_MEDIA_LOCATION, caller)
    } == PackageManager.PERMISSION_GRANTED
    return when {
        launchedFromUid == Process.myUid() -> EditCaller.THIS_APP
        readsLocation -> EditCaller.OTHER_APP_WITH_LOCATION
        else -> EditCaller.OTHER_APP
    }
}

private fun Intent.saveDestination(): SaveDestination? =
    if (hasExtra(MediaStore.EXTRA_OUTPUT)) {
        getParcelableExtra(MediaStore.EXTRA_OUTPUT, Uri::class.java)
            ?.let(ContentUri::of)
            ?.let(SaveDestination::Requested)
    } else {
        SaveDestination.LibraryCopy
    }

internal fun SavedPhoto.toResult(): Intent = editResultOf(uri, type)
