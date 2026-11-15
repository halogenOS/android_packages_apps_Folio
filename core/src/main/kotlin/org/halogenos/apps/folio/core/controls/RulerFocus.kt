// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.core.controls

import kotlin.math.abs

private const val RISE_NANOS = 70_000_000L
private const val DECAY_NANOS = 220_000_000L
private const val STAGGER_NANOS = 8_000_000L

class RulerFocus(initial: Int) {
    private class Transition(val from: Float, val to: Float, val start: Long, val duration: Long) {
        fun amount(time: Long): Float {
            val remaining = 1f - ((time - start).toFloat() / duration).coerceIn(0f, 1f)
            return from + (to - from) * (1f - remaining * remaining * remaining)
        }

        fun finished(time: Long) = time - start >= duration
    }

    private val transitions = mutableMapOf<Int, Transition>()
    private val departed = LinkedHashSet<Int>()

    var selected = initial
        private set

    fun dragTo(from: Int, next: Int) {
        val direction = if (next > from) 1 else -1
        repeat(abs(next - from)) { offset ->
            val tick = from + offset * direction
            departed.remove(tick)
            departed.add(tick)
        }
    }

    fun select(next: Int, time: Long, durationScale: Float) {
        if (durationScale <= 0f) {
            selected = next
            transitions.clear()
            departed.clear()
            return
        }
        prune(time)
        val decay = (DECAY_NANOS * durationScale).toLong().coerceAtLeast(1)
        val rise = (RISE_NANOS * durationScale).toLong().coerceAtLeast(1)
        val previousAmount = amount(selected, time)
        val nextAmount = amount(next, time)
        if (next != selected) transitions[selected] = Transition(previousAmount, 0f, time, decay)
        val stagger = minOf((STAGGER_NANOS * durationScale).toLong(), decay / (departed.size + 1))
        departed.forEachIndexed { order, tick ->
            if (tick != next) {
                val height = if (tick == selected) previousAmount else 1f
                transitions[tick] = Transition(height, 0f, time - (departed.size - order) * stagger, decay)
            }
        }
        departed.clear()
        if (next == selected) return
        selected = next
        transitions[next] = Transition(nextAmount, 1f, time, rise)
    }

    fun amount(tick: Int, time: Long): Float = transitions[tick]?.amount(time) ?: if (tick == selected) 1f else 0f

    fun animating(time: Long): Boolean {
        prune(time)
        return transitions.isNotEmpty()
    }

    private fun prune(time: Long) {
        transitions.entries.removeAll { it.value.finished(time) }
    }
}
