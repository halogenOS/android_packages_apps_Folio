// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.run

import org.halogenos.apps.folio.core.failure.FailureClass
import org.halogenos.apps.folio.engine.export.plan.ExportFailureReason

enum class ExportStop(val discardsResult: Boolean) {
    REQUESTED(discardsResult = false) {
        override fun outcomeOf(cause: Exception) = ExportOutcome.Stopped(this)
    },
    DISCARDED(discardsResult = true) {
        override fun outcomeOf(cause: Exception) = ExportOutcome.Stopped(this)
    },
    TIME_LIMIT(discardsResult = false) {
        override fun outcomeOf(cause: Exception) =
            ExportOutcome.Failed(ExportFailureReason.Classified(FailureClass.TIME_LIMIT), cause)
    },
    ;

    abstract fun outcomeOf(cause: Exception): ExportOutcome
}
