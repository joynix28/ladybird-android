// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.ui.page

import android.graphics.Rect
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction
import android.view.accessibility.AccessibilityNodeProvider
import io.github.joynix28.browser.engine.EngineCommands
import io.github.joynix28.browser.engine.PageNode

/**
 * Tells the services of accessibility, such as a screen reader, what is on a page.
 *
 * The engine only makes its tree of the page once someone asks for it, so this asks while such a service runs.
 */
class PageAccessibility(private val view: PageView, private val commands: EngineCommands) : AccessibilityNodeProvider() {
    private val manager = view.context.getSystemService(AccessibilityManager::class.java)
    private var nodes: List<PageNode> = emptyList()
    private var idsOfVirtualViews = mapOf<Long, Int>()
    private var focusedVirtualView = HOST_VIEW_ID
    private var hoveredVirtualView = HOST_VIEW_ID

    var viewId: Long? = null
        set(value) {
            field = value
            setNodes(emptyList())
            requestNodes()
        }

    fun requestNodes() {
        if (manager.isEnabled) {
            viewId?.let(commands::requestAccessibilityTree)
        } else {
            // A service that starts later must not read what the page was before, so it makes this ask again.
            setNodes(emptyList())
        }
    }

    private val request = Runnable(::requestNodes)

    /** How often the page has to be where it was before, until it counts as at rest. */
    private var checksLeft = 0

    /** Asks where everything is until the page rests, as the engine tells neither that it moves nor that it stopped. */
    fun followMovement() {
        // A service that starts later must not read where everything was before.
        if (!manager.isEnabled) return setNodes(emptyList())
        checksLeft = CHECKS_AT_REST
        view.removeCallbacks(request)
        view.postDelayed(request, CHECK_INTERVAL_IN_MILLISECONDS)
    }

    fun setNodes(nodes: List<PageNode>) {
        if (checksLeft > 0) {
            checksLeft = if (nodes == this.nodes) checksLeft - 1 else CHECKS_AT_REST
            view.removeCallbacks(request)
            if (checksLeft > 0) view.postDelayed(request, CHECK_INTERVAL_IN_MILLISECONDS)
        }
        this.nodes = nodes
        // The services know a part of a view by an index, and the engine numbers its nodes with more digits than fit.
        idsOfVirtualViews = nodes.withIndex().associate { (index, node) -> node.id to index }
        if (!manager.isEnabled) return
        val event = AccessibilityEvent(AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED)
        event.contentChangeTypes = AccessibilityEvent.CONTENT_CHANGE_TYPE_SUBTREE
        event.packageName = view.context.packageName
        event.setSource(view)
        view.parent?.requestSendAccessibilityEvent(view, event)
    }

    override fun createAccessibilityNodeInfo(virtualViewId: Int): AccessibilityNodeInfo? {
        if (virtualViewId == HOST_VIEW_ID) {
            val info = AccessibilityNodeInfo(view)
            view.onInitializeAccessibilityNodeInfo(info)
            info.className = "android.webkit.WebView"
            if (nodes.isEmpty()) requestNodes() else info.addChild(view, 0)
            return info
        }
        val node = nodes.getOrNull(virtualViewId) ?: return null
        return describe(node, virtualViewId)
    }

