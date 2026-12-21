package io.github.leonardroepcke.fallow.android

import android.content.Context
import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import io.github.leonardroepcke.fallow.R
import io.github.leonardroepcke.fallow.core.GuardWords
import io.github.leonardroepcke.fallow.core.PageText
import io.github.leonardroepcke.fallow.core.Screen
import io.github.leonardroepcke.fallow.core.ScreenNode
import io.github.leonardroepcke.fallow.core.Section
import io.github.leonardroepcke.fallow.core.SectionLookup
import io.github.leonardroepcke.fallow.core.addressBarOf
import io.github.leonardroepcke.fallow.core.addressInDescription
import io.github.leonardroepcke.fallow.core.fillsScreen
import io.github.leonardroepcke.fallow.core.parseDomain
import io.github.leonardroepcke.fallow.core.sectionLookup
import io.github.leonardroepcke.fallow.core.sectionOfAddress
import io.github.leonardroepcke.fallow.core.showsReelTree

private const val maxNodes = 150
private const val maxDepth = 14
private const val webView = "android.webkit.WebView"

data class PageContent(val site: String? = null, val section: Section? = null)

fun readPage(packageName: String, root: AccessibilityNodeInfo, previous: Screen?): PageContent {
    val bar = addressBarOf(packageName)
    if (bar == null) {
        val lookup = sectionLookup(packageName) ?: return PageContent()
        return PageContent(section = lookup.section.takeIf { showsSection(root, lookup) })
    }
    val field = findById(root, bar.viewIds) ?: findByTag(root, bar.composeTags)
        ?: return PageContent(previous?.site, previous?.section)
    if (field.isFocused || field.isShowingHintText) return PageContent()
    val address = field.text?.toString()?.takeIf { it.isNotBlank() }
        ?: field.contentDescription?.toString()?.let(::addressInDescription)
        ?: return PageContent()
    return PageContent(parseDomain(address), sectionOfAddress(address))
}

fun readTexts(root: AccessibilityNodeInfo): List<PageText> {
    val texts = ArrayList<PageText>()
    val queue = ArrayDeque(listOf(root to false))
    var visited = 0
    while (queue.isNotEmpty() && visited < maxNodes * 2) {
        val (node, isInRow) = queue.removeFirst()
        visited++
        val isInteractive = isInRow || node.isClickable || node.isCheckable
        listOfNotNull(node.text, node.contentDescription).mapTo(texts) {
            PageText(it.toString(), isInteractive, node.viewIdResourceName)
        }
        childrenOf(node).mapTo(queue) { it to isInteractive }
    }
    return texts
}

fun guardWords(context: Context): GuardWords {
    val installers = listOf("com.google.android.packageinstaller", "com.android.packageinstaller")
    val uninstallNames = listOf(
        "uninstall_application_text",
        "uninstall_application_text_all_users",
        "uninstall_application_text_current_user",
        "uninstall_update_text",
    )
    return GuardWords(
        appLabel = context.getString(R.string.app_name),
        serviceDescription = context.getString(R.string.guard_description).take(60),
        adminDescription = context.getString(R.string.admin_description),
        uninstall = installers.flatMap { foreignTexts(context, it, uninstallNames) }.toSet(),
        forceStop = foreignTexts(context, "com.android.settings", listOf("force_stop")).toSet(),
    )
}

private fun foreignTexts(context: Context, packageName: String, names: List<String>): List<String> {
    val resources = runCatching { context.packageManager.getResourcesForApplication(packageName) }.getOrNull()
        ?: return emptyList()
    return names.mapNotNull { name ->
        val id = resources.getIdentifier(name, "string", packageName)
        runCatching { resources.getString(id) }.getOrNull()
    }
}

private fun childrenOf(node: AccessibilityNodeInfo): List<AccessibilityNodeInfo> =
    (0 until node.childCount).mapNotNull { node.getChild(it) }

private fun findById(root: AccessibilityNodeInfo, viewIds: List<String>): AccessibilityNodeInfo? =
    viewIds.firstNotNullOfOrNull { root.findAccessibilityNodeInfosByViewId(it).firstOrNull() }

private fun findByTag(root: AccessibilityNodeInfo, tags: List<String>): AccessibilityNodeInfo? {
    if (tags.isEmpty()) return null
    val queue = ArrayDeque(listOf(root))
    var visited = 0
    while (queue.isNotEmpty() && visited < maxNodes) {
        val node = queue.removeFirst()
        visited++
        if (node.viewIdResourceName in tags) return node
        if (node.className != webView) queue += childrenOf(node)
    }
    return null
}

private fun showsSection(root: AccessibilityNodeInfo, lookup: SectionLookup): Boolean {
    val frame = Rect().also(root::getBoundsInScreen)
    val isPlayerShown = lookup.viewIds.any { id ->
        root.findAccessibilityNodeInfosByViewId(id).any { fillsScreen(snapshot(it, frame, emptyList())) }
    }
    if (isPlayerShown) return true
    val isLabelShown = lookup.labels.any { label ->
        root.findAccessibilityNodeInfosByText(label).any { it.isVisibleToUser }
    }
    return isLabelShown || (lookup.needsTree && showsReelTree(tree(root, frame, 0, intArrayOf(maxNodes))))
}

private fun tree(node: AccessibilityNodeInfo, frame: Rect, depth: Int, budget: IntArray): ScreenNode {
    budget[0]--
    if (depth >= maxDepth) return snapshot(node, frame, emptyList())
    val children = (0 until node.childCount).mapNotNull { i ->
        if (budget[0] > 0) node.getChild(i)?.let { tree(it, frame, depth + 1, budget) } else null
    }
    return snapshot(node, frame, children)
}

private fun snapshot(node: AccessibilityNodeInfo, frame: Rect, children: List<ScreenNode>): ScreenNode {
    val bounds = Rect().also(node::getBoundsInScreen)
    if (!bounds.intersect(frame)) bounds.setEmpty()
    return ScreenNode(
        description = node.contentDescription?.toString(),
        className = node.className?.toString(),
        width = bounds.width().toFloat() / frame.width().coerceAtLeast(1),
        height = bounds.height().toFloat() / frame.height().coerceAtLeast(1),
        visible = node.isVisibleToUser,
        selected = node.isSelected,
        scrollable = node.isScrollable,
        longClickable = node.isLongClickable,
        children = children,
    )
}
