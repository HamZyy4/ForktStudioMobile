package com.forkt.studio.ui.panels

import com.forkt.studio.data.AssetRepo
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.forkt.studio.data.model.RobloxPropertyValue
import com.forkt.studio.ui.StudioViewModel
import com.forkt.studio.ui.theme.ForktColors

/** Viewport 3D dengan panel properti yang bisa digeser naik/turun. */
@Composable
fun ViewportWithProperties(vm: StudioViewModel) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val closed = 72.dp
        val max = maxHeight * 0.75f
        var target by remember { mutableStateOf(closed) }
        var dragging by remember { mutableStateOf(false) }
        val animated by animateDpAsState(target, label = "sheet")
        val height = (if (dragging) target else animated).coerceIn(closed, max)
        val density = LocalDensity.current
        var askAsset by remember { mutableStateOf(false) }
        var askImport by remember { mutableStateOf(false) }
        var showGui by remember { mutableStateOf(false) }

        LaunchedEffect(vm.project.rootInstances) {
            if (AssetRepo.apiKey.isNotEmpty()) loadSceneMeshes(vm, AssetRepo.apiKey)
        }
        Viewport3DPanel(vm, Modifier.padding(bottom = closed))
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(height)
                .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                .background(ForktColors.BgPanel)
        ) {
            Row(
                Modifier.fillMaxWidth().height(closed).draggable(
                    orientation = Orientation.Vertical,
                    state = rememberDraggableState { px ->
                        target = (target - with(density) { px.toDp() }).coerceIn(closed, max)
                    },
                    onDragStarted = { dragging = true },
                    onDragStopped = {
                        dragging = false
                        target = if (target > max * 0.75f) max else if (target > max * 0.3f) max * 0.55f else closed
                    }
                ).horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("═  " + (vm.selectedInstance()?.name ?: "Properti"), Modifier.width(90.dp), color = ForktColors.TextPrimary, maxLines = 1)
                Box {
                    var menu by remember { mutableStateOf(false) }
                    TextButton(onClick = { menu = true }) { Text("Plugin") }
                    DropdownMenu(menu, onDismissRequest = { menu = false }) {
                        listOf(
                            Triple("Anchor semua part", "Anchored", true),
                            Triple("Unanchor semua part", "Anchored", false),
                            Triple("Matikan semua collision", "CanCollide", false),
                            Triple("Nyalakan semua collision", "CanCollide", true)
                        ).forEach { (label, prop, on) ->
                            DropdownMenuItem(text = { Text(label) }, onClick = { vm.setAllParts(prop, on); menu = false })
                        }
                    }
                }
                TextButton(onClick = { askAsset = true }) { Text("+ ID") }
                TextButton(onClick = { askImport = true }) { Text("Asset") }
                TextButton(onClick = { showGui = true }) { Text("GUI") }
                TextButton(onClick = { target = if (target > closed) closed else max * 0.55f }) {
                    Text(if (target > closed) "Tutup" else "Buka")
                }
            }
            if (height > closed + 40.dp) PropertiesPanel(vm, Modifier.weight(1f))
        }
        if (askImport) AssetImportDialog(vm) { askImport = false }
        if (showGui) GuiPreviewDialog(vm) { showGui = false }
        if (askAsset) AssetDialog(vm) { askAsset = false }
    }
}

@Composable
private fun AssetDialog(vm: StudioViewModel, onClose: () -> Unit) {
    var id by remember { mutableStateOf("") }
    val kinds = listOf("Decal" to "Texture", "Sound" to "SoundId", "MeshPart" to "MeshId")
    fun add(className: String, prop: String) {
        vm.addInstance(className, vm.selectedUid, mapOf(prop to RobloxPropertyValue.ContentIdVal("rbxassetid://$id")))
        onClose()
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Tambah dari Asset ID") },
        text = {
            Column {
                OutlinedTextField(id, { id = it.filter(Char::isDigit) }, label = { Text("Asset ID") }, singleLine = true)
                Text("Dimasukkan ke objek yang sedang dipilih.")
                kinds.forEach { (c, p) ->
                    TextButton(onClick = { add(c, p) }, enabled = id.isNotEmpty()) { Text("Sebagai $c") }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Batal") } }
    )
}
