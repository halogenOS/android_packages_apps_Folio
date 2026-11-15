// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.core.library

enum class MediaAccess(val showsLibrary: Boolean) {
    FULL(showsLibrary = true),
    PARTIAL(showsLibrary = true),
    NONE(showsLibrary = false),
    ;

    companion object {
        fun of(images: Boolean, videos: Boolean, userSelected: Boolean): MediaAccess = when {
            !(images && videos) && userSelected -> PARTIAL
            images || videos -> FULL
            else -> NONE
        }
    }
}

enum class AccessRequest {
    ASK,
    OPEN_SETTINGS,
}

data class MediaPermissions(
    val images: Boolean,
    val videos: Boolean,
    val userSelected: Boolean,
    val requestedBefore: Boolean,
    val refusedWithoutPrompt: Boolean,
) {
    val access: MediaAccess get() = MediaAccess.of(images, videos, userSelected)

    val request: AccessRequest
        get() = if (allMedia || (access != MediaAccess.PARTIAL && requestedBefore && refusedWithoutPrompt)) {
            AccessRequest.OPEN_SETTINGS
        } else {
            AccessRequest.ASK
        }

    private val allMedia: Boolean get() = images && videos
}
