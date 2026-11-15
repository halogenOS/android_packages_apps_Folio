// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.core.media

import java.time.Instant

data class CaptureDates(val taken: Instant?, val added: Instant?, val modified: Instant?) {
    val captureTime: Instant? get() = taken ?: added ?: modified
}
