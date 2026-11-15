// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.plan

import kotlin.coroutines.cancellation.CancellationException
import org.halogenos.apps.folio.core.bytes.ByteSize
import org.halogenos.apps.folio.core.failure.ClassifiedFailure
import org.halogenos.apps.folio.core.failure.FailureClass

sealed interface ExportFailureReason {
    val retryable: Boolean

    data class Classified(val failureClass: FailureClass) : ExportFailureReason {
        override val retryable: Boolean get() = failureClass.retryable
    }

    data class StorageShortage(val required: ByteSize) : ExportFailureReason {
        override val retryable: Boolean get() = true
    }

    data object Defect : ExportFailureReason {
        override val retryable: Boolean get() = false
    }
}

class ExportFailure(val reason: ExportFailureReason, cause: Throwable? = null) :
    Exception("The export failed: $reason", cause) {
    constructor(failureClass: FailureClass, cause: Throwable? = null) :
        this(ExportFailureReason.Classified(failureClass), cause)
}

val Throwable.exportFailureReason: ExportFailureReason
    get() = when (this) {
        is ExportFailure -> reason
        is ClassifiedFailure -> ExportFailureReason.Classified(failureClass)
        is CancellationException -> ExportFailureReason.Classified(FailureClass.INTERRUPTED)
        else -> ExportFailureReason.Defect
    }
