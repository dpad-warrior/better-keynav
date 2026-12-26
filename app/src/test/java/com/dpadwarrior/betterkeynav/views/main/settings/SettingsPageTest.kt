package com.dpadwarrior.betterkeynav.views.main.settings

import android.view.KeyEvent
import com.dpadwarrior.betterkeynav.shizuku.ShizukuState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsPageTest {

    private val home = HomeGroup.entries.flatMap { it.stops }

    @Test
    fun `every setting and every page can be reached, in one place only`() {
        val listed = home + SettingsPage.entries.flatMap { it.stops }
        assertEquals("listed twice", listed.distinct(), listed)
        val onTop = setOf(FocusStop.SETUP_APP_INFO, FocusStop.SETUP_ACCESSIBILITY, FocusStop.MASTER_SWITCH)
        assertEquals("missing", FocusStop.entries.toSet() - onTop, listed.toSet())
        for (page in SettingsPage.entries) assertTrue("$page has no link", page.homeStop in home)
    }

    @Test
    fun `the key on the main screen is one of that page's`() {
        for (page in SettingsPage.entries) page.key?.let { assertTrue("$page", it.stop in page.stops) }
    }

    @Test
    fun `every key can be set from a page, whatever Shizuku is up to`() {
        for (target in KeyBindingTarget.entries) {
            assertEquals("$target", 1, SettingsPage.entries.count { target.stop in it.stops })
        }
        for (shizuku in ShizukuState.entries) {
            val state = SettingsState(shizukuState = shizuku)
            assertTrue(SettingsPage.DPAD.stops.any { state.shows(it) })
        }
        assertFalse(SettingsState(shizukuState = ShizukuState.UNAVAILABLE).shows(FocusStop.DPAD_UP))
        assertFalse(SettingsState(shizukuState = ShizukuState.READY).shows(FocusStop.SHIZUKU_STATUS))
    }

    @Test
    fun `a page says when one of its keys is used twice`() {
        val state = SettingsState(pointerKeyCode = KeyEvent.KEYCODE_0, openNotifications = KeyEvent.KEYCODE_0)
            .let { it.copy(conflicts = KeyConflicts.find(it.keyBindings)) }
        assertEquals(
            listOf(SettingsPage.POINTER, SettingsPage.SHORTCUTS),
            SettingsPage.entries.filter { it.hasConflict(state) },
        )
    }
}
