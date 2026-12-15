package com.dpadwarrior.betterkeynav

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.dpadwarrior.betterkeynav.accessibility.AppFilterMode
import com.dpadwarrior.betterkeynav.accessibility.OverlayColor
import com.dpadwarrior.betterkeynav.accessibility.OverlayStyle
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
import org.junit.Assert.assertNull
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
    fun `overlay look defaults to the theme color, solid, and is saved`() = runBlocking {
        assertEquals(OverlayStyle(OverlayColor.THEME, 100), preferences.overlayStyle.first())

        preferences.setOverlayColor(OverlayColor.RED)
        preferences.setOverlayOpacity(5)

        assertEquals(OverlayStyle(OverlayColor.RED, OverlayStyle.MIN_OPACITY), preferences.overlayStyle.first())
    }
}
