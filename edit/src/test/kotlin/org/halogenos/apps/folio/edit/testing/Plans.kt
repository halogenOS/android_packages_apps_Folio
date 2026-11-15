// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.testing

import org.halogenos.apps.folio.core.video.TimePoint
import org.halogenos.apps.folio.edit.document.EditModule
import org.halogenos.apps.folio.edit.document.ModuleRegistry
import org.halogenos.apps.folio.edit.document.VideoDocument
import org.halogenos.apps.folio.edit.output.ResolvedOutput
import org.halogenos.apps.folio.edit.output.ResolvedSettings
import org.halogenos.apps.folio.edit.output.ShortSide
import org.halogenos.apps.folio.edit.output.UpscaleFilter
import org.halogenos.apps.folio.edit.plan.LoudnessLookup
import org.halogenos.apps.folio.edit.plan.PixelPass
import org.halogenos.apps.folio.edit.render.GraphSegment
import org.halogenos.apps.folio.edit.render.PlanTarget
import org.halogenos.apps.folio.edit.render.RenderPlan
import org.halogenos.apps.folio.edit.render.RenderPlanner
import org.halogenos.apps.folio.edit.video.BitRate
import org.halogenos.apps.folio.edit.video.SourceFacts
import org.halogenos.apps.folio.edit.video.VideoCodec

fun SourceFacts.plan(
    document: VideoDocument,
    vararg modules: EditModule<*>,
    target: PlanTarget = PlanTarget.Preview,
): RenderPlan<*> = plan(document, ModuleRegistry(modules.toList()), target)

fun SourceFacts.plan(document: VideoDocument, registry: ModuleRegistry, target: PlanTarget = PlanTarget.Preview) =
    RenderPlanner(document, this, registry).plan(target, LoudnessLookup.PENDING)

fun resolvedSettings(shortSide: ShortSide? = null, upscale: UpscaleFilter = UpscaleFilter.STANDARD) =
    ResolvedSettings(VideoCodec.AVC, shortSide, upscale, BitRate.ofKbps(12_000), fpsCap = null, audioBitrate = null)

fun exportTo(settings: ResolvedSettings = resolvedSettings()) =
    PlanTarget.Export(ResolvedOutput(settings, fakeEncoder(), alternates = emptyList()))

val RenderPlan<*>.passes: List<PixelPass> get() = video.segments.single().passes

fun <T : TimePoint<T>> List<GraphSegment<T>>.passesAt(time: T): List<PixelPass> = single { time in it.span }.passes
