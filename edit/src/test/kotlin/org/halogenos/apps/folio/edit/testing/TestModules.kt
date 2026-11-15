// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.testing

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import org.halogenos.apps.folio.edit.document.EditModule
import org.halogenos.apps.folio.edit.document.EditScope
import org.halogenos.apps.folio.edit.document.ModuleId
import org.halogenos.apps.folio.edit.document.ModuleRegistry
import org.halogenos.apps.folio.edit.document.ModuleState
import org.halogenos.apps.folio.edit.document.PartRule
import org.halogenos.apps.folio.edit.document.ScopeKind
import org.halogenos.apps.folio.edit.document.StateType
import org.halogenos.apps.folio.edit.plan.PixelPass
import org.halogenos.apps.folio.edit.plan.PixelStage
import org.halogenos.apps.folio.edit.plan.PlanContext
import org.halogenos.apps.folio.edit.plan.PlanPart

@Serializable
data class Level(val value: Int) : ModuleState {
    init {
        require(value in 0..10_000)
    }
}

data class LevelPass(val module: ModuleId, val level: Level, override val stage: PixelStage) : PixelPass

object LevelModule : EditModule<Level> {
    override val id = ModuleId("level")
    override val scopes = setOf(ScopeKind.WHOLE, ScopeKind.PART)
    override val state = StateType.of<Level>()
    override val default = Level(2_500)

    override fun contribute(state: Level, scope: EditScope, context: PlanContext): List<PlanPart> =
        listOf(LevelPass(id, state, PixelStage.COLOR))
}

object LayerModule : EditModule<Level> {
    override val id = ModuleId("layer")
    override val scopes = setOf(ScopeKind.WHOLE, ScopeKind.PART)
    override val state = StateType.of<Level>()
    override val default = Level(0)
    override val partRule = PartRule.ADDS_TO_WHOLE

    override fun contribute(state: Level, scope: EditScope, context: PlanContext): List<PlanPart> =
        listOfNotNull(LevelPass(id, state, PixelStage.OVERLAY).takeIf { state != default })
}

object BrokenModule : EditModule<Level> {
    override val id = ModuleId("broken")
    override val scopes = setOf(ScopeKind.WHOLE)
    override val state = StateType.of(UnreadableLevel)
    override val default = Level(0)

    override fun contribute(state: Level, scope: EditScope, context: PlanContext): List<PlanPart> = emptyList()
}

private object UnreadableLevel : KSerializer<Level> by Level.serializer() {
    override fun serialize(encoder: Encoder, value: Level) = Level.serializer().serialize(encoder, value)

    override fun deserialize(decoder: Decoder): Level = throw SerializationException("unreadable")
}

val testModules = ModuleRegistry(listOf(LevelModule, LayerModule, BrokenModule))
