// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.audio.analysis

import org.halogenos.apps.folio.logging.warn

internal inline fun <reified R : Any, T> R.foundValue(stored: StoredAnalysis<T>): T? = when (stored) {
    is StoredAnalysis.Found -> stored.value
    StoredAnalysis.Missing -> null
    is StoredAnalysis.Unreadable -> null.also { warn("A stored analysis was dropped and runs again", stored.failure) }
}
