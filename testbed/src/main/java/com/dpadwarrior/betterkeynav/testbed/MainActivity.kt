package com.dpadwarrior.betterkeynav.testbed

import android.annotation.SuppressLint
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.KeyEvent
import android.view.View
import android.view.WindowInsets
import androidx.activity.ComponentActivity

/** The smoke test's only source of truth: scripts/smoke_test.py reads these lines. */
fun report(message: String) {
    Log.i("Testbed", message)
}

/** Shows the screen named by the "screen" extra and reports keys, focus changes and clicks. */
class MainActivity : ComponentActivity() {
    private val screenName by lazy { intent.getStringExtra("screen") ?: "easy" }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val screen = buildScreen(this, screenName)
        setContentView(screen.root)
        window.decorView.viewTreeObserver.addOnGlobalFocusChangeListener { _, focused: View? ->
            (focused?.tag as? String)?.let { report("focus $it") }
        }
        screen.initialFocus.requestFocus()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus) return
        // Quick Jump also numbers System UI icons, so hide the bars to keep target counts stable.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.insetsController?.hide(WindowInsets.Type.systemBars())
        }
        report("ready $screenName")
    }

    // Lint false positive: Activity.dispatchKeyEvent is public API.
    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val action = if (event.action == KeyEvent.ACTION_DOWN) "DOWN" else "UP"
        report("key $action ${KeyEvent.keyCodeToString(event.keyCode)}")
        return super.dispatchKeyEvent(event)
    }
}
