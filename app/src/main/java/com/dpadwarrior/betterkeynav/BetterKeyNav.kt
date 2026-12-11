package com.dpadwarrior.betterkeynav

import android.app.Application
import com.dpadwarrior.betterkeynav.shizuku.ShizukuKeyInjector

class BetterKeyNav : Application() {
    val preferences: AppPreferences by lazy { AppPreferences(this) }
    val shizukuKeyInjector: ShizukuKeyInjector by lazy { ShizukuKeyInjector() }
}
