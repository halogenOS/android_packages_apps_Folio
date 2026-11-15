// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.videoeditor.tools

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

internal class ToolChoice(private val tools: VideoTools) {
    private val mutableActive = MutableStateFlow(tools.tabs.first())
    private val mutableComparing = MutableStateFlow(false)
    private val mutableTemporaryPanel = MutableStateFlow<TemporaryPanel?>(null)

    val active: StateFlow<VideoTool> = mutableActive.asStateFlow()

    val comparing: StateFlow<Boolean> = mutableComparing.asStateFlow()

    val temporaryPanel: StateFlow<TemporaryPanel?> = mutableTemporaryPanel.asStateFlow()

    fun select(key: ToolKey) {
        mutableActive.value = tools.tool(key)
        mutableComparing.value = false
    }

    fun compare(holding: Boolean) {
        mutableComparing.value = holding
    }

    fun openTemporaryPanel(panel: TemporaryPanel) {
        mutableTemporaryPanel.value = panel
    }

    fun closeTemporaryPanel() {
        mutableTemporaryPanel.value = null
    }
}
