// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.editortest.client

import android.app.Activity
import android.content.ClipData
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import org.halogenos.apps.folio.editortest.EDITOR_ACTIVITY
import org.halogenos.apps.folio.editortest.EDITOR_PACKAGE
import org.halogenos.apps.folio.editortest.EditReceipt
import org.halogenos.apps.folio.editortest.EditRequestMode
import org.halogenos.apps.folio.editortest.MODE_EXTRA
import org.halogenos.apps.folio.editortest.RECEIPT_ACTION
import org.halogenos.apps.folio.editortest.RECEIPT_EXTRA
import org.halogenos.apps.folio.editortest.RELEASE_FILE
import org.halogenos.apps.folio.editortest.ReceivedPhoto

private const val EDIT_REQUEST = 1
private const val SOURCE_HASH = "source-hash"

class RequestActivity : Activity() {
    private lateinit var mode: EditRequestMode
    private lateinit var sourceHash: String

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        mode = EditRequestMode.valueOf(requireNotNull(intent.getStringExtra(MODE_EXTRA)))
        sourceHash = savedInstanceState?.getString(SOURCE_HASH) ?: startRequest()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(SOURCE_HASH, sourceHash)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val receipt = EditReceipt(
            result = resultCode,
            sourceUnchanged = fixtureFile(mode.source.fileName).sha256() == sourceHash,
            photo = data?.data?.let { received(it, data.type) },
        )
        sendBroadcast(Intent(RECEIPT_ACTION).setPackage(EDITOR_PACKAGE).putExtra(RECEIPT_EXTRA, receipt.encode()))
    }

    private fun startRequest(): String {
        val stale = listOfNotNull(RELEASE_FILE, mode.output?.fileName)
        stale.forEach { fixtureFile(it).delete() }
        val source = fixtureFile(mode.source.fileName).also(mode.source::writeTo)
        val sourceUri = fixtureUri(mode.source.fileName)
        val request = Intent(Intent.ACTION_EDIT)
            .setDataAndType(sourceUri, mode.source.type)
            .setClassName(EDITOR_PACKAGE, EDITOR_ACTIVITY)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        val grants = ClipData.newRawUri(null, sourceUri)
        mode.output?.let { output ->
            val outputUri = fixtureUri(output.fileName)
            request.putExtra(MediaStore.EXTRA_OUTPUT, outputUri).addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            grants.addItem(ClipData.Item(outputUri))
        }
        request.clipData = grants
        startActivityForResult(request, EDIT_REQUEST)
        return source.sha256()
    }

    private fun received(uri: Uri, resultType: String?): ReceivedPhoto {
        val options = BitmapFactory.Options()
        val photo = contentResolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, options) }
        return ReceivedPhoto(
            uri = uri.toString(),
            type = contentResolver.getType(uri),
            resultType = resultType,
            decodedType = options.outMimeType,
            width = requireNotNull(photo).width,
            height = photo.height,
            cornerAlpha = Color.alpha(photo.getPixel(0, 0)),
        )
    }
}
