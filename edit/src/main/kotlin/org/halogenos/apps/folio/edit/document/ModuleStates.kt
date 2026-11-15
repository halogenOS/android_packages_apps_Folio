// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.document

import java.util.SortedMap
import java.util.TreeMap
import org.halogenos.apps.folio.core.video.SourceInterval
import org.halogenos.apps.folio.core.video.SourceTime
import org.halogenos.apps.folio.edit.plan.PlanContext
import org.halogenos.apps.folio.edit.plan.PlanPart
import org.halogenos.apps.folio.edit.video.VideoCuts

sealed interface EditScope : Comparable<EditScope> {
    val kind: ScopeKind

    data object Whole : EditScope {
        override val kind: ScopeKind get() = ScopeKind.WHOLE

        override fun compareTo(other: EditScope): Int = if (other == Whole) 0 else -1
    }

    data class Part internal constructor(val source: SourceInterval) : EditScope {
        override val kind: ScopeKind get() = ScopeKind.PART

        override fun compareTo(other: EditScope): Int =
            when (other) {
                Whole -> 1
                is Part -> compareValuesBy(this, other, { it.source.start }, { it.source.end })
            }
    }
}

data class ModuleKey(val module: ModuleId, val scope: EditScope) : Comparable<ModuleKey> {
    override fun compareTo(other: ModuleKey): Int = compareValuesBy(this, other, ModuleKey::module, ModuleKey::scope)
}

data class ModuleEntry<S : ModuleState>(val module: EditModule<S>, val scope: EditScope, val state: S) {
    val key: ModuleKey get() = ModuleKey(module.id, scope)

    fun contribute(context: PlanContext): List<PlanPart> = module.contribute(state, scope, context)

    fun movedTo(scope: EditScope): ModuleEntry<S> = copy(scope = scope)
}

class ModuleStates private constructor(private val byKey: SortedMap<ModuleKey, ModuleEntry<*>>) {
    val stored: Collection<ModuleEntry<*>> get() = byKey.values

    val parts: Set<SourceInterval> get() = byKey.keys.mapNotNullTo(HashSet()) { (it.scope as? EditScope.Part)?.source }

    fun isNotEmpty(): Boolean = byKey.isNotEmpty()

    fun has(module: EditModule<*>): Boolean = byKey.keys.any { it.module == module.id }

    operator fun <S : ModuleState> get(module: EditModule<S>, scope: EditScope): S? =
        byKey[ModuleKey(module.id, scope)]?.state?.let(module.state::cast)

    fun <S : ModuleState> all(module: EditModule<S>): List<S> =
        byKey.values.filter { it.module.id == module.id }.map { module.state.cast(it.state) }

    fun <S : ModuleState> effective(module: EditModule<S>, scope: EditScope): S =
        this[module, scope] ?: absent(module, scope)

    fun <S : ModuleState> with(module: EditModule<S>, scope: EditScope, state: S): ModuleStates {
        require(scope.kind in module.scopes) { "${module.id} has no ${scope.kind} scope" }
        val next = TreeMap(byKey)
        next[ModuleKey(module.id, scope)] = ModuleEntry(module, scope, state)
        return ModuleStates(next).canonical(module)
    }

    fun without(module: EditModule<*>): ModuleStates {
        val kept = byKey.filterKeys { it.module != module.id }
        return if (kept.size == byKey.size) this else ModuleStates(TreeMap(kept))
    }

    fun split(part: SourceInterval, at: SourceTime): ModuleStates {
        val divided = byKey.values.filter { it.scope == EditScope.Part(part) }
        if (divided.isEmpty()) return this
        val halves = listOf(SourceInterval(part.start, at), SourceInterval(at, part.end))
        val next = TreeMap(byKey)
        for (entry in divided) {
            next.remove(entry.key)
            for (half in halves) entry.movedTo(EditScope.Part(half)).let { next[it.key] = it }
        }
        return ModuleStates(next)
    }

    private fun <S : ModuleState> absent(module: EditModule<S>, scope: EditScope): S =
        when (scope) {
            EditScope.Whole -> module.default
            is EditScope.Part -> module.partRule.unsetPart(this[module, EditScope.Whole], module.default)
        }

    private fun canonical(module: EditModule<*>): ModuleStates {
        val whole = byKey[ModuleKey(module.id, EditScope.Whole)]?.state?.takeIf { it != module.default }
        val absentPart = module.partRule.unsetPart(whole, module.default)
        val kept = byKey.filter { (key, entry) ->
            key.module != module.id ||
                when (key.scope) {
                    EditScope.Whole -> whole != null
                    is EditScope.Part -> entry.state != absentPart
                }
        }
        return ModuleStates(TreeMap(kept))
    }

    override fun equals(other: Any?): Boolean = other is ModuleStates && byKey == other.byKey

    override fun hashCode(): Int = byKey.hashCode()

    override fun toString(): String = "ModuleStates(${byKey.values})"

    companion object {
        val EMPTY = ModuleStates(TreeMap())
    }
}

fun VideoCuts.partScope(at: SourceTime): EditScope.Part = EditScope.Part(partAt(at))
