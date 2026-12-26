package com.dpadwarrior.betterkeynav.accessibility

/**
 * Where focus goes back after a swipe. A dispatched touch puts the app in touch mode, which takes
 * focus from views that aren't focusable in touch mode (e.g. a list row) and often hands it to the
 * list itself, so the D-pad would then scroll the list instead of moving between rows.
 */
object FocusRestore {

    /**
     * The deepest visible focusable node under [node] whose bounds contain ([x], [y]), so a row
     * wins over the list holding it. Null if there's none.
     */
    fun focusableAt(node: ScreenNode, x: Int, y: Int): ScreenNode? {
        if (!node.isVisibleToUser || !node.boundsInScreen().contains(x, y)) return null
        for (i in node.childCount - 1 downTo 0) {
            val found = node.child(i)?.let { focusableAt(it, x, y) }
            if (found != null) return found
        }
        return node.takeIf { it.isFocusable }
    }

    /**
     * The element a gesture acts on. The app applies our focus restore a moment late, so right
     * after one the reported focus can still be null, or the list that touch mode handed focus to.
     * Then the restored element is the real focus. A [focused] that doesn't strictly contain
     * [lastRestored] (a D-pad move since, say) is the app's own choice and wins.
     */
    fun gestureTarget(focused: GestureBounds?, lastRestored: GestureBounds?): GestureBounds? {
        if (lastRestored == null) return focused
        if (focused == null) return lastRestored
        val containsRestored = focused.left <= lastRestored.left && focused.top <= lastRestored.top &&
            focused.right >= lastRestored.right && focused.bottom >= lastRestored.bottom
        return if (containsRestored && focused != lastRestored) lastRestored else focused
    }
}
