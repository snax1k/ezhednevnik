package com.snax1k.chekki.ui

import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.platform.app.InstrumentationRegistry

/** Нажатия через Android Accessibility, чтобы UI-тесты работали на API 37. */
internal class VisibleUi {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val automation = instrumentation.uiAutomation
    private val context = instrumentation.targetContext

    fun click(id: Int) = click(context.getString(id))

    fun click(label: String) = perform(label, long = false)

    fun longClick(label: String) = perform(label, long = true)

    private fun perform(label: String, long: Boolean) {
        val action = if (long) AccessibilityNodeInfo.ACTION_LONG_CLICK else AccessibilityNodeInfo.ACTION_CLICK
        await(if (long) "Удержание «$label»" else "Нажатие «$label»") {
            matching(label) { node ->
                generateSequence(node) { it.parent }
                    .firstOrNull { it.isEnabled && it.actionList.any { item -> item.id == action } }
                    ?.performAction(action) == true
            } != null
        }
    }

    fun requireDisabled(label: String) {
        await("Недоступно «$label»") {
            root()?.find { node ->
                node.isVisibleToUser && !node.isEnabled &&
                    (node.text?.contains(label, ignoreCase = true) == true ||
                        node.contentDescription?.contains(label, ignoreCase = true) == true)
            } != null
        }
    }

    fun requireText(id: Int) = requireText(context.getString(id))

    fun requireText(label: String) {
        await("Виден текст «$label»") { matching(label) != null }
    }

    fun waitForWindow() {
        automation.waitForIdle(200, 5_000)
    }

    fun revealText(label: String) {
        for (page in 0..5) {
            if (matching(label) != null) return
            val scroller = root()?.find { node ->
                node.isVisibleToUser && node.isScrollable && node.actionList.any {
                    it.id == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
                }
            } ?: break
            if (!scroller.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)) break
            SystemClock.sleep(250)
        }
        requireText(label)
    }

    fun requireSelected(id: Int) {
        val label = context.getString(id)
        await("Выбрано «$label»") {
            matching(label) { node ->
                generateSequence(node) { it.parent }.any { it.isSelected || it.isChecked }
            } != null
        }
    }

    fun await(description: String, condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + 5_000
        do {
            if (condition()) return
            SystemClock.sleep(50)
        } while (SystemClock.uptimeMillis() < deadline)
        throw AssertionError(description)
    }

    private fun root(): AccessibilityNodeInfo? =
        automation.rootInActiveWindow?.takeIf { it.packageName == context.packageName }

    private fun matching(
        label: String,
        accept: (AccessibilityNodeInfo) -> Boolean = { true }
    ): AccessibilityNodeInfo? = root()?.find { node ->
        node.isVisibleToUser &&
            (node.text?.toString() == label || node.contentDescription?.toString() == label) &&
            accept(node)
    }

    private fun AccessibilityNodeInfo.find(
        predicate: (AccessibilityNodeInfo) -> Boolean
    ): AccessibilityNodeInfo? {
        if (predicate(this)) return this
        for (index in 0 until childCount) {
            getChild(index)?.find(predicate)?.let { return it }
        }
        return null
    }
}
