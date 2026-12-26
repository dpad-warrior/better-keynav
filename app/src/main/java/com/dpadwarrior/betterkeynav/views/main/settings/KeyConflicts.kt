package com.dpadwarrior.betterkeynav.views.main.settings

import com.dpadwarrior.betterkeynav.accessibility.SwipeTrigger

/**
 * Finds keys bound to more than one action. Pure, so the ViewModel, the rows and the binding
 * dialog all share one definition of what a conflict is.
 */
object KeyConflicts {

    private val LONG_PRESS_TARGETS = listOf(KeyBindingTarget.TOUCH_LOCK, KeyBindingTarget.SWIPE_MODE)

    private val MODIFIER_TARGETS = listOf(
        KeyBindingTarget.CLICK_MODIFIER,
        KeyBindingTarget.SWIPE_MODIFIER,
        KeyBindingTarget.CLEAR_MODIFIER
    )

    private val SWIPE_KEY_TARGETS = listOf(
        KeyBindingTarget.SWIPE_UP,
        KeyBindingTarget.SWIPE_DOWN,
        KeyBindingTarget.SWIPE_LEFT,
        KeyBindingTarget.SWIPE_RIGHT
    )

    /**
     * [bindings] with the targets [trigger] leaves inactive set to unbound: the swipe modifier
     * under DEDICATED, the four swipe keys under MODIFIER. They stay saved, but an inactive
     * binding does nothing, so it can't clash with anything.
     */
    fun activeBindings(
        bindings: Map<KeyBindingTarget, Int?>,
        trigger: SwipeTrigger
    ): Map<KeyBindingTarget, Int?> {
        val inactive = inactiveTargets(trigger)
        return bindings.mapValues { (target, keyCode) -> if (target in inactive) null else keyCode }
    }

    /** The targets [trigger] leaves inactive (and hidden), see [activeBindings]. */
    fun inactiveTargets(trigger: SwipeTrigger): List<KeyBindingTarget> = when (trigger) {
        SwipeTrigger.DEDICATED -> listOf(KeyBindingTarget.SWIPE_MODIFIER)
        SwipeTrigger.MODIFIER -> SWIPE_KEY_TARGETS
    }

    /**
     * Every target other than [except] that [keyCode] is bound to and that would clash with
     * [except], in [KeyBindingTarget] order.
     *
     * Touch lock and Switch gesture mode never clash with other bindings: they only act on a long
     * press, and the pipeline replays a short press through the normal path
     * (KeyPipeline.replayShortPress), so e.g. Quick Jump and Touch lock on the same key both
     * work. They do clash with each other, as both claim the long press.
     *
     * The click, swipe and clear notification modifiers may share a key: the click modifier only
     * acts during Quick Jump, which returns before heads-up handling and gesture handling. Any of
     * them clashes with any other binding.
     */
    fun ownersOf(
        keyCode: Int,
        bindings: Map<KeyBindingTarget, Int?>,
        except: KeyBindingTarget? = null
    ): List<KeyBindingTarget> {
        if (except in LONG_PRESS_TARGETS) {
            return LONG_PRESS_TARGETS.filter { it != except && bindings[it] == keyCode }
        }
        return KeyBindingTarget.entries.filter {
            it != except && it !in LONG_PRESS_TARGETS && bindings[it] == keyCode &&
                !(it in MODIFIER_TARGETS && except in MODIFIER_TARGETS)
        }
    }

    /** Each target whose key is also bound elsewhere, mapped to the first of those other targets. */
    fun find(bindings: Map<KeyBindingTarget, Int?>): Map<KeyBindingTarget, KeyBindingTarget> =
        KeyBindingTarget.entries.mapNotNull { target ->
            val keyCode = bindings[target] ?: return@mapNotNull null
            ownersOf(keyCode, bindings, except = target).firstOrNull()?.let { target to it }
        }.toMap()
}