    private fun describe(node: PageNode, virtualViewId: Int) = AccessibilityNodeInfo(view, virtualViewId).apply {
        packageName = view.context.packageName
        className = classNameOf(node)
        val parent = idsOfVirtualViews[node.parentId]
        if (parent == null) setParent(view) else setParent(view, parent)
        node.children.mapNotNull(idsOfVirtualViews::get).forEach { addChild(view, it) }

        val bounds = boundsOnScreen(node)
        setBoundsInScreen(bounds)
        val visible = Rect().also(view::getGlobalVisibleRect)
        isVisibleToUser = !bounds.isEmpty && Rect.intersects(bounds, visible)

        // The text of an element is in the nodes below it, which the services read by themselves.
        if (node.role == TEXT) text = node.name else if (node.name.isNotEmpty()) contentDescription = node.name
        if (node.value.isNotEmpty()) text = node.value
        if (node.description.isNotEmpty()) tooltipText = node.description
        isHeading = node.role == "heading"
        isEnabled = !node.isDisabled
        isSelected = node.isSelected
        isPassword = node.role == "textbox" && node.value.isNotEmpty() && node.value.all { it == '\u2022' }
        isEditable = node.role in editableRoles
        if (node.checked != 0) {
            isCheckable = true
            @Suppress("DEPRECATION")
            isChecked = node.checked == 2
        }
        when (node.expanded) {
            1 -> addAction(AccessibilityAction.ACTION_EXPAND)
            2 -> addAction(AccessibilityAction.ACTION_COLLAPSE)
        }
        isClickable = !node.isDisabled && (node.isClickable || node.role in clickableRoles)
        if (isClickable) addAction(AccessibilityAction.ACTION_CLICK)
        isFocusable = isClickable || isEditable
        isFocused = node.isFocused
        if (isFocusable) addAction(AccessibilityAction.ACTION_FOCUS)
        addAction(AccessibilityAction.ACTION_SHOW_ON_SCREEN)
        isAccessibilityFocused = virtualViewId == focusedVirtualView
        addAction(
            if (isAccessibilityFocused) {
                AccessibilityAction.ACTION_CLEAR_ACCESSIBILITY_FOCUS
            } else {
                AccessibilityAction.ACTION_ACCESSIBILITY_FOCUS
            },
        )
    }

    private fun boundsOnScreen(node: PageNode): Rect {
        val density = view.pixelRatio
        val origin = IntArray(2).also(view::getLocationOnScreen)
        val box = node.box
        return Rect(
            origin[0] + (box.left * density).toInt(),
            origin[1] + (box.top * density).toInt(),
            origin[0] + (box.right * density).toInt(),
            origin[1] + (box.bottom * density).toInt(),
        )
    }

    /** Where a node is in the page area, in CSS pixels. */
    private val PageNode.box: Rect get() = Rect(x, y, x + width, y + height)

    override fun performAction(virtualViewId: Int, action: Int, arguments: Bundle?): Boolean {
        if (virtualViewId == HOST_VIEW_ID) return view.performAccessibilityAction(action, arguments)
        val node = nodes.getOrNull(virtualViewId) ?: return false
        val viewId = viewId ?: return false
        when (action) {
            AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS -> {
                if (focusedVirtualView == virtualViewId) return false
                clearFocus()
                focusedVirtualView = virtualViewId
                commands.performAccessibilityAction(viewId, node.id, "scroll_into_view")
                followMovement()
                view.invalidate()
                sendEvent(virtualViewId, AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUSED)
            }
            AccessibilityNodeInfo.ACTION_CLEAR_ACCESSIBILITY_FOCUS -> {
                if (focusedVirtualView != virtualViewId) return false
                clearFocus()
            }
            AccessibilityNodeInfo.ACTION_CLICK -> {
                commands.performAccessibilityAction(viewId, node.id, "press")
                sendEvent(virtualViewId, AccessibilityEvent.TYPE_VIEW_CLICKED)
            }
            AccessibilityNodeInfo.ACTION_FOCUS -> commands.performAccessibilityAction(viewId, node.id, "focus")
            AccessibilityNodeInfo.ACTION_EXPAND, AccessibilityNodeInfo.ACTION_COLLAPSE ->
                commands.performAccessibilityAction(viewId, node.id, "press")
            AccessibilityAction.ACTION_SHOW_ON_SCREEN.id -> {
                commands.performAccessibilityAction(viewId, node.id, "scroll_into_view")
                followMovement()
            }
            else -> return false
        }
        return true
    }

