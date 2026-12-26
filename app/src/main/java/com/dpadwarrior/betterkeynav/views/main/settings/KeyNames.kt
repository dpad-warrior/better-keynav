package com.dpadwarrior.betterkeynav.views.main.settings

import android.view.KeyEvent
import com.dpadwarrior.betterkeynav.accessibility.HoldKey

/**
 * Short, human key names for the settings UI ("Alt", "Space", "M") instead of KeyEvent's
 * constant names (ALT_LEFT, SPACE). Only the fallback touches the Android framework, so tests can
 * pass their own [rawName] and run on the plain JVM.
 */
object KeyNames {

    fun of(keyCode: Int, rawName: (Int) -> String = KeyEvent::keyCodeToString): String {
        if (HoldKey.isHold(keyCode)) return "Hold ${of(HoldKey.keyCodeOf(keyCode), rawName)}"
        if (keyCode in KeyEvent.KEYCODE_A..KeyEvent.KEYCODE_Z) {
            return ('A' + (keyCode - KeyEvent.KEYCODE_A)).toString()
        }
        if (keyCode in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9) {
            return ('0' + (keyCode - KeyEvent.KEYCODE_0)).toString()
        }
        if (keyCode in KeyEvent.KEYCODE_NUMPAD_0..KeyEvent.KEYCODE_NUMPAD_9) {
            return "Num ${keyCode - KeyEvent.KEYCODE_NUMPAD_0}"
        }
        return NAMES[keyCode] ?: fromRawName(rawName(keyCode))
    }

    /** "KEYCODE_MEDIA_PLAY_PAUSE" -> "Media play pause"; an unknown code ("300") -> "Key 300". */
    private fun fromRawName(raw: String): String {
        val name = raw.removePrefix("KEYCODE_")
        if (name.all { it.isDigit() }) return "Key $name"
        return name.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }
    }

    private val NAMES = mapOf(
        KeyEvent.KEYCODE_SHIFT_LEFT to "Shift",
        KeyEvent.KEYCODE_SHIFT_RIGHT to "Right Shift",
        KeyEvent.KEYCODE_ALT_LEFT to "Alt",
        KeyEvent.KEYCODE_ALT_RIGHT to "Right Alt",
        KeyEvent.KEYCODE_CTRL_LEFT to "Ctrl",
        KeyEvent.KEYCODE_CTRL_RIGHT to "Right Ctrl",
        KeyEvent.KEYCODE_META_LEFT to "Meta",
        KeyEvent.KEYCODE_META_RIGHT to "Right Meta",
        KeyEvent.KEYCODE_SYM to "Sym",
        KeyEvent.KEYCODE_FUNCTION to "Fn",
        KeyEvent.KEYCODE_CAPS_LOCK to "Caps Lock",
        KeyEvent.KEYCODE_SPACE to "Space",
        KeyEvent.KEYCODE_ENTER to "Enter",
        KeyEvent.KEYCODE_NUMPAD_ENTER to "Num Enter",
        KeyEvent.KEYCODE_DEL to "Backspace",
        KeyEvent.KEYCODE_FORWARD_DEL to "Delete",
        KeyEvent.KEYCODE_TAB to "Tab",
        KeyEvent.KEYCODE_ESCAPE to "Esc",
        KeyEvent.KEYCODE_BACK to "Back",
        KeyEvent.KEYCODE_HOME to "Home",
        KeyEvent.KEYCODE_MENU to "Menu",
        KeyEvent.KEYCODE_SEARCH to "Search",
        KeyEvent.KEYCODE_CALL to "Call",
        KeyEvent.KEYCODE_ENDCALL to "End call",
        KeyEvent.KEYCODE_CAMERA to "Camera",
        KeyEvent.KEYCODE_VOLUME_UP to "Volume up",
        KeyEvent.KEYCODE_VOLUME_DOWN to "Volume down",
        KeyEvent.KEYCODE_VOLUME_MUTE to "Mute",
        KeyEvent.KEYCODE_PAGE_UP to "Page up",
        KeyEvent.KEYCODE_PAGE_DOWN to "Page down",
        KeyEvent.KEYCODE_MOVE_HOME to "Line start",
        KeyEvent.KEYCODE_MOVE_END to "Line end",
        KeyEvent.KEYCODE_DPAD_UP to "Up",
        KeyEvent.KEYCODE_DPAD_DOWN to "Down",
        KeyEvent.KEYCODE_DPAD_LEFT to "Left",
        KeyEvent.KEYCODE_DPAD_RIGHT to "Right",
        KeyEvent.KEYCODE_DPAD_CENTER to "OK",
        KeyEvent.KEYCODE_STAR to "*",
        KeyEvent.KEYCODE_POUND to "#",
        KeyEvent.KEYCODE_COMMA to ",",
        KeyEvent.KEYCODE_PERIOD to ".",
        KeyEvent.KEYCODE_SLASH to "/",
        KeyEvent.KEYCODE_BACKSLASH to "\\",
        KeyEvent.KEYCODE_AT to "@",
        KeyEvent.KEYCODE_MINUS to "-",
        KeyEvent.KEYCODE_PLUS to "+",
        KeyEvent.KEYCODE_EQUALS to "=",
        KeyEvent.KEYCODE_SEMICOLON to ";",
        KeyEvent.KEYCODE_APOSTROPHE to "'",
        KeyEvent.KEYCODE_GRAVE to "`",
        KeyEvent.KEYCODE_LEFT_BRACKET to "[",
        KeyEvent.KEYCODE_RIGHT_BRACKET to "]"
    )
}
