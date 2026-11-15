// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.core.library

import kotlin.math.pow
import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

private val firstRetryWait = 500.milliseconds

fun retryWait(attempts: Int): Duration = firstRetryWait * 2.0.pow(attempts - 1) * (1.0 - Random.nextDouble())
