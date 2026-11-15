// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.progress

import java.util.EnumMap
import java.util.concurrent.atomic.AtomicLong
import kotlin.time.Duration
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.serialization.Serializable
import org.halogenos.apps.folio.core.bytes.ByteSize
import org.halogenos.apps.folio.core.time.MonotonicClock
import org.halogenos.apps.folio.core.time.MonotonicTime
import org.halogenos.apps.folio.core.time.SystemMonotonicClock

data class ExportStageUnits(val done: Long, val total: Long) {
    init {
        require(done >= 0 && total >= 0) { "Stage units are counted from zero: $done of $total" }
    }
}

data class ExportStageWork(
    val elapsed: Duration,
    val processedUnits: Long,
    val bytes: ByteSize,
    val wallShare: Duration,
) {
    init {
        require(!elapsed.isNegative() && !wallShare.isNegative() && processedUnits >= 0) {
            "Stage work is counted from zero"
        }
    }
}

@Serializable
data class ExportRestart(val stage: ExportStage, val reason: ExportRestartReason, val total: Long) {
    init {
        require(total >= 0) { "A restarted stage counts zero units or more" }
    }
}

@Serializable
data class ExportRetry(val stage: ExportStage, val reason: ExportRetryReason)

data class ExportMeterSnapshot(
    val stages: Map<ExportStage, ExportStageUnits>,
    val work: Map<ExportStage, ExportStageWork>,
    val restarts: List<ExportRestart>,
    val retries: List<ExportRetry>,
    val workload: ExportWorkload?,
    val measuring: Set<ExportStage>,
    val complete: Boolean,
) {
    fun units(stage: ExportStage): ExportStageUnits = stages.getValue(stage)
}

class ExportMeter(totals: Map<ExportStage, Long>, private val clock: MonotonicClock = SystemMonotonicClock) {
    private class Counter(total: Long) {
        val done = AtomicLong(0)
        val total = AtomicLong(total)
        val processed = AtomicLong(0)
        val bytes = AtomicLong(0)
        var elapsed = Duration.ZERO
        var wallShare = Duration.ZERO
        var measuringSince: MonotonicTime? = null
    }

    init {
        require(totals.isNotEmpty()) { "A meter counts at least one stage" }
        require(totals.values.all { it >= 0 }) { "Stage totals are counted from zero" }
    }

    private val counters = EnumMap<ExportStage, Counter>(ExportStage::class.java).apply {
        totals.forEach { (stage, total) -> put(stage, Counter(total)) }
    }
    private val lock = Any()
    private val restarts = mutableListOf<ExportRestart>()
    private val retries = mutableListOf<ExportRetry>()
    private var workload: ExportWorkload? = null
    private var sharedSince: MonotonicTime? = null
    private var finished = false
    private val starts = Channel<ExportStage>(Channel.CONFLATED)
    private val changed =
        MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    val stageStarts: ReceiveChannel<ExportStage> = starts

    val changes: Flow<Unit> = changed

    fun advance(stage: ExportStage, units: Long = 1) {
        require(units >= 0) { "A stage advances by zero units or more" }
        val counter = counters.getValue(stage)
        counter.done.addAndGet(units)
        counter.processed.addAndGet(units)
        changed.tryEmit(Unit)
    }

    fun recount(stage: ExportStage, units: Long) {
        require(units >= 0) { "A stage recounts zero units or more" }
        counters.getValue(stage).done.addAndGet(units)
        changed.tryEmit(Unit)
    }

    fun retotal(stage: ExportStage, units: Long) {
        require(units >= 0) { "A stage total is counted from zero" }
        val counter = counters.getValue(stage)
        synchronized(lock) {
            check(counter.done.get() == 0L) { "The total of $stage changed after its first unit" }
            counter.total.set(units)
        }
    }

    fun retotal(totals: ExportStageTotals) {
        totals.units.filterKeys(counters::containsKey).forEach { (stage, units) -> retotal(stage, units) }
    }

    fun restart(stage: ExportStage, reason: ExportRestartReason, total: Long) {
        val counter = counters.getValue(stage)
        synchronized(lock) {
            restarts += ExportRestart(stage, reason, total)
            counter.done.set(0)
            counter.total.set(total)
        }
        changed.tryEmit(Unit)
    }

    fun retried(stage: ExportStage, reason: ExportRetryReason) {
        synchronized(lock) { retries += ExportRetry(stage, reason) }
    }

    suspend fun <T> measure(stage: ExportStage, block: suspend () -> T): T {
        val counter = counters.getValue(stage)
        synchronized(lock) {
            check(counter.measuringSince == null) { "$stage is already measured" }
            val now = clock.now()
            shareWallTime(now)
            counter.measuringSince = now
        }
        starts.trySend(stage)
        try {
            return block()
        } finally {
            synchronized(lock) {
                val now = clock.now()
                shareWallTime(now)
                counter.elapsed += (now - checkNotNull(counter.measuringSince)).coerceAtLeast(Duration.ZERO)
                counter.measuringSince = null
            }
        }
    }

    fun addBytes(stage: ExportStage, bytes: ByteSize) {
        counters.getValue(stage).bytes.addAndGet(bytes.bytes)
    }

    fun identify(workload: ExportWorkload) {
        synchronized(lock) { if (this.workload == null) this.workload = workload }
    }

    fun finish() {
        synchronized(lock) { finished = true }
        changed.tryEmit(Unit)
    }

    fun snapshot(): ExportMeterSnapshot = synchronized(lock) {
        val now = clock.now()
        val runningShare = pendingWallShare(now)
        ExportMeterSnapshot(
            stages = counters.mapValues { (_, counter) -> ExportStageUnits(counter.done.get(), counter.total.get()) },
            work = counters.mapValues { (_, counter) -> counter.workAt(now, runningShare) },
            restarts = restarts.toList(),
            retries = retries.toList(),
            workload = workload,
            measuring = counters.filterValues { it.measuringSince != null }.keys.toSet(),
            complete = finished,
        )
    }

    private fun Counter.workAt(now: MonotonicTime, runningShare: Duration): ExportStageWork {
        val since = measuringSince
        val running = since?.let { (now - it).coerceAtLeast(Duration.ZERO) } ?: Duration.ZERO
        return ExportStageWork(
            elapsed = elapsed + running,
            processedUnits = processed.get(),
            bytes = ByteSize(bytes.get()),
            wallShare = wallShare + if (since == null) Duration.ZERO else runningShare,
        )
    }

    private fun shareWallTime(now: MonotonicTime) {
        val share = pendingWallShare(now)
        counters.values.filter { it.measuringSince != null }.forEach { it.wallShare += share }
        sharedSince = now
    }

    private fun pendingWallShare(now: MonotonicTime): Duration {
        val measured = counters.values.count { it.measuringSince != null }
        val since = sharedSince ?: return Duration.ZERO
        return if (measured == 0) Duration.ZERO else (now - since).coerceAtLeast(Duration.ZERO) / measured
    }
}
