// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.preview.video

import org.halogenos.apps.folio.core.video.Frame
import org.halogenos.apps.folio.core.video.FrameIndex
import org.halogenos.apps.folio.core.video.FrameStep
import org.halogenos.apps.folio.core.video.SourceTime

internal fun FrameIndex.followsDirectly(position: SourceTime, frame: Frame): Boolean =
    position < frame.time && adjacent(at(position), FrameStep.NEXT) == frame

internal fun FrameIndex.frameStartingAt(time: SourceTime): Frame? = at(time).takeIf { it.time == time }
