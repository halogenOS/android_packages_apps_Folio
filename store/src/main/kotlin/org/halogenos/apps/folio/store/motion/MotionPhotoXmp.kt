// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.store.motion

import android.util.Xml
import java.io.ByteArrayInputStream
import org.halogenos.apps.folio.core.viewer.ContainerItem
import org.halogenos.apps.folio.core.viewer.ContainerItemKind
import org.halogenos.apps.folio.core.viewer.MotionPhotoLayout
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserException

private const val CAMERA = "http://ns.google.com/photos/1.0/camera/"
private const val CONTAINER = "http://ns.google.com/photos/1.0/container/"
private const val ITEM = "http://ns.google.com/photos/1.0/container/item/"
private const val LEGACY_OFFSET = "MicroVideoOffset"
private const val MOTION_SEMANTIC = "MotionPhoto"
private const val MOTION_MIME = "video/mp4"

internal fun readMotionPhotoLayout(xmp: ByteArray): MotionPhotoLayout? {
    val parser = Xml.newPullParser()
    parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
    parser.setInput(ByteArrayInputStream(xmp), null)
    var legacyOffset: Long? = null
    val items = mutableListOf<ContainerItem>()
    try {
        while (parser.next() != XmlPullParser.END_DOCUMENT) {
            if (parser.eventType == XmlPullParser.END_TAG && parser.depth == 1) break
            if (parser.eventType != XmlPullParser.START_TAG) continue
            legacyOffset = legacyOffset ?: parser.getAttributeValue(CAMERA, LEGACY_OFFSET)?.toLongOrNull()
            when {
                parser.isElement(CAMERA, LEGACY_OFFSET) ->
                    legacyOffset = legacyOffset ?: parser.nextText().trim().toLongOrNull()
                parser.isElement(CONTAINER, "Item") -> items += parser.containerItem()
            }
        }
    } catch (_: XmlPullParserException) {
        return null
    }
    return MotionPhotoLayout(legacyOffset, items).takeIf { legacyOffset != null || items.isNotEmpty() }
}

private fun XmlPullParser.isElement(namespace: String, name: String) = this.namespace == namespace && this.name == name

private fun XmlPullParser.containerItem(): ContainerItem {
    val motion = getAttributeValue(ITEM, "Semantic") == MOTION_SEMANTIC &&
        getAttributeValue(ITEM, "Mime") == MOTION_MIME
    return ContainerItem(
        kind = if (motion) ContainerItemKind.MOTION_CLIP else ContainerItemKind.OTHER,
        length = getAttributeValue(ITEM, "Length")?.toLongOrNull(),
        padding = getAttributeValue(ITEM, "Padding")?.toLongOrNull(),
    )
}
