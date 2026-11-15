// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.progress

import org.halogenos.apps.folio.media.StageProgress

class ExportStageSpan(private val meter: ExportMeter, private val stage: ExportStage, val total: Long) :
    StageProgress {
    private var done = 0L

    init {
        require(total >= 0) { "A span counts zero units or more" }
    }

    override fun reach(done: Long) {
        val target = done.coerceIn(this.done, total)
        meter.advance(stage, target - this.done)
        this.done = target
    }

    fun advance(units: Long = 1) = reach(Math.addExact(done, units))

    fun finish() = reach(total)

    fun recount() = meter.recount(stage, done)

    fun skipRemaining() {
        meter.recount(stage, total - done)
        done = total
    }

    fun startOver() {
        done = 0
    }
}
