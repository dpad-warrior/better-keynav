package com.dpadwarrior.betterkeynav.views.main.settings

import com.dpadwarrior.betterkeynav.accessibility.HoldKey

/**
 * Finds keys bound to more than one action. Pure, so the ViewModel, the rows and the binding
 * dialog all share one definition of what a conflict is.
 */
object KeyConflicts {

    /**
     * Every target other than [except] whose key would clash with binding [keyCode] to [except],
     * in [KeyBindingTarget] order. Pressing and holding a key ([HoldKey]) are two different keys.
     */
    fun ownersOf(
        keyCode: Int,
        bindings: Map<KeyBindingTarget, Int?>,
        except: KeyBindingTarget? = null
    ): List<KeyBindingTarget> =
        KeyBindingTarget.entries.filter { target ->
            val other = bindings[target]
            target != except && other != null && clashes(target, other, except, keyCode)
        }

    private fun clashes(a: KeyBindingTarget, keyA: Int, b: KeyBindingTarget?, keyB: Int): Boolean {
        if (HoldKey.keyCodeOf(keyA) != HoldKey.keyCodeOf(keyB)) return false
        val aIsHeld = isHeld(a, keyA)
        if (aIsHeld == isHeld(b, keyB)) return true
        val held = if (aIsHeld) a else b
        val pressed = if (aIsHeld) b else a
        // Touch lock leaves every press alone, but the gesture key alone is held on purpose, to
        // type on the grid meanwhile. The others leave alone only what happens at a press: an
        // arrow or OK can't wait to see whether it's being held.
        if (held == KeyBindingTarget.TOUCH_LOCK) return pressed == KeyBindingTarget.GESTURE
        return pressed != null && !pressed.canBeHeld
    }

    /** Touch lock only ever acts on a hold, so its key is stored without saying so. */
    private fun isHeld(target: KeyBindingTarget?, keyCode: Int): Boolean =
        target == KeyBindingTarget.TOUCH_LOCK || HoldKey.isHold(keyCode)

    /** Each target whose key is also bound elsewhere, mapped to the first of those other targets. */
    fun find(bindings: Map<KeyBindingTarget, Int?>): Map<KeyBindingTarget, KeyBindingTarget> =
        KeyBindingTarget.entries.mapNotNull { target ->
            val keyCode = bindings[target] ?: return@mapNotNull null
            ownersOf(keyCode, bindings, except = target).firstOrNull()?.let { target to it }
        }.toMap()
}
