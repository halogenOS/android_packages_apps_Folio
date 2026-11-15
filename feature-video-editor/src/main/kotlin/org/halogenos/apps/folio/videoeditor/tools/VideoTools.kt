// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools

import androidx.compose.runtime.Composable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import org.halogenos.apps.folio.core.media.ContentUri
import org.halogenos.apps.folio.edit.document.EditModule
import org.halogenos.apps.folio.edit.document.ModuleRegistry
import org.halogenos.apps.folio.edit.video.InputRef

private const val TABS_SHOWING_THE_BAR = 2

internal data class ToolTab(val key: ToolKey, val descriptor: TabDescriptor, val edited: Boolean, val locked: Boolean)

internal class VideoTools(val tools: List<VideoTool>) {
    val tabs: List<VideoTool> = tools.filter { it.tab != null }
    val registry = ModuleRegistry(tools.flatMap { it.modules })
    val showsTabBar: Boolean get() = tabs.size >= TABS_SHOWING_THE_BAR
    private val inputTools = tools.filterIsInstance<ExternalInputTool>()

    init {
        require(tabs.isNotEmpty()) { "The editor shows at least one tool" }
        require(tools.distinctBy { it.key }.size == tools.size) { "Every tool has a key of its own" }
    }

    fun tool(key: ToolKey): VideoTool = tabs.first { it.key == key }

    fun contributions(context: ToolContext): Flow<Map<ToolKey, ToolContributions>> =
        combine(tools.map { tool -> tool.contributionFlow(context).map { tool.key to it } }) { it.toMap() }

    fun toolTabs(context: ToolContext, contributions: Map<ToolKey, ToolContributions>): List<ToolTab> {
        val edited = tools.filter { it.edited(context.document) }
            .flatMapTo(HashSet()) { tool -> listOf(tool.key) + contributions.getValue(tool.key).tabs }
        return tabs.map { tool ->
            val locked = tool.availability(context) == Availability.Restricted
            ToolTab(tool.key, checkNotNull(tool.tab), edited = tool.key in edited, locked = locked)
        }
    }

    fun comparisonModules(contributions: Map<ToolKey, ToolContributions>): List<EditModule<*>> =
        tools.filter { contributions.getValue(it.key).compare }.flatMap { it.modules }

    fun observeInputs(scope: CoroutineScope, inputs: Flow<List<InputRef>>) =
        inputTools.forEach { it.observeInputs(scope, inputs) }

    fun releaseInputsExcept(uris: Set<ContentUri>) = inputTools.forEach { it.releaseInputsExcept(uris) }

    @Composable
    fun Dialogs(host: ToolHost) = tools.forEach { it.Dialog(host) }
}
