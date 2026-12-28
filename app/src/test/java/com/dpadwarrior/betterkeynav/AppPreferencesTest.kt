package com.dpadwarrior.betterkeynav

import android.view.KeyEvent
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.dpadwarrior.betterkeynav.accessibility.AppFilterMode
import com.dpadwarrior.betterkeynav.accessibility.HintAction
import com.dpadwarrior.betterkeynav.accessibility.HoldKey
import com.dpadwarrior.betterkeynav.accessibility.pointer.PointerAcceleration
import com.dpadwarrior.betterkeynav.accessibility.pointer.PointerSpeed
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

    @Test
    fun `calls pause the keys unless told not to`() = runBlocking {
        assertTrue(preferences.isPausedDuringCalls.first())
        preferences.setPausedDuringCalls(false)
        assertFalse(preferences.isPausedDuringCalls.first())
    }

    @Test
    fun `a backup brings every setting back`() = runBlocking {
        preferences.setAppEnabled(false)
        preferences.setQuickJumpKeyCode(KeyEvent.KEYCODE_STAR)
        preferences.setPointerKeyCode(HoldKey.of(KeyEvent.KEYCODE_POUND))
        preferences.setOkKeyCode(null)
        preferences.setPointerSpeed(PointerSpeed.FAST)
        preferences.setPointerAcceleration(PointerAcceleration.OFF)
        preferences.setPointerEdgeScroll(false)
        preferences.setHintTapAction(HintAction.CLICK)
        preferences.setOverlayColor(OverlayColor.RED)
        preferences.setOverlayOpacity(60)
        preferences.setOkTouchAppList(setOf("com.example.b", "com.example.a"))
        val backup = preferences.export()

        preferences.setAppEnabled(true)
        preferences.setQuickJumpKeyCode(41)
        preferences.setOkKeyCode(23)
        preferences.setGestureKeyCode(KeyEvent.KEYCODE_POUND)
        preferences.setOkTouchAppList(emptySet())

        assertTrue(preferences.restore(backup))
        assertEquals(false, preferences.isAppEnabled.first())
        assertEquals(KeyEvent.KEYCODE_STAR, preferences.quickJumpKeyCode.first())
        assertEquals(HoldKey.of(KeyEvent.KEYCODE_POUND), preferences.pointerKeyCode.first())
        assertEquals(PointerSpeed.FAST, preferences.pointerSpeed.first())
        assertEquals(PointerAcceleration.OFF, preferences.pointerAcceleration.first())
        assertEquals(false, preferences.pointerEdgeScroll.first())
        assertNull("cleared, not back to its default", preferences.okKeyCode.first())
        assertEquals(HintAction.CLICK, preferences.hintTapAction.first())
        assertEquals(OverlayStyle(OverlayColor.RED, 60), preferences.overlayStyle.first())
        assertEquals(setOf("com.example.a", "com.example.b"), preferences.okTouchAppList.first())
        assertNull("not in the backup", preferences.gestureKeyCode.first())
        assertEquals(backup, preferences.export())
    }

    @Test
    fun `a file that isn't a backup changes nothing`() = runBlocking {
        preferences.setQuickJumpKeyCode(41)

        for (text in listOf("", "hello", "quick_jump_key_code=17", "dumbkeynav_backup=x", "\\u12", "\u0000\u0001\uFFFD")) {
            assertFalse(text, preferences.restore(text))
        }

        assertEquals(41, preferences.quickJumpKeyCode.first())
    }

    @Test
    fun `a backup edited by hand keeps what makes sense`() = runBlocking {
        val edited = "\uFEFF# mine\r\ndumbkeynav_backup = 1\r\nquick_jump_key_code = 17\r\n" +
            "gesture_key_code=4\r\npointer_key_code=65540\r\ndpad_up_key_code=65554\r\ntouch_lock_key_code=many\r\noverlay_opacity=900\r\nfrom_the_future=1\r\n" +
            "app_enabled=maybe\r\ntouch_lock_app_list=com.a, com.b,,no spaces allowed\r\n"

        assertTrue(preferences.restore(edited))

        assertEquals(17, preferences.quickJumpKeyCode.first())
        assertNull("Back can't be bound", preferences.gestureKeyCode.first())
        assertNull("nor holding it", preferences.pointerKeyCode.first())
        assertNull("arrows can't be a hold", preferences.dpadUpKeyCode.first())
        assertNull(preferences.touchLockKeyCode.first())
        assertEquals(100, preferences.overlayStyle.first().opacityPercent)
        assertEquals(true, preferences.isAppEnabled.first())
        assertEquals(setOf("com.a", "com.b"), preferences.touchLockAppList.first())
    }
}
