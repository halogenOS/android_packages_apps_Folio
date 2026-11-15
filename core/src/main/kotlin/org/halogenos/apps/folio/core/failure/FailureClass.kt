// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.core.failure

enum class FailureClass(val retryable: Boolean) {
    STORAGE(retryable = true),
    ENCODER(retryable = true),
    SOURCE_CHANGED(retryable = false),
    UNSUPPORTED_CONTENT(retryable = false),
    ADDED_AUDIO(retryable = false),
    INTERRUPTED(retryable = true),
    TIME_LIMIT(retryable = true),
    GRAPHICS(retryable = false),
}

interface ClassifiedFailure {
    val failureClass: FailureClass
}
