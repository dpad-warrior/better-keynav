package com.dpadwarrior.betterkeynav

import android.view.KeyEvent
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.dpadwarrior.betterkeynav.accessibility.AppFilterMode
import com.dpadwarrior.betterkeynav.accessibility.HintAction
import com.dpadwarrior.betterkeynav.accessibility.HintHoldAction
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
    fun `hint actions and overlay look default to today's behaviour and are saved`() = runBlocking {
        assertEquals(HintAction.FOCUS, preferences.hintTapAction.first())
        assertEquals(HintHoldAction.LONG_PRESS, preferences.hintHoldAction.first())
        assertEquals(OverlayStyle(OverlayColor.THEME, 100), preferences.overlayStyle.first())

        preferences.setHintTapAction(HintAction.CLICK)
        preferences.setHintHoldAction(HintHoldAction.OPPOSITE)
        preferences.setOverlayColor(OverlayColor.RED)
        preferences.setOverlayOpacity(5)

        assertEquals(HintAction.CLICK, preferences.hintTapAction.first())
        assertEquals(HintHoldAction.OPPOSITE, preferences.hintHoldAction.first())
        assertEquals(OverlayStyle(OverlayColor.RED, OverlayStyle.MIN_OPACITY), preferences.overlayStyle.first())
    }

    @Test
    fun `real touch is off until apps are picked`() = runBlocking {
        assertEquals(AppFilterMode.ONLY_SELECTED, preferences.simulatedTapAppFilterMode.first())
        assertEquals(emptySet<String>(), preferences.simulatedTapAppList.first())

        preferences.setSimulatedTapAppList(setOf("org.telegram.messenger"))

        assertEquals(setOf("org.telegram.messenger"), preferences.simulatedTapAppList.first())
    }

    @Test
    fun `OK touch starts on the D-pad center with no apps, and the key can be cleared`() = runBlocking {
        assertEquals(KeyEvent.KEYCODE_DPAD_CENTER, preferences.okKeyCode.first())
        assertEquals(AppFilterMode.ONLY_SELECTED, preferences.okTouchAppFilterMode.first())
        assertEquals(emptySet<String>(), preferences.okTouchAppList.first())

        preferences.setOkKeyCode(null)
        preferences.setOkTouchAppList(setOf("com.example.app"))

        assertNull(preferences.okKeyCode.first())
        assertEquals(setOf("com.example.app"), preferences.okTouchAppList.first())
    }

    @Test
    fun `the gesture grid closes after a gesture unless told to stay open`() = runBlocking {
        assertFalse(preferences.isGestureKeepOpen.first())
        preferences.setGestureKeepOpen(true)
        assertTrue(preferences.isGestureKeepOpen.first())
    }
}
