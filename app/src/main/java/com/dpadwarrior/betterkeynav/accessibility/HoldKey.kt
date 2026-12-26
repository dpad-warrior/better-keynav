package com.dpadwarrior.betterkeynav.accessibility

/**
 * Holding a key is a key of its own, so one key can do two things. It's stored and compared as a
 * key code with an extra bit, far above any that Android uses.
 */
object HoldKey {
    private const val HOLD = 1 shl 16

    fun of(keyCode: Int): Int = keyCode or HOLD
    fun isHold(binding: Int): Boolean = binding and HOLD != 0

    /** The physical key of a binding, held or not. */
    fun keyCodeOf(binding: Int): Int = binding and HOLD.inv()
}

/** [key] as its held self for the pipeline. It types nothing: only a binding can want it. */
internal class HeldKeyInput(private val key: KeyInput) : KeyInput by key {
    override val keyCode = HoldKey.of(key.keyCode)
    override val unicodeChar = 0
    override fun getUnicodeChar(metaState: Int) = 0
    override fun copy(): KeyInput = HeldKeyInput(key.copy())
}
