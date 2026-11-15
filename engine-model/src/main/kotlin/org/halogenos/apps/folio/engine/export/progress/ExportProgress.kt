// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.progress

import kotlin.time.Duration

sealed interface ExportTimeLeft {
    data object Warming : ExportTimeLeft

    data object Slow : ExportTimeLeft

    data class Seconds(val count: Long) : ExportTimeLeft {
        init {
            require(count > 0) { "Some seconds are left" }
        }
    }

    data class Minutes(val count: Long) : ExportTimeLeft {
        init {
            require(count > 0) { "Some minutes are left" }
        }
    }
}

data class ExportWork(val doneUnits: Long, val remaining: Duration?) {
    init {
        require(doneUnits >= 0) { "Done units cannot be negative: $doneUnits" }
        require(remaining == null || !remaining.isNegative()) { "The time left cannot be negative: $remaining" }
    }

    companion object {
        val NONE = ExportWork(doneUnits = 0, remaining = null)
    }
}

data class ExportProgress(
    val stage: ExportStage,
    val shown: Float,
    val timeLeft: ExportTimeLeft,
    val restarting: Boolean,
    val hot: Boolean,
    val work: ExportWork,
) {
    init {
        require(shown.isFinite() && shown in 0f..1f) { "The shown progress lies between none and all" }
    }

    val percent: Int get() = (shown * PERCENT).toInt()

    companion object {
        private const val PERCENT = 100

        val STARTING = ExportProgress(
            stage = ExportStage.PREPARING,
            shown = 0f,
            timeLeft = ExportTimeLeft.Warming,
            restarting = false,
            hot = false,
            work = ExportWork.NONE,
        )
    }
}
