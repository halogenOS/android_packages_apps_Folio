// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.ui.steps

import org.halogenos.apps.folio.core.library.AccessRequest
import org.halogenos.apps.folio.core.library.NextStep
import org.halogenos.apps.folio.ui.R

val AccessRequest.label: Int
    get() = when (this) {
        AccessRequest.ASK -> R.string.grant_access
        AccessRequest.OPEN_SETTINGS -> R.string.grant_settings
    }

val NextStep.label: Int
    get() = when (this) {
        is NextStep.Undo -> R.string.undo
        is NextStep.Retry -> R.string.retry
    }
