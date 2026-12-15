package com.dpadwarrior.betterkeynav.views.main.settings

/**
 * Finds keys bound to more than one action. Pure, so the ViewModel, the rows and the binding
 * dialog all share one definition of what a conflict is.
 */
object KeyConflicts {

    /**
     * Every target other than [except] that [keyCode] is bound to and that would clash with
     * [except], in [KeyBindingTarget] order.
     *
     * Touch lock clashes only with the gesture grid: it only acts on a long press, and the
     * service replays a short press through the normal pipeline (KeyPipeline.replayShortPress),
     * so e.g. Quick Jump and Touch lock on the same key both work. The gesture key is held on
     * purpose, which would toggle the lock every time.
     */
    fun ownersOf(
        keyCode: Int,
        bindings: Map<KeyBindingTarget, Int?>,
        except: KeyBindingTarget? = null
    ): List<KeyBindingTarget> =
        KeyBindingTarget.entries.filter {
            it != except && bindings[it] == keyCode && clashes(it, except)
        }

    private fun clashes(a: KeyBindingTarget, b: KeyBindingTarget?): Boolean {
        val lock = KeyBindingTarget.TOUCH_LOCK
        if (a != lock && b != lock) return true
        return a == KeyBindingTarget.GESTURE || b == KeyBindingTarget.GESTURE
    }

    /** Each target whose key is also bound elsewhere, mapped to the first of those other targets. */
    fun find(bindings: Map<KeyBindingTarget, Int?>): Map<KeyBindingTarget, KeyBindingTarget> =
        KeyBindingTarget.entries.mapNotNull { target ->
            val keyCode = bindings[target] ?: return@mapNotNull null
            ownersOf(keyCode, bindings, except = target).firstOrNull()?.let { target to it }
        }.toMap()
}
