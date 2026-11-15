// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.tools.markup

import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.edit.document.EditModule
import org.halogenos.apps.folio.edit.document.EditScope
import org.halogenos.apps.folio.edit.document.ModuleId
import org.halogenos.apps.folio.edit.document.PartRule
import org.halogenos.apps.folio.edit.document.ScopeKind
import org.halogenos.apps.folio.edit.document.StateType
import org.halogenos.apps.folio.edit.document.VideoDocument
import org.halogenos.apps.folio.edit.markup.AnnotationId
import org.halogenos.apps.folio.edit.markup.MarkupAnnotation
import org.halogenos.apps.folio.edit.markup.MarkupAnnotations
import org.halogenos.apps.folio.edit.markup.MarkupDrawing
import org.halogenos.apps.folio.edit.markup.MarkupPoint
import org.halogenos.apps.folio.edit.markup.OverlayPass
import org.halogenos.apps.folio.edit.markup.simplifyFreehand
import org.halogenos.apps.folio.edit.plan.PlanContext
import org.halogenos.apps.folio.edit.plan.PlanPart

enum class MarkupAdditionLimit {
    SCOPE,
    DOCUMENT,
}

sealed interface MarkupAddition {
    data class Added(val document: VideoDocument, val id: AnnotationId) : MarkupAddition

    data class Refused(val limit: MarkupAdditionLimit) : MarkupAddition
}

object MarkupModule : EditModule<MarkupAnnotations> {
    override val id = ModuleId("markup.annotations")
    override val scopes = setOf(ScopeKind.WHOLE, ScopeKind.PART)
    override val state = StateType.of<MarkupAnnotations>()
    override val default = MarkupAnnotations()
    override val partRule = PartRule.ADDS_TO_WHOLE

    override fun contribute(state: MarkupAnnotations, scope: EditScope, context: PlanContext): List<PlanPart> =
        listOfNotNull(OverlayPass(state.annotations).takeIf { state.annotations.isNotEmpty() })

    const val MAX_PER_SCOPE = 200
    const val MAX_PER_DOCUMENT = 1_000
    const val MAX_STROKE_POINTS = 64

    private fun nextId(document: VideoDocument): AnnotationId =
        document.modules.all(this).maxOfOrNull { it.nextId } ?: AnnotationId.FIRST

    fun additionLimit(document: VideoDocument, scope: EditScope): MarkupAdditionLimit? = when {
        document.modules.effective(this, scope).annotations.size >= MAX_PER_SCOPE -> MarkupAdditionLimit.SCOPE
        document.modules.all(this).sumOf { it.annotations.size } >= MAX_PER_DOCUMENT -> MarkupAdditionLimit.DOCUMENT
        else -> null
    }

    fun add(document: VideoDocument, scope: EditScope, drawing: MarkupDrawing): MarkupAddition {
        additionLimit(document, scope)?.let { return MarkupAddition.Refused(it) }
        val state = document.modules.effective(this, scope)
        val annotation = MarkupAnnotation(nextId(document), drawing)
        val added = document.with(this, scope, state.withAnnotations(state.annotations + annotation))
        return MarkupAddition.Added(added, annotation.id)
    }

    fun boundedStroke(points: List<MarkupPoint>, frame: PixelSize): List<MarkupPoint> {
        val kept = simplifyFreehand(points, frame)
        if (kept.size <= MAX_STROKE_POINTS) return kept
        val gaps = MAX_STROKE_POINTS - 1
        return List(MAX_STROKE_POINTS) { slot -> kept[((slot.toLong() * kept.lastIndex + gaps / 2) / gaps).toInt()] }
    }
}
