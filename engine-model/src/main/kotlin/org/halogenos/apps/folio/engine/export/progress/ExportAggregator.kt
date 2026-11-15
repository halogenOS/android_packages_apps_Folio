// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.progress

import kotlin.math.ceil
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.DurationUnit
import org.halogenos.apps.folio.core.time.MonotonicClock
import org.halogenos.apps.folio.core.time.MonotonicTime

class ExportAggregator(
    private val meter: ExportMeter,
    initialStage: ExportStage,
    private val clock: MonotonicClock,
    private val measuredCosts: (ExportWorkload) -> ExportStageCosts? = { null },
) {
    private var previousSample = clock.now()
    private var epochStarted = previousSample
    private var epochStartProgress = 0.0
    private var lastAdvance = previousSample
    private var restartStarted: MonotonicTime? = null
    private var observedRestarts = 0
    private var previousDone = emptyMap<ExportStage, Long>()
    private var shown = 0f
    private var anchorRaw = 0.0
    private var anchorShown = 0.0
    private var holdingRestart = false
    private var estimateSeconds: Double? = null
    private var stage = initialStage

    var remaining: Duration? = null
        private set

    fun sample(hot: Boolean = false, stageStart: ExportStage? = null): ExportProgress {
        val now = maxOf(clock.now(), previousSample)
        val snapshot = meter.snapshot()
        val restarted = snapshot.restarts.size > observedRestarts
        observedRestarts = snapshot.restarts.size
        if (restarted) {
            restartStarted = now
            lastAdvance = now
            holdingRestart = true
        }
        if (snapshot.stages.any { (stage, units) -> units.done > (previousDone[stage] ?: 0) }) lastAdvance = now
        val durations = expectedNanos(snapshot)
        val raw = rawProgress(snapshot, durations)
        if (restarted) startEpoch(now, raw)
        shown = if (snapshot.complete) 1f else maxOf(shown, bar(raw, now).coerceAtMost(MAX_RUNNING_PROGRESS).toFloat())
        val restarting = restartLabelShown(now)
        stage = stageStart ?: activeStage(snapshot, durations) ?: stage
        val timeLeft = timeLeft(snapshot, raw, now)
        previousDone = snapshot.stages.mapValues { it.value.done }
        previousSample = now
        val work = ExportWork(snapshot.stages.values.sumOf(ExportStageUnits::done), remaining)
        return ExportProgress(stage, shown, timeLeft, restarting, hot, work)
    }

    private fun expectedNanos(snapshot: ExportMeterSnapshot): Map<ExportStage, Double> {
        val earlierCosts = snapshot.workload?.let(measuredCosts)
        val weighted = mutableMapOf<ExportStage, Double>()
        val unweighted = mutableListOf<ExportStage>()
        snapshot.stages.forEach { (stage, units) ->
            if (units.total == 0L) return@forEach
            val work = snapshot.work.getValue(stage)
            val measured = work.wallShare >= COST_REFINEMENT && work.processedUnits > 0
            val cost = if (measured) {
                work.wallShare.toDouble(DurationUnit.NANOSECONDS) / work.processedUnits
            } else {
                earlierCosts?.nanosPerUnit?.get(stage)
            }
            if (cost == null) unweighted += stage else weighted[stage] = cost * units.total
        }
        val neutral = if (weighted.isEmpty()) 1.0 else weighted.values.average()
        return weighted + unweighted.associateWith { neutral }
    }

    private fun rawProgress(snapshot: ExportMeterSnapshot, durations: Map<ExportStage, Double>): Double {
        val total = durations.values.sum()
        if (total == 0.0) return 0.0
        val done = durations.entries.sumOf { (stage, duration) -> duration * snapshot.units(stage).fraction }
        return (done / total).coerceIn(0.0, 1.0)
    }

    private fun bar(raw: Double, now: MonotonicTime): Double {
        val workLeft = 1 - anchorRaw
        val spread = if (workLeft > 0) anchorShown + (1 - anchorShown) * (raw - anchorRaw) / workLeft else raw
        if (spread.toFloat() >= shown) {
            holdingRestart = false
        } else if (!holdingRestart) {
            anchorRaw = raw
            anchorShown = shown.toDouble()
            startEpoch(now, raw)
        }
        return spread
    }

    private fun startEpoch(now: MonotonicTime, raw: Double) {
        epochStarted = now
        epochStartProgress = raw
        estimateSeconds = null
    }

    private fun restartLabelShown(now: MonotonicTime): Boolean {
        val started = restartStarted ?: return false
        if (now - started < RESTART_LABEL) return true
        restartStarted = null
        return false
    }

    private fun activeStage(snapshot: ExportMeterSnapshot, durations: Map<ExportStage, Double>): ExportStage? {
        val remaining = durations
            .filterKeys { it in snapshot.measuring || snapshot.units(it).done in 1 until snapshot.units(it).total }
            .mapValues { (stage, duration) -> duration * (1 - snapshot.units(stage).fraction) }
        val largest = remaining.values.maxOrNull() ?: return null
        if (remaining[stage] == largest) return stage
        return remaining.entries.first { it.value == largest }.key
    }

    private fun timeLeft(snapshot: ExportMeterSnapshot, raw: Double, now: MonotonicTime): ExportTimeLeft {
        remaining = null
        if (snapshot.complete) return ExportTimeLeft.Warming
        if (now - lastAdvance >= SLOW_AFTER) return ExportTimeLeft.Slow
        val elapsed = now - epochStarted
        val epochShare = 1 - epochStartProgress
        val warm = epochShare > 0 && (raw - epochStartProgress) / epochShare + PROGRESS_EPSILON >= WARM_UP_PROGRESS &&
            elapsed >= WARM_UP
        if (!warm) return ExportTimeLeft.Warming
        val elapsedSeconds = elapsed.toDouble(DurationUnit.SECONDS)
        val instant = elapsedSeconds * (1 - raw) / (raw - epochStartProgress)
        val sinceSample = now - previousSample
        val weight = sinceSample / (sinceSample + TIME_LEFT_SETTLING)
        val smoothed = estimateSeconds?.let { it + (instant - it) * weight } ?: instant
        estimateSeconds = smoothed
        remaining = smoothed.seconds
        return rounded(smoothed)
    }

    private fun rounded(seconds: Double): ExportTimeLeft {
        val roundedSeconds = ceil(seconds / ROUNDING_STEP_SECONDS).toLong().coerceAtLeast(1) * ROUNDING_STEP_SECONDS
        if (roundedSeconds.seconds < 1.minutes) return ExportTimeLeft.Seconds(roundedSeconds)
        return ExportTimeLeft.Minutes(ceil(roundedSeconds.seconds.toDouble(DurationUnit.MINUTES)).toLong())
    }

    companion object {
        val SLOW_AFTER = 10.seconds
        private const val MAX_RUNNING_PROGRESS = 0.99
        private const val WARM_UP_PROGRESS = 0.05
        private const val PROGRESS_EPSILON = 1e-9
        private const val ROUNDING_STEP_SECONDS = 5L
        private val TIME_LEFT_SETTLING = 600.milliseconds
        private val COST_REFINEMENT = 1.seconds
        private val RESTART_LABEL = 2.seconds
        private val WARM_UP = 3.seconds
    }
}

private val ExportStageUnits.fraction: Double get() = minOf(done, total).toDouble() / total
