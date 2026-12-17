package com.forkt.studio.ui.panels

import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.widget.EditText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.viewinterop.AndroidView

@Composable
fun LargeScriptEditor(value: TextFieldValue, fontSize: Float, modifier: Modifier, onChange: (TextFieldValue) -> Unit) {
    val callback by rememberUpdatedState(onChange)
    AndroidView(
        modifier = modifier,
        factory = { context ->
            EditText(context).apply {
                gravity = Gravity.TOP or Gravity.START
                typeface = android.graphics.Typeface.MONOSPACE
                setTextColor(android.graphics.Color.WHITE)
                setBackgroundColor(android.graphics.Color.rgb(12, 16, 24))
                setText(value.text)
                addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
                    override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
                    override fun afterTextChanged(s: Editable) {
                        if (tag != true) callback(TextFieldValue(s.toString(), TextRange(selectionStart.coerceAtLeast(0))))
                    }
                })
            }
        },
        update = { view ->
            view.textSize = fontSize
            if (view.text.toString() != value.text) {
                view.tag = true
                view.setText(value.text)
                view.tag = false
            }
            val start = value.selection.min.coerceIn(0, view.length())
            val end = value.selection.max.coerceIn(0, view.length())
            if (!value.selection.collapsed) view.setSelection(start, end)
        }
    )
}
