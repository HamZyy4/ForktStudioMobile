package com.forkt.studio.ui.panels

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forkt.studio.data.model.RobloxInstance
import com.forkt.studio.data.model.RobloxPropertyValue
import com.forkt.studio.ui.StudioTab
import com.forkt.studio.ui.StudioViewModel
import com.forkt.studio.ui.theme.ForktColors
import com.forkt.studio.ui.theme.JetBrainsMonoFamily

@Composable
fun PropertiesPanel(
    vm: StudioViewModel,
    modifier: Modifier = Modifier
) {
    val instance = vm.selectedInstance()
    var showAddPropDialog by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ForktColors.BgVoid)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (instance == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(16.dp))
                    .background(ForktColors.BgPanel)
                    .border(1.dp, ForktColors.BorderSubtle, RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.Tune, null, tint = ForktColors.TextMuted, modifier = Modifier.size(40.dp))
                    Spacer(Modifier.height(8.dp))
                    Text("No Instance Selected", fontWeight = FontWeight.Bold)
                    Text("Select any object in Explorer or 3D Viewport.", color = ForktColors.TextSecondary, fontSize = 12.sp)
                }
            }
            return
        }

        // Instance Header Card
        Card(
            colors = CardDefaults.cardColors(containerColor = ForktColors.BgCard),
            shape = RoundedCornerShape(14.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(instance.name, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text(
                        "${instance.className} · ${instance.properties.size} properties · Ref ${instance.referent.take(14)}",
                        color = ForktColors.TextSecondary,
                        fontSize = 11.sp,
                        fontFamily = JetBrainsMonoFamily
                    )
                }
                FilledTonalButton(
                    onClick = { showAddPropDialog = true },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Icon(Icons.Default.Add, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Property", fontSize = 11.sp)
                }
            }
        }

        val entries = remember(instance) { instance.properties.entries.toList() }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item(key = "missing") {
                val absent = PropertySchema.missing(instance.className, instance.properties.keys)
                if (absent.isNotEmpty()) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp)) {
                    absent.forEach { (n, v) ->
                        AssistChip(onClick = { vm.updateProperty(instance.uid, n, v) }, label = { Text("+ $n", fontSize = 11.sp) },
                            modifier = Modifier.padding(end = 6.dp))
                    }
                }
            }
            val grouped = entries.groupBy { PropertySchema.category(it.key) }
            PropertySchema.order.forEach { cat ->
                val list = grouped[cat] ?: return@forEach
                item(key = "h:$cat") {
                    Text(cat.uppercase(), Modifier.padding(horizontal = 12.dp, vertical = 8.dp), color = ForktColors.AccentCyan,
                        fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                items(list, key = { "${instance.uid}:${it.key}" }) { (propName, propVal) ->
                PropertyEditorCard(
                    instance = instance,
                    propName = propName,
                    value = propVal,
                    onUpdate = { updated -> vm.updateProperty(instance.uid, propName, updated) },
                    onOpenScript = { vm.openScriptInEditor(instance) },
                    onDelete = { vm.removeProperty(instance.uid, propName) }
                )
            }
            }
        }
    }

    if (showAddPropDialog && instance != null) {
        AddPropertyDialog(
            onDismiss = { showAddPropDialog = false },
            onAdd = { name, value ->
                vm.updateProperty(instance.uid, name, value)
                showAddPropDialog = false
            }
        )
    }
}

