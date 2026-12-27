package com.dpadwarrior.betterkeynav.testbed

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp

class Screen(val root: View, val initialFocus: View)

/** Each screen has a known answer in scripts/smoke_test.py. Change both together. */
fun buildScreen(context: Context, name: String): Screen = when (name) {
    "easy" -> easy(context)
    "medium" -> medium(context)
    "field" -> field(context)
    "tall" -> tall(context)
    "web" -> web(context)
    "carousel" -> carousel(context)
    "many" -> many(context)
    "canvas" -> canvas(context)
    "eater" -> eater(context)
    else -> error("Unknown screen: $name")
}

/** A 2x2 grid: A B above C D. */
private fun easy(context: Context): Screen {
    val buttons = listOf("A", "B", "C", "D").map { button(context, it) }
    val root = column(context).apply {
        buttons.chunked(2).forEach { addView(row(context, it), fill()) }
    }
    return Screen(root, buttons.first())
}

/** Compose buttons that can be clicked but not focused, a search box and a multi-line field. */
private fun medium(context: Context): Screen {
    val chips = ComposeView(context).apply {
        setContent {
            Row {
                listOf("chip1", "chip2").forEach { name ->
                    BasicText(
                        text = name,
                        modifier = Modifier
                            .padding(8.dp)
                            .background(Color.LightGray)
                            .focusProperties { canFocus = false }
                            .clickable { report("click $name") }
                            .padding(24.dp),
                    )
                }
            }
        }
    }
    val search = field(context, "search", multiLine = false)
    val notes = field(context, "notes", multiLine = true)
    val root = column(context).apply {
        addView(chips, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        addView(search, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        addView(notes, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
    }
    return Screen(root, search)
}

/** A multi-line field, where Enter doesn't move focus on to the next field. */
private fun field(context: Context): Screen {
    val notes = field(context, "notes", multiLine = true)
    val root = column(context).apply {
        addView(notes, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        addView(button(context, "other"))
    }
    return Screen(root, notes)
}

/** One focusable element three screens high. */
private fun tall(context: Context): Screen {
    val tall = TextView(context).apply {
        text = (1..60).joinToString("\n") { "Line $it" }
        tag = "tall"
        isFocusable = true
        isFocusableInTouchMode = true
    }
    val content = column(context).apply {
        addView(tall, LinearLayout.LayoutParams(MATCH_PARENT, resources.displayMetrics.heightPixels * 3))
        addView(button(context, "below"))
    }
    val scroll = ScrollView(context).apply {
        addView(content)
        setOnScrollChangeListener { _, _, y, _, _ -> report("scroll y=$y") }
    }
    return Screen(scroll, tall)
}

/** Three links inside a WebView. */
private fun web(context: Context): Screen {
    val web = WebView(context).apply {
        tag = "web"
        webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, url: String) = report("loaded web")
        }
        val links = (1..3).joinToString("") { "<p><a href='#$it' style='font-size:24px'>Link $it</a></p>" }
        loadDataWithBaseURL(null, "<html><body>$links</body></html>", "text/html", "utf-8", null)
    }
    return Screen(web, web)
}

/** Three items that keep focus going round, with a button the d-pad can't reach. */
private fun carousel(context: Context): Screen {
    val items = (1..3).map { button(context, "item$it") }
    val trap = object : LinearLayout(context) {
        override fun focusSearch(focused: View, direction: Int): View {
            val step = if (direction == FOCUS_LEFT || direction == FOCUS_UP) items.size - 1 else 1
            return items[(items.indexOf(focused) + step) % items.size]
        }
    }
    items.forEach { trap.addView(it, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f)) }
    val root = column(context).apply {
        addView(trap, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        addView(button(context, "outside"))
    }
    return Screen(root, items.first())
}

/** Forty buttons, b1 to b40, in rows of five: four Quick Jump pages of ten. */
private fun many(context: Context): Screen {
    val buttons = (1..40).map { button(context, "b$it").apply { textSize = 10f } }
    val root = column(context).apply {
        buttons.chunked(5).forEach { addView(row(context, it), fill()) }
    }
    return Screen(root, buttons.first())
}

/** Drawn boxes that accessibility can't see, and one real button. */
private fun canvas(context: Context): Screen {
    val drawing = object : View(context) {
        private val paint = Paint().apply { color = android.graphics.Color.GRAY }
        override fun onDraw(canvas: Canvas) {
            repeat(3) { canvas.drawRect(20f, 20f + it * 90f, 220f, 80f + it * 90f, paint) }
        }
    }
    val exit = button(context, "exit")
    val root = column(context).apply {
        addView(drawing, fill())
        addView(exit)
    }
    return Screen(root, exit)
}

/** A button that swallows the d-pad keys. */
private fun eater(context: Context): Screen {
    val trap = button(context, "trap").apply {
        setOnKeyListener { _, keyCode, _: KeyEvent ->
            keyCode in KeyEvent.KEYCODE_DPAD_UP..KeyEvent.KEYCODE_DPAD_RIGHT
        }
    }
    val root = column(context).apply {
        addView(trap)
        addView(button(context, "out"))
    }
    return Screen(root, trap)
}

private fun button(context: Context, name: String) = Button(context).apply {
    text = name
    tag = name
    isAllCaps = false
    // So the screen has a focused view before the first key press.
    isFocusableInTouchMode = true
    minWidth = 0
    minimumWidth = 0
    minHeight = 0
    minimumHeight = 0
    setOnClickListener { report("click $name") }
    setOnLongClickListener {
        report("longclick $name")
        true
    }
}

private fun field(context: Context, name: String, multiLine: Boolean) = EditText(context).apply {
    tag = name
    hint = name
    inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or
        (if (multiLine) InputType.TYPE_TEXT_FLAG_MULTI_LINE else 0)
    showSoftInputOnFocus = false
    addTextChangedListener(object : TextWatcher {
        override fun beforeTextChanged(text: CharSequence?, start: Int, count: Int, after: Int) = Unit
        override fun onTextChanged(text: CharSequence?, start: Int, before: Int, count: Int) = Unit
        override fun afterTextChanged(text: Editable) = report("text $name=$text")
    })
}

private fun column(context: Context) = LinearLayout(context).apply {
    orientation = LinearLayout.VERTICAL
}

private fun row(context: Context, views: List<View>) = LinearLayout(context).apply {
    views.forEach { addView(it, LinearLayout.LayoutParams(0, MATCH_PARENT, 1f)) }
}

/** An equal share of a column's height. */
private fun fill() = LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f)
