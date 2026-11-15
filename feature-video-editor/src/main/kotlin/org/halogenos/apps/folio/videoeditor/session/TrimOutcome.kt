// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.session

import org.halogenos.apps.folio.edit.video.TrimBlocker

internal sealed interface TrimOutcome {
    data object Trimmed : TrimOutcome

    data object Unchanged : TrimOutcome

    data class Blocked(val blocker: TrimBlocker) : TrimOutcome

    data object NotEditing : TrimOutcome
}
