// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.codec

import android.media.MediaFormat

private const val AS_FAST_AS_POSSIBLE = Int.MAX_VALUE

fun MediaFormat.withOperatingRate(operatingRate: Boolean): MediaFormat =
    MediaFormat(this).apply { if (operatingRate) setInteger(MediaFormat.KEY_OPERATING_RATE, AS_FAST_AS_POSSIBLE) }
