// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.pages

import io.github.joynix28.browser.engine.Engine
import io.github.joynix28.browser.engine.EngineEvent
import io.github.joynix28.browser.engine.PageNode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onSubscription
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** All text of a page, in the order in which a screen reader comes across it. */
object PageText {
    private const val TIMEOUT_IN_MILLISECONDS = 10_000L
    private val textRoles = setOf("text", "statictext", "text leaf", "#text")
    private val spaces = Regex("""[ \t\n\r]+""")

    suspend fun of(engine: Engine, viewId: Long): String? {
        val tree = withTimeoutOrNull(TIMEOUT_IN_MILLISECONDS) {
            engine.events
                .onSubscription { engine.commands.requestAccessibilityTree(viewId) }
                .filterIsInstance<EngineEvent.AccessibilityTree>()
                .first { it.viewId == viewId }
        } ?: return null
        return withContext(Dispatchers.Default) { from(tree.nodes) }.ifEmpty { null }
    }

    /** Text in the same line stays there, and everything else gets a line of its own. */
    fun from(nodes: List<PageNode>): String {
        val byId = nodes.associateBy(PageNode::id)
        val children = nodes.flatMapTo(HashSet()) { it.children }
        val lines = mutableListOf(StringBuilder())
        fun visit(node: PageNode) {
            if (node.role.lowercase() in textRoles) {
                lines.last().append(node.name.replace(spaces, " "))
                return
            }
            val isBlock = !node.display.startsWith("inline")
            if (isBlock && lines.last().isNotEmpty()) lines += StringBuilder()
            node.children.forEach { id -> byId[id]?.let(::visit) }
            if (isBlock && lines.last().isNotEmpty()) lines += StringBuilder()
        }
        nodes.filter { it.id !in children }.forEach(::visit)
        return lines.map { it.trim().toString() }.filter(String::isNotEmpty).joinToString("\n")
    }
}
