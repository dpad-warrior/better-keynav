package com.dpadwarrior.betterkeynav.accessibility.pointer

/** How fast the pointer goes overall: [factor] times [PointerAcceleration]'s speeds. */
enum class PointerSpeed(val factor: Float) {
    VERY_SLOW(0.5f),
    SLOW(0.75f),
    NORMAL(1f),
    FAST(1.4f),
    VERY_FAST(1.9f),
}

/**
 * How the pointer speeds up while an arrow is held: from [slowest] to [fastest], in screen widths
 * per second (the shorter side), over [rampMs].
 */
enum class PointerAcceleration(val slowest: Float, val fastest: Float, val rampMs: Long) {
    /** The same speed all along. */
    OFF(0.7f, 0.7f, 1),
    LOW(0.4f, 1.1f, 1_200),
    NORMAL(0.25f, 1.5f, 900),
    HIGH(0.25f, 2.4f, 600),
}
