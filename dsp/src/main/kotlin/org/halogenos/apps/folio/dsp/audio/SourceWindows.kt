// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.dsp.audio

import org.halogenos.apps.folio.core.video.MediaDuration

internal fun MediaDuration.windowsOf(window: MediaDuration): Int = Math.toIntExact(-Math.floorDiv(-us, window.us))