    private fun clearFocus() {
        val previous = focusedVirtualView
        focusedVirtualView = HOST_VIEW_ID
        if (previous != HOST_VIEW_ID) {
            sendEvent(previous, AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUS_CLEARED)
        }
    }

    override fun findFocus(focus: Int): AccessibilityNodeInfo? = when (focus) {
        AccessibilityNodeInfo.FOCUS_ACCESSIBILITY ->
            if (focusedVirtualView == HOST_VIEW_ID) null else createAccessibilityNodeInfo(focusedVirtualView)
        AccessibilityNodeInfo.FOCUS_INPUT ->
            nodes.indexOfFirst(PageNode::isFocused).takeIf { it >= 0 }?.let(::createAccessibilityNodeInfo)
        else -> null
    }

    /** A screen reader says what is under the finger that explores the screen. */
    fun onHover(event: MotionEvent): Boolean {
        if (!manager.isTouchExplorationEnabled) return false
        val target = when (event.actionMasked) {
            MotionEvent.ACTION_HOVER_ENTER, MotionEvent.ACTION_HOVER_MOVE -> findVirtualView(event.x, event.y)
            MotionEvent.ACTION_HOVER_EXIT -> HOST_VIEW_ID
            else -> return false
        }
        if (target != hoveredVirtualView) {
            val previous = hoveredVirtualView
            hoveredVirtualView = target
            if (target != HOST_VIEW_ID) sendEvent(target, AccessibilityEvent.TYPE_VIEW_HOVER_ENTER)
            if (previous != HOST_VIEW_ID) sendEvent(previous, AccessibilityEvent.TYPE_VIEW_HOVER_EXIT)
        }
        return true
    }

    /** The smallest node at a position that has something to say. */
    private fun findVirtualView(x: Float, y: Float): Int {
        val density = view.pixelRatio
        val pageX = (x / density).toInt()
        val pageY = (y / density).toInt()
        return nodes.withIndex()
            .filter { (_, node) ->
                (node.name.isNotEmpty() || node.role in clickableRoles) && node.box.contains(pageX, pageY)
            }
            .minByOrNull { (_, node) -> node.width.toLong() * node.height }
            ?.index ?: HOST_VIEW_ID
    }

    private fun sendEvent(virtualViewId: Int, type: Int) {
        if (!manager.isEnabled) return
        val node = nodes.getOrNull(virtualViewId) ?: return
        val event = AccessibilityEvent(type)
        event.packageName = view.context.packageName
        event.className = classNameOf(node)
        event.contentDescription = node.name
        event.setSource(view, virtualViewId)
        view.parent?.requestSendAccessibilityEvent(view, event)
    }

    private companion object {
        const val CHECKS_AT_REST = 2
        const val CHECK_INTERVAL_IN_MILLISECONDS = 400L

        const val TEXT = "text leaf"
        val editableRoles = setOf("textbox", "searchbox", "spinbutton")
        val clickableRoles = setOf(
            "button", "link", "checkbox", "radio", "switch", "tab", "menuitem", "menuitemcheckbox", "menuitemradio",
            "option", "combobox", "treeitem",
        ) + editableRoles

        /** The services know what to say of a part of a page by the kind of view that is the closest to it. */
        fun classNameOf(node: PageNode): String = when (node.role) {
            "button" -> "android.widget.Button"
            "checkbox", "menuitemcheckbox" -> "android.widget.CheckBox"
            "radio", "menuitemradio" -> "android.widget.RadioButton"
            "switch" -> "android.widget.Switch"
            "textbox", "searchbox", "spinbutton" -> "android.widget.EditText"
            "combobox" -> "android.widget.Spinner"
            "image", "img" -> "android.widget.Image"
            "slider" -> "android.widget.SeekBar"
            "progressbar" -> "android.widget.ProgressBar"
            "list" -> "android.widget.ListView"
            "table", "grid" -> "android.widget.GridView"
            TEXT -> "android.widget.TextView"
            else -> "android.view.View"
        }
    }
}
