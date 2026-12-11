package com.dpadwarrior.betterkeynav.accessibility.hints

import android.graphics.Rect

fun Rect.toHintBounds() = HintBounds(left, top, right, bottom)

fun HintBounds.toRect() = Rect(left, top, right, bottom)
