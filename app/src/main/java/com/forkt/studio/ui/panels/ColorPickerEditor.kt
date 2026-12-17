package com.forkt.studio.ui.panels

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog

private suspend fun PointerInputScope.touch(onPoint: (Float, Float) -> Unit) {
    fun send(o: Offset) = onPoint((o.x / size.width).coerceIn(0f, 1f), (o.y / size.height).coerceIn(0f, 1f))
    detectDragGestures(onDragStart = ::send) { change, _ -> change.consume(); send(change.position) }
}

@Composable
fun ColorPickerEditor(r: Float, g: Float, b: Float, onColor: (Float, Float, Float) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val color = Color(r, g, b)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(color))
        TextButton(onClick = { open = true }) {
            Text("RGB ${(r * 255).toInt()}, ${(g * 255).toInt()}, ${(b * 255).toInt()}  ·  Ubah")
        }
    }
    if (!open) return
    val hsv = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(color.toArgb(), it) } }
    var h by remember { mutableFloatStateOf(hsv[0]) }
    var s by remember { mutableFloatStateOf(hsv[1]) }
    var v by remember { mutableFloatStateOf(hsv[2]) }
    val picked = Color.hsv(h, s, v)
    AlertDialog(
        onDismissRequest = { open = false },
        title = { Text("Color Picker") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Canvas(Modifier.fillMaxWidth().height(180.dp).pointerInput(Unit) { touch { x, y -> s = x; v = 1f - y } }
                    .pointerInput(Unit) { detectTapGestures { s = (it.x / size.width).coerceIn(0f, 1f); v = 1f - (it.y / size.height).coerceIn(0f, 1f) } }) {
                    drawRect(Brush.horizontalGradient(listOf(Color.White, Color.hsv(h, 1f, 1f))))
                    drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
                    drawCircle(Color.White, 10f, Offset(s * size.width, (1f - v) * size.height), style = androidx.compose.ui.graphics.drawscope.Stroke(4f))
                }
                Canvas(Modifier.fillMaxWidth().height(28.dp).pointerInput(Unit) { touch { x, _ -> h = x * 359f } }
                    .pointerInput(Unit) { detectTapGestures { h = (it.x / size.width).coerceIn(0f, 1f) * 359f } }) {
                    drawRect(Brush.horizontalGradient((0..6).map { Color.hsv(it * 60f % 360f, 1f, 1f) }))
                    drawRect(Color.White, Offset(h / 359f * size.width - 3f, 0f), androidx.compose.ui.geometry.Size(6f, size.height))
                }
                Box(Modifier.fillMaxWidth().height(32.dp).background(picked))
                Text("#%06X".format(picked.toArgb() and 0xFFFFFF))
            }
        },
        confirmButton = { TextButton(onClick = { onColor(picked.red, picked.green, picked.blue); open = false }) { Text("Pakai") } },
        dismissButton = { TextButton(onClick = { open = false }) { Text("Batal") } }
    )
}
