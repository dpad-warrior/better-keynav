package com.dpadwarrior.betterkeynav

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.preferencesOf
import com.dpadwarrior.betterkeynav.accessibility.AppFilterMode
import com.dpadwarrior.betterkeynav.accessibility.QuickJumpHintStyle
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AppPreferencesTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val scope = CoroutineScope(Dispatchers.IO + Job())
    private val preferences by lazy {
        AppPreferences(
            PreferenceDataStoreFactory.create(scope = scope) { File(folder.root, "test.preferences_pb") }
        )
    }

    @After
    fun tearDown() = scope.cancel()

    @Test
    fun `settings are saved, and a binding can be cleared`() = runBlocking {
        assertEquals(true, preferences.isAppEnabled.first())
        assertNull(preferences.quickJumpKeyCode.first())

        preferences.setAppEnabled(false)
        preferences.setQuickJumpKeyCode(41)
        preferences.setQuickJumpHintStyle(QuickJumpHintStyle.LETTERS)
        preferences.setTouchLockAppFilterMode(AppFilterMode.ONLY_SELECTED)
        preferences.setTouchLockAppList(setOf("com.example.app"))

        assertEquals(false, preferences.isAppEnabled.first())
        assertEquals(41, preferences.quickJumpKeyCode.first())
        assertEquals(QuickJumpHintStyle.LETTERS, preferences.quickJumpHintStyle.first())
        assertEquals(AppFilterMode.ONLY_SELECTED, preferences.touchLockAppFilterMode.first())
        assertEquals(setOf("com.example.app"), preferences.touchLockAppList.first())

        preferences.setQuickJumpKeyCode(null)
        assertNull(preferences.quickJumpKeyCode.first())
    }

    @Test
    fun `the heads-up key and the clear modifier start unbound, and can be set and cleared`() = runBlocking {
        assertNull(preferences.dismissHeadsUpKeyCode.first())
        assertNull(preferences.clearModifierKeyCode.first())

        preferences.setDismissHeadsUpKeyCode(36)
        preferences.setClearModifierKeyCode(59)
        assertEquals(36, preferences.dismissHeadsUpKeyCode.first())
        assertEquals(59, preferences.clearModifierKeyCode.first())

        preferences.setDismissHeadsUpKeyCode(null)
        preferences.setClearModifierKeyCode(null)
        assertNull(preferences.dismissHeadsUpKeyCode.first())
        assertNull(preferences.clearModifierKeyCode.first())
    }

    @Test
    fun `the touch dots show until switched off`() = runBlocking {
        assertEquals(true, preferences.showGestureCue.first())

        preferences.setShowGestureCue(false)

        assertEquals(false, preferences.showGestureCue.first())
    }

    @Test
    fun `the removed Open quick settings binding is deleted and other settings are kept`() = runBlocking {
        val oldKey = intPreferencesKey("open_quick_settings_key_code")
        val otherKey = intPreferencesKey("quick_jump_key_code")

        val migrated = RemoveOpenQuickSettingsBinding.migrate(preferencesOf(oldKey to 5, otherKey to 41))

        assertFalse(oldKey in migrated)
        assertEquals(41, migrated[otherKey])
    }

    @Test
    fun `the Open quick settings migration only runs when the key is present`() = runBlocking {
        val oldKey = intPreferencesKey("open_quick_settings_key_code")
        assertFalse(RemoveOpenQuickSettingsBinding.shouldMigrate(preferencesOf(intPreferencesKey("other") to 1)))
        assertTrue(RemoveOpenQuickSettingsBinding.shouldMigrate(preferencesOf(oldKey to 5)))
    }
}
