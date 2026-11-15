// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.core.bytes

@JvmInline
value class ByteSize(val bytes: Long) : Comparable<ByteSize> {
    init {
        require(bytes >= 0) { "A byte count cannot be negative: $bytes" }
    }

    operator fun plus(other: ByteSize) = ByteSize(Math.addExact(bytes, other.bytes))

    operator fun minus(other: ByteSize) = ByteSize(bytes - other.bytes)

    operator fun times(factor: Int) = ByteSize(Math.multiplyExact(bytes, factor.toLong()))

    operator fun div(divisor: Int) = ByteSize(bytes / divisor)

    override fun compareTo(other: ByteSize): Int = bytes.compareTo(other.bytes)

    override fun toString(): String = "$bytes bytes"

    companion object {
        val ZERO = ByteSize(0)

        val MEBIBYTE = ByteSize(1_048_576)
    }
}

val Int.mebibytes: ByteSize get() = ByteSize.MEBIBYTE * this