@Composable
private fun PropertyEditorCard(
    instance: RobloxInstance,
    propName: String,
    value: RobloxPropertyValue,
    onUpdate: (RobloxPropertyValue) -> Unit,
    onOpenScript: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = ForktColors.BgPanel),
        shape = RoundedCornerShape(12.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, ForktColors.BorderSubtle)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(propName, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    Text(
                        value.typeLabel,
                        fontSize = 10.sp,
                        fontFamily = JetBrainsMonoFamily,
                        color = ForktColors.AccentCyan,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(ForktColors.AccentCyan.copy(alpha = 0.12f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                if (propName != "Name") {
                    IconButton(onClick = onDelete, modifier = Modifier.size(24.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Remove", tint = ForktColors.TextMuted, modifier = Modifier.size(14.dp))
                    }
                }
            }

            when (value) {
                is RobloxPropertyValue.StringVal -> {
                    var draft by remember(value.value) { mutableStateOf(value.value) }
                    OutlinedTextField(
                        value = draft,
                        onValueChange = {
                            draft = it
                            onUpdate(RobloxPropertyValue.StringVal(it))
                        },
                        singleLine = true,
                        textStyle = LocalTextStyle.current.copy(fontFamily = JetBrainsMonoFamily, fontSize = 13.sp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                is RobloxPropertyValue.ProtectedStringVal -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "${value.value.lines().size} lines · ${value.value.length} chars",
                            color = ForktColors.TextSecondary,
                            fontSize = 12.sp,
                            fontFamily = JetBrainsMonoFamily
                        )
                        Button(onClick = onOpenScript, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
                            Icon(Icons.Default.Code, null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Edit Source", fontSize = 12.sp)
                        }
                    }
                }

                is RobloxPropertyValue.BoolVal -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            if (value.value) "true" else "false",
                            fontFamily = JetBrainsMonoFamily,
                            color = if (value.value) ForktColors.AccentEmerald else ForktColors.TextSecondary
                        )
                        Switch(
                            checked = value.value,
                            onCheckedChange = { onUpdate(RobloxPropertyValue.BoolVal(it)) }
                        )
                    }
                }

                is RobloxPropertyValue.Int32Val -> {
                    var draft by remember(value.value) { mutableStateOf(value.value.toString()) }
                    OutlinedTextField(
                        value = draft,
                        onValueChange = {
                            draft = it
                            it.trim().toIntOrNull()?.let { n -> onUpdate(RobloxPropertyValue.Int32Val(n)) }
                        },
                        singleLine = true,
                        textStyle = LocalTextStyle.current.copy(fontFamily = JetBrainsMonoFamily, fontSize = 13.sp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                is RobloxPropertyValue.Int64Val -> {
                    var draft by remember(value.value) { mutableStateOf(value.value.toString()) }
                    OutlinedTextField(
                        value = draft,
                        onValueChange = {
                            draft = it
                            it.trim().toLongOrNull()?.let { n -> onUpdate(RobloxPropertyValue.Int64Val(n)) }
                        },
                        singleLine = true,
                        textStyle = LocalTextStyle.current.copy(fontFamily = JetBrainsMonoFamily, fontSize = 13.sp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                is RobloxPropertyValue.Float32Val -> {
                    var draft by remember(value.value) { mutableStateOf(value.value.toString()) }
                    OutlinedTextField(
                        value = draft,
                        onValueChange = {
                            draft = it
                            it.trim().toFloatOrNull()?.let { n -> onUpdate(RobloxPropertyValue.Float32Val(n)) }
                        },
                        singleLine = true,
                        textStyle = LocalTextStyle.current.copy(fontFamily = JetBrainsMonoFamily, fontSize = 13.sp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                is RobloxPropertyValue.Float64Val -> {
                    var draft by remember(value.value) { mutableStateOf(value.value.toString()) }
                    OutlinedTextField(
                        value = draft,
                        onValueChange = {
                            draft = it
                            it.trim().toDoubleOrNull()?.let { n -> onUpdate(RobloxPropertyValue.Float64Val(n)) }
                        },
                        singleLine = true,
                        textStyle = LocalTextStyle.current.copy(fontFamily = JetBrainsMonoFamily, fontSize = 13.sp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                is RobloxPropertyValue.EnumVal -> {
                    val opts = EnumRegistry.options(instance.className, propName)
                    if (opts != null) EnumDropdown(propName, opts, value.value) { onUpdate(RobloxPropertyValue.EnumVal(it)) }
                    else {
                    var draft by remember(value.value) { mutableStateOf(value.value.toString()) }
                    OutlinedTextField(
                        value = draft,
                        onValueChange = {
                            draft = it
                            it.trim().toIntOrNull()?.let { n -> onUpdate(RobloxPropertyValue.EnumVal(n)) }
                        },
                        label = { Text("Enum Token ID", fontSize = 11.sp) },
                        singleLine = true,
                        textStyle = LocalTextStyle.current.copy(fontFamily = JetBrainsMonoFamily, fontSize = 13.sp),
                        modifier = Modifier.fillMaxWidth()
                    )
                                    }
                }

                is RobloxPropertyValue.BrickColorVal -> {
                    var draft by remember(value.number) { mutableStateOf(value.number.toString()) }
                    OutlinedTextField(
                        value = draft,
                        onValueChange = {
                            draft = it
                            it.trim().toIntOrNull()?.let { n -> onUpdate(RobloxPropertyValue.BrickColorVal(n)) }
                        },
                        label = { Text("BrickColor Number", fontSize = 11.sp) },
                        singleLine = true,
                        textStyle = LocalTextStyle.current.copy(fontFamily = JetBrainsMonoFamily, fontSize = 13.sp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                is RobloxPropertyValue.Vector3Val -> {
                    Vector3EditorRow(value) { onUpdate(it) }
                }

                is RobloxPropertyValue.CFrameVal -> {
                    Vector3EditorRow(RobloxPropertyValue.Vector3Val(value.x, value.y, value.z)) { pos ->
                        onUpdate(value.copy(x = pos.x, y = pos.y, z = pos.z))
                    }
                    Text(
                        "Rotation Matrix: [%.2f %.2f %.2f / %.2f %.2f %.2f / %.2f %.2f %.2f]".format(
                            value.r00, value.r01, value.r02,
                            value.r10, value.r11, value.r12,
                            value.r20, value.r21, value.r22
                        ),
                        fontSize = 10.sp,
                        fontFamily = JetBrainsMonoFamily,
                        color = ForktColors.TextMuted
                    )
                }

                is RobloxPropertyValue.Vector2Val -> {
                    var xs by remember(value.x) { mutableStateOf(value.x.toString()) }
                    var ys by remember(value.y) { mutableStateOf(value.y.toString()) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = xs,
                            onValueChange = {
                                xs = it
                                it.toFloatOrNull()?.let { nx -> onUpdate(value.copy(x = nx)) }
                            },
                            label = { Text("X", fontSize = 10.sp) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = ys,
                            onValueChange = {
                                ys = it
                                it.toFloatOrNull()?.let { ny -> onUpdate(value.copy(y = ny)) }
                            },
                            label = { Text("Y", fontSize = 10.sp) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                is RobloxPropertyValue.UDim2Val -> {
                    var xs by remember(value.xScale) { mutableStateOf(value.xScale.toString()) }
                    var xo by remember(value.xOffset) { mutableStateOf(value.xOffset.toString()) }
                    var ys by remember(value.yScale) { mutableStateOf(value.yScale.toString()) }
                    var yo by remember(value.yOffset) { mutableStateOf(value.yOffset.toString()) }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = xs,
                            onValueChange = { xs = it; it.toFloatOrNull()?.let { v -> onUpdate(value.copy(xScale = v)) } },
                            label = { Text("XS", fontSize = 10.sp) }, singleLine = true, modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = xo,
                            onValueChange = { xo = it; it.toIntOrNull()?.let { v -> onUpdate(value.copy(xOffset = v)) } },
                            label = { Text("XO", fontSize = 10.sp) }, singleLine = true, modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = ys,
                            onValueChange = { ys = it; it.toFloatOrNull()?.let { v -> onUpdate(value.copy(yScale = v)) } },
                            label = { Text("YS", fontSize = 10.sp) }, singleLine = true, modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = yo,
                            onValueChange = { yo = it; it.toIntOrNull()?.let { v -> onUpdate(value.copy(yOffset = v)) } },
                            label = { Text("YO", fontSize = 10.sp) }, singleLine = true, modifier = Modifier.weight(1f)
                        )
                    }
                }

                is RobloxPropertyValue.Color3Val -> {
                    ColorPickerEditor(
                        r = value.r.coerceIn(0f, 1f),
                        g = value.g.coerceIn(0f, 1f),
                        b = value.b.coerceIn(0f, 1f)
                    ) { nr, ng, nb ->
                        onUpdate(RobloxPropertyValue.Color3Val(nr, ng, nb))
                    }
                }

                is RobloxPropertyValue.Color3uint8Val -> {
                    ColorPickerEditor(
                        r = value.r / 255f,
                        g = value.g / 255f,
                        b = value.b / 255f
                    ) { nr, ng, nb ->
                        onUpdate(
                            RobloxPropertyValue.Color3uint8Val.fromRgb(
                                (nr * 255).toInt(),
                                (ng * 255).toInt(),
                                (nb * 255).toInt()
                            )
                        )
                    }
                }

                is RobloxPropertyValue.ContentIdVal -> {
                    var draft by remember(value.url) { mutableStateOf(value.url.orEmpty()) }
                    OutlinedTextField(
                        value = draft,
                        onValueChange = {
                            draft = it
                            onUpdate(RobloxPropertyValue.ContentIdVal(it.ifBlank { null }))
                        },
                        placeholder = { Text("rbxassetid://...", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                is RobloxPropertyValue.ContentVal -> {
                    var draft by remember(value.uri) { mutableStateOf(value.uri.orEmpty()) }
                    OutlinedTextField(
                        value = draft,
                        onValueChange = {
                            draft = it
                            onUpdate(
                                if (it.isBlank()) RobloxPropertyValue.ContentVal(0)
                                else RobloxPropertyValue.ContentVal(1, uri = it)
                            )
                        },
                        placeholder = { Text("Content URI (rbxassetid://...)", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                else -> {
                    Text(
                        text = "Preserved losslessly on save (${value.typeLabel})",
                        color = ForktColors.AccentEmerald,
                        fontSize = 11.sp,
                        fontFamily = JetBrainsMonoFamily
                    )
                }
            }
        }
    }
}

@Composable
private fun Vector3EditorRow(
    vec: RobloxPropertyValue.Vector3Val,
    onChange: (RobloxPropertyValue.Vector3Val) -> Unit
) {
    var xs by remember(vec.x) { mutableStateOf(vec.x.toString()) }
    var ys by remember(vec.y) { mutableStateOf(vec.y.toString()) }
    var zs by remember(vec.z) { mutableStateOf(vec.z.toString()) }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedTextField(
            value = xs,
            onValueChange = { xs = it; it.toFloatOrNull()?.let { v -> onChange(vec.copy(x = v)) } },
            label = { Text("X", fontSize = 10.sp) },
            singleLine = true,
            textStyle = LocalTextStyle.current.copy(fontFamily = JetBrainsMonoFamily, fontSize = 12.sp),
            modifier = Modifier.weight(1f)
        )
        OutlinedTextField(
            value = ys,
            onValueChange = { ys = it; it.toFloatOrNull()?.let { v -> onChange(vec.copy(y = v)) } },
            label = { Text("Y", fontSize = 10.sp) },
            singleLine = true,
            textStyle = LocalTextStyle.current.copy(fontFamily = JetBrainsMonoFamily, fontSize = 12.sp),
            modifier = Modifier.weight(1f)
        )
        OutlinedTextField(
            value = zs,
            onValueChange = { zs = it; it.toFloatOrNull()?.let { v -> onChange(vec.copy(z = v)) } },
            label = { Text("Z", fontSize = 10.sp) },
            singleLine = true,
            textStyle = LocalTextStyle.current.copy(fontFamily = JetBrainsMonoFamily, fontSize = 12.sp),
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun ColorSlidersEditor(
    r: Float,
    g: Float,
    b: Float,
    onChange: (Float, Float, Float) -> Unit
) {
    val ri = (r * 255).toInt().coerceIn(0, 255)
    val gi = (g * 255).toInt().coerceIn(0, 255)
    val bi = (b * 255).toInt().coerceIn(0, 255)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Color(r, g, b))
                    .border(1.dp, Color.White.copy(alpha = 0.4f), CircleShape)
            )
            Text(
                "RGB($ri, $gi, $bi)  #%02X%02X%02X".format(ri, gi, bi),
                fontFamily = JetBrainsMonoFamily,
                fontSize = 12.sp
            )
        }
        Slider(value = r, onValueChange = { onChange(it, g, b) }, colors = SliderDefaults.colors(thumbColor = Color.Red, activeTrackColor = Color.Red))
        Slider(value = g, onValueChange = { onChange(r, it, b) }, colors = SliderDefaults.colors(thumbColor = Color.Green, activeTrackColor = Color.Green))
        Slider(value = b, onValueChange = { onChange(r, g, it) }, colors = SliderDefaults.colors(thumbColor = Color.Cyan, activeTrackColor = Color.Cyan))
    }
}

@Composable
private fun AddPropertyDialog(
    onDismiss: () -> Unit,
    onAdd: (String, RobloxPropertyValue) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf("String") }
    val kinds = listOf("String", "Bool", "Int", "Float", "Vector3", "Color3")

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ForktColors.BgCard,
        title = { Text("Add Property", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Property Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    kinds.take(3).forEach { k ->
                        FilterChip(selected = kind == k, onClick = { kind = k }, label = { Text(k, fontSize = 11.sp) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    kinds.drop(3).forEach { k ->
                        FilterChip(selected = kind == k, onClick = { kind = k }, label = { Text(k, fontSize = 11.sp) })
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank(),
                onClick = {
                    val v = when (kind) {
                        "Bool" -> RobloxPropertyValue.BoolVal(false)
                        "Int" -> RobloxPropertyValue.Int32Val(0)
                        "Float" -> RobloxPropertyValue.Float32Val(0f)
                        "Vector3" -> RobloxPropertyValue.Vector3Val(0f, 0f, 0f)
                        "Color3" -> RobloxPropertyValue.Color3Val(1f, 1f, 1f)
                        else -> RobloxPropertyValue.StringVal("")
                    }
                    onAdd(name.trim(), v)
                }
            ) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
