// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.extensions

import io.github.joynix28.browser.engine.EngineCommands
import io.github.joynix28.browser.tabs.Tab
import io.github.joynix28.browser.tabs.TabsState

/** The regular or the private tabs as extensions see them, which is as one window each. */
data class TabReport(val views: List<Long?>, val current: Int?, val isFocused: Boolean)

/** Tells the engine where the tabs are, which extensions ask it for. */
class TabReports(private val commands: EngineCommands) {
    private val sent = mutableMapOf<Boolean, TabReport>()

    /** The tab that the user was in last, of the private ones and of the others. */
    private val lastSelected = mutableMapOf<Boolean, Long>()

    fun report(state: TabsState) {
        state.selected?.let { lastSelected[it.isPrivate] = it.id }
        for (isPrivate in listOf(false, true)) {
            val report = reportOf(state, isPrivate)
            val previous = sent[isPrivate]
            if (report == previous || (report.views.isEmpty() && previous == null)) continue
            val isClosing = report.views.isEmpty()
            if (isClosing) sent -= isPrivate else sent[isPrivate] = report
            commands.reportTabs(isPrivate, report.views, report.current, report.isFocused, isClosing)
        }
    }

    /** The engine knows of nothing any more, as it stopped. */
    fun forget() = sent.clear()

    private fun reportOf(state: TabsState, isPrivate: Boolean): TabReport {
        // NB: The pages of web applications have windows of their own, but to extensions they are tabs like the others.
        val tabs = state.tabs.filter { it.isPrivate == isPrivate }
        val current = tabs.indexOfFirst { it.id == lastSelected[isPrivate] }.coerceAtLeast(0)
        return TabReport(
            views = tabs.map(Tab::viewId),
            current = current.takeIf { tabs.isNotEmpty() },
            isFocused = state.selected?.isPrivate == isPrivate,
        )
    }
}
