package com.forkt.studio.ui.panels

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.widget.EditText
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.forkt.studio.R

private class Hl(color: Int) : ForegroundColorSpan(color)

private val rules = listOf(
    Regex("\\b\\d+(\\.\\d+)?\\b") to 0xFFFFC66D.toInt(),
    Regex("\\b(and|break|continue|do|else|elseif|end|false|for|function|if|in|local|nil|not|or|repeat|return|then|true|until|while)\\b") to 0xFFF87CA8.toInt(),
    Regex("\\b(game|workspace|script|task|math|string|table|Instance|Vector3|CFrame|Color3|UDim2|Enum|print|warn|pairs|ipairs|require|wait)\\b") to 0xFF7DD3FC.toInt(),
    Regex("\"[^\"\\n]*\"|'[^'\\n]*'") to 0xFFA7E3A0.toInt(),
    Regex("--[^\\n]*") to 0xFF64748B.toInt()
)

/** Editor kode: nomor baris, sorot baris aktif, warna hanya untuk area terlihat, auto-indent. */
private class CodeView(context: Context) : EditText(context) {
    var onEdit: ((TextFieldValue) -> Unit)? = null
    var silent = false
    private var ready = false
    private val density = resources.displayMetrics.density
    private val gutter = (46 * density).toInt()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var newlineAt = -1
    private val colorize = Runnable { highlight() }

    init {
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        setHorizontallyScrolling(true)
        gravity = Gravity.TOP or Gravity.START
        typeface = if (android.os.Build.VERSION.SDK_INT >= 26) resources.getFont(R.font.jetbrains_mono) else Typeface.MONOSPACE
        setTextColor(0xFFE2E8F0.toInt())
        setBackgroundColor(0xFF0B0F19.toInt())
        setPadding(gutter + (8 * density).toInt(), (10 * density).toInt(), (16 * density).toInt(), (40 * density).toInt())
        addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
            override fun onTextChanged(s: CharSequence, start: Int, before: Int, count: Int) {
                newlineAt = if (!silent && before == 0 && count == 1 && s[start] == '\n') start else -1
            }
            override fun afterTextChanged(s: Editable) {
                val at = newlineAt
                newlineAt = -1
                if (at >= 0) {
                    val line = s.substring(0, at).substringAfterLast('\n')
                    var indent = line.takeWhile { it == ' ' || it == '\t' }
                    val t = line.trim()
                    if (t.endsWith("then") || t.endsWith("do") || t.endsWith("{") || t == "else" || t == "repeat" ||
                        (t.contains("function") && t.endsWith(")"))) indent += "    "
                    if (indent.isNotEmpty()) s.insert(at + 1, indent)
                }
                schedule()
                report()
            }
        })
        ready = true
    }

    private fun report() {
        if (!silent) onEdit?.invoke(TextFieldValue(text.toString(), TextRange(selectionStart.coerceAtLeast(0), selectionEnd.coerceAtLeast(0))))
    }

    private fun schedule() {
        if (!ready) return
        removeCallbacks(colorize)
        postDelayed(colorize, 60)
    }

    private fun highlight() {
        val l = layout ?: return
        val s = text
        s.getSpans(0, s.length, Hl::class.java).forEach(s::removeSpan)
        val from = l.getLineStart((l.getLineForVertical(scrollY) - 30).coerceAtLeast(0))
        val to = l.getLineEnd((l.getLineForVertical(scrollY + height) + 30).coerceAtMost(l.lineCount - 1))
        val part = s.substring(from, to)
        for ((regex, color) in rules) for (m in regex.findAll(part)) {
            s.setSpan(Hl(color), from + m.range.first, from + m.range.last + 1, 33)
        }
    }

    override fun onSelectionChanged(selStart: Int, selEnd: Int) {
        super.onSelectionChanged(selStart, selEnd)
        if (ready) { report(); invalidate() }
    }

    override fun onScrollChanged(l: Int, t: Int, oldl: Int, oldt: Int) {
        super.onScrollChanged(l, t, oldl, oldt)
        schedule()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        schedule()
    }

    override fun onDraw(canvas: Canvas) {
        val l = layout ?: return super.onDraw(canvas)
        val top = totalPaddingTop
        val current = l.getLineForOffset(selectionStart.coerceAtLeast(0))
        paint.color = 0xFF161E2E.toInt()
        canvas.drawRect(scrollX.toFloat(), (l.getLineTop(current) + top).toFloat(), (scrollX + width).toFloat(), (l.getLineBottom(current) + top).toFloat(), paint)
        super.onDraw(canvas)
        paint.color = 0xFF0F1524.toInt()
        canvas.drawRect(scrollX.toFloat(), scrollY.toFloat(), (scrollX + gutter).toFloat(), (scrollY + height).toFloat(), paint)
        paint.textSize = textSize * 0.82f
        paint.typeface = typeface
        paint.textAlign = Paint.Align.RIGHT
        for (i in l.getLineForVertical(scrollY)..l.getLineForVertical(scrollY + height)) {
            paint.color = if (i == current) 0xFF7DD3FC.toInt() else 0xFF475569.toInt()
            canvas.drawText("${i + 1}", scrollX + gutter - 8 * density, (l.getLineBaseline(i) + top).toFloat(), paint)
        }
    }
}

@Composable
fun LargeScriptEditor(value: TextFieldValue, fontSize: Float, modifier: Modifier, onChange: (TextFieldValue) -> Unit) {
    val callback by rememberUpdatedState(onChange)
    var editor by remember { mutableStateOf<EditText?>(null) }
    val cursor = value.selection.start.coerceIn(0, value.text.length)
    val line = remember(value.text, cursor) { value.text.substring(0, cursor).count { it == '\n' } + 1 }
    val column = cursor - value.text.lastIndexOf('\n', cursor - 1).let { if (cursor == 0) -1 else it }

    Column(modifier.clip(RoundedCornerShape(16.dp)).border(1.dp, Color(0xFF1E293B), RoundedCornerShape(16.dp))) {
        AndroidView(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            factory = { context -> CodeView(context).also { editor = it } },
            update = { view ->
                view.onEdit = { callback(it) }
                view.textSize = fontSize
                view.silent = true
                if (view.text.toString() != value.text) view.setText(value.text)
                val start = value.selection.start.coerceIn(0, view.length())
                val end = value.selection.end.coerceIn(0, view.length())
                if (view.selectionStart != start || view.selectionEnd != end) view.setSelection(start, end)
                view.silent = false
            }
        )
        Row(
            Modifier.fillMaxWidth().background(Color(0xFF111827)).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Ln $line, Col $column  ·  Luau", Modifier.weight(1f), color = Color(0xFF94A3B8), fontSize = 11.sp)
            TextButton(onClick = { editor?.onTextContextMenuItem(android.R.id.undo) }) { Text("Undo", fontSize = 12.sp) }
            TextButton(onClick = { editor?.onTextContextMenuItem(android.R.id.redo) }) { Text("Redo", fontSize = 12.sp) }
        }
    }
}
