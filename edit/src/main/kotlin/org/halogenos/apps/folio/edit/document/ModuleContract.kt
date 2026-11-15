// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.document

import kotlin.reflect.KClass
import kotlin.reflect.cast
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.serializer
import org.halogenos.apps.folio.edit.plan.ExclusiveSlot
import org.halogenos.apps.folio.edit.plan.PlanContext
import org.halogenos.apps.folio.edit.plan.PlanPart
import org.halogenos.apps.folio.edit.plan.RateChange
import org.halogenos.apps.folio.edit.video.InputRef

interface ModuleState

interface ReadsInputs {
    val inputs: List<InputRef>
}

enum class ScopeKind {
    WHOLE,
    PART,
}

enum class PartRule {
    REPLACES_WHOLE {
        override fun <T> unsetPart(whole: T?, default: T): T = whole ?: default

        override fun <T> shownAt(whole: List<T>, part: List<T>?): List<T> = part ?: whole

        override fun <T> wholeBesideParts(whole: List<T>, cutOutParts: (T) -> T): List<T> = whole.map(cutOutParts)
    },
    ADDS_TO_WHOLE {
        override fun <T> unsetPart(whole: T?, default: T): T = default

        override fun <T> shownAt(whole: List<T>, part: List<T>?): List<T> = whole + part.orEmpty()

        override fun <T> wholeBesideParts(whole: List<T>, cutOutParts: (T) -> T): List<T> = whole
    },
    ;

    abstract fun <T> unsetPart(whole: T?, default: T): T

    abstract fun <T> shownAt(whole: List<T>, part: List<T>?): List<T>

    abstract fun <T> wholeBesideParts(whole: List<T>, cutOutParts: (T) -> T): List<T>
}

@Serializable
@JvmInline
value class ModuleId(val name: String) : Comparable<ModuleId> {
    init {
        require(name.isNotEmpty()) { "A module id cannot be empty" }
    }

    override fun compareTo(other: ModuleId): Int = name.compareTo(other.name)
}

class StateType<S : ModuleState> @PublishedApi internal constructor(
    private val type: KClass<S>,
    val serializer: KSerializer<S>,
) {
    fun cast(state: ModuleState): S = type.cast(state)

    companion object {
        inline fun <reified S : ModuleState> of(serializer: KSerializer<S> = serializer()): StateType<S> =
            StateType(S::class, serializer)
    }
}

interface EditModule<S : ModuleState> {
    val id: ModuleId
    val scopes: Set<ScopeKind>
    val state: StateType<S>
    val default: S

    val partRule: PartRule get() = PartRule.REPLACES_WHOLE

    val fills: Set<ExclusiveSlot> get() = emptySet()

    fun contribute(state: S, scope: EditScope, context: PlanContext): List<PlanPart>
}

interface ChangesRate {
    fun rateChange(states: ModuleStates, part: EditScope.Part): RateChange
}

class ModuleRegistry(val modules: List<EditModule<*>>) {
    private val byId = modules.associateBy(EditModule<*>::id)

    val rate: ChangesRate? = modules.filterIsInstance<ChangesRate>().let { rates ->
        require(rates.size <= 1) { "One module at most sets the rate of a part" }
        rates.singleOrNull()
    }

    init {
        require(byId.size == modules.size) { "Module ids must be unique" }
        require(modules.all { it.scopes.isNotEmpty() }) { "A module needs a scope" }
        val filled = modules.flatMap(EditModule<*>::fills)
        require(filled.size == filled.toSet().size) { "One module at most fills each exclusive slot of the plan" }
    }

    operator fun get(id: ModuleId): EditModule<*>? = byId[id]
}
