package com.forkt.studio.ui.panels

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forkt.studio.data.model.RobloxInstance
import com.forkt.studio.data.model.RobloxTemplates
import com.forkt.studio.ui.StudioTab
import com.forkt.studio.ui.StudioViewModel
import com.forkt.studio.ui.theme.ForktColors
import com.forkt.studio.ui.theme.JetBrainsMonoFamily

private data class FlatTreeRow(
    val instance: RobloxInstance,
    val depth: Int
)

@Composable
fun ExplorerPanel(
    vm: StudioViewModel,
    modifier: Modifier = Modifier
) {
    val project = vm.project
    val query = vm.explorerSearch.trim()
    var reparentTargetUid by remember { mutableStateOf<String?>(null) }

    val rows = remember(project.rootInstances, vm.expandedUids, query) {
        val out = mutableListOf<FlatTreeRow>()
        fun matches(node: RobloxInstance): Boolean {
            if (query.isEmpty()) return true
            if (node.name.contains(query, ignoreCase = true) ||
                node.className.contains(query, ignoreCase = true)
            ) return true
            return node.children.any { matches(it) }
        }

        fun walk(node: RobloxInstance, depth: Int) {
            if (!matches(node)) return
            out.add(FlatTreeRow(node, depth))
            val isExpanded = query.isNotEmpty() || node.uid in vm.expandedUids
            if (isExpanded) {
                for (child in node.children) {
                    walk(child, depth + 1)
                }
            }
        }
        project.rootInstances.forEach { walk(it, 0) }
        out
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ForktColors.BgVoid)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Search + Toolbar
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = vm.explorerSearch,
                onValueChange = { vm.explorerSearch = it },
                placeholder = { Text("Search instances or classes...", fontSize = 13.sp) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                trailingIcon = {
                    if (vm.explorerSearch.isNotEmpty()) {
                        IconButton(onClick = { vm.explorerSearch = "" }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear", modifier = Modifier.size(16.dp))
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = ForktColors.BgCard,
                    unfocusedContainerColor = ForktColors.BgPanel,
                    focusedBorderColor = ForktColors.AccentBlue,
                    unfocusedBorderColor = ForktColors.BorderSubtle
                ),
                modifier = Modifier.weight(1f)
            )
            FilledTonalIconButton(
                onClick = {
                    vm.addInstanceTargetParentUid = vm.selectedUid
                    vm.showAddInstanceDialog = true
                },
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = ForktColors.AccentBlue.copy(alpha = 0.18f),
                    contentColor = ForktColors.AccentCyan
                )
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add Instance")
            }
        }

        // Quick tree controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${project.countInstances()} instances · ${project.format.extension.uppercase()}",
                color = ForktColors.TextSecondary,
                fontSize = 11.sp,
                fontFamily = JetBrainsMonoFamily
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(
                    onClick = { vm.expandAll() },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text("Expand", fontSize = 11.sp)
                }
                TextButton(
                    onClick = { vm.collapseAll() },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text("Collapse", fontSize = 11.sp)
                }
            }
        }

        // Instance Tree
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(ForktColors.BgPanel)
                .border(1.dp, ForktColors.BorderSubtle, RoundedCornerShape(14.dp)),
            contentPadding = PaddingValues(vertical = 6.dp)
        ) {
            if (rows.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                Icons.Default.AccountTree,
                                contentDescription = null,
                                tint = ForktColors.TextMuted,
                                modifier = Modifier.size(36.dp)
                            )
                            Spacer(Modifier.height(8.dp))
                            Text("No instances match", color = ForktColors.TextSecondary)
                        }
                    }
                }
            } else {
                items(rows, key = { it.instance.uid }) { row ->
                    ExplorerRowItem(
                        instance = row.instance,
                        depth = row.depth,
                        isSelected = row.instance.uid == vm.selectedUid,
                        isExpanded = row.instance.uid in vm.expandedUids || query.isNotEmpty(),
                        onToggleExpand = { vm.toggleExpanded(row.instance.uid) },
                        onSelect = { vm.selectInstance(row.instance) },
                        onAddChild = {
                            vm.addInstanceTargetParentUid = row.instance.uid
                            vm.showAddInstanceDialog = true
                        },
                        onOpenScript = { vm.openScriptInEditor(row.instance) },
                        onOpenProperties = {
                            vm.selectInstance(row.instance)
                            vm.activeTab = StudioTab.PROPERTIES
                        },
                        onDuplicate = { vm.duplicateInstance(row.instance.uid) },
                        onMove = { reparentTargetUid = row.instance.uid },
                        onDelete = { vm.deleteInstance(row.instance.uid) }
                    )
                }
            }
        }
    }

    // Add Instance Dialog
    if (vm.showAddInstanceDialog) {
        AddInstanceDialog(
            targetParentName = vm.addInstanceTargetParentUid?.let { vm.project.findByUid(it)?.name } ?: "Root (DataModel)",
            onDismiss = { vm.showAddInstanceDialog = false },
            onCreate = { className ->
                vm.addInstance(className, vm.addInstanceTargetParentUid)
                vm.showAddInstanceDialog = false
            }
        )
    }

    // Reparent Instance Dialog
    val moveUid = reparentTargetUid
    if (moveUid != null) {
        ReparentDialog(
            project = project,
            movingUid = moveUid,
            onDismiss = { reparentTargetUid = null },
            onSelectParent = { newParentUid ->
                vm.reparentInstance(moveUid, newParentUid)
                reparentTargetUid = null
            }
        )
    }
}

@Composable
private fun ExplorerRowItem(
    instance: RobloxInstance,
    depth: Int,
    isSelected: Boolean,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onSelect: () -> Unit,
    onAddChild: () -> Unit,
    onOpenScript: () -> Unit,
    onOpenProperties: () -> Unit,
    onDuplicate: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val (icon, tint) = iconForClass(instance.className, instance.isService)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind {
                for (g in 1..depth) {
                    val gx = (8 + (g - 1) * 16 + 12).dp.toPx()
                    drawLine(Color(0x1FFFFFFF), Offset(gx, 0f), Offset(gx, size.height), 1f)
                }
                if (isSelected) drawRect(ForktColors.AccentCyan, size = androidx.compose.ui.geometry.Size(3.dp.toPx(), size.height))
            }
            .background(
                if (isSelected) androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(ForktColors.AccentBlue.copy(alpha = 0.30f), Color.Transparent))
                else androidx.compose.ui.graphics.SolidColor(Color.Transparent)
            )
            .clickable { onSelect() }
            .padding(start = (8 + depth * 16).dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (instance.children.isNotEmpty()) {
            IconButton(
                onClick = onToggleExpand,
                modifier = Modifier.size(24.dp)
            ) {
                Icon(
                    imageVector = if (isExpanded) Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowRight,
                    contentDescription = "Expand",
                    tint = ForktColors.TextSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }
        } else {
            Spacer(Modifier.width(24.dp))
        }

        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(tint.copy(alpha = 0.15f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(14.dp))
        }

        Spacer(Modifier.width(8.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = instance.name,
                color = if (isSelected) Color.White else ForktColors.TextPrimary,
                fontSize = 13.sp,
                fontWeight = if (isSelected || instance.isService) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = instance.className + if (instance.children.isNotEmpty()) " (${instance.children.size})" else "",
                color = ForktColors.TextMuted,
                fontSize = 10.sp,
                fontFamily = JetBrainsMonoFamily,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (instance.isScript) {
            IconButton(
                onClick = onOpenScript,
                modifier = Modifier.size(28.dp)
            ) {
                Icon(
                    Icons.Default.Code,
                    contentDescription = "Edit Script",
                    tint = ForktColors.AccentEmerald,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        Box {
            IconButton(
                onClick = { menuExpanded = true },
                modifier = Modifier.size(28.dp)
            ) {
                Icon(
                    Icons.Default.MoreVert,
                    contentDescription = "Actions",
                    tint = ForktColors.TextSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                containerColor = ForktColors.BgElevated
            ) {
                DropdownMenuItem(
                    text = { Text("Add Child Instance") },
                    leadingIcon = { Icon(Icons.Default.Add, null) },
                    onClick = { menuExpanded = false; onAddChild() }
                )
                if (instance.isScript) {
                    DropdownMenuItem(
                        text = { Text("Edit Script Source") },
                        leadingIcon = { Icon(Icons.Default.Code, null, tint = ForktColors.AccentEmerald) },
                        onClick = { menuExpanded = false; onOpenScript() }
                    )
                }
                DropdownMenuItem(
                    text = { Text("Inspect Properties") },
                    leadingIcon = { Icon(Icons.Default.Tune, null) },
                    onClick = { menuExpanded = false; onOpenProperties() }
                )
                DropdownMenuItem(
                    text = { Text("Duplicate") },
                    leadingIcon = { Icon(Icons.Default.ContentCopy, null) },
                    onClick = { menuExpanded = false; onDuplicate() }
                )
                DropdownMenuItem(
                    text = { Text("Move / Reparent") },
                    leadingIcon = { Icon(Icons.Default.DriveFileMove, null) },
                    onClick = { menuExpanded = false; onMove() }
                )
                HorizontalDivider(color = ForktColors.BorderSubtle)
                DropdownMenuItem(
                    text = { Text("Delete", color = ForktColors.AccentRose) },
                    leadingIcon = { Icon(Icons.Default.Delete, null, tint = ForktColors.AccentRose) },
                    onClick = { menuExpanded = false; onDelete() }
                )
            }
        }
    }
}

@Composable
private fun AddInstanceDialog(
    targetParentName: String,
    onDismiss: () -> Unit,
    onCreate: (String) -> Unit
) {
    var filter by remember { mutableStateOf("") }
    var customClass by remember { mutableStateOf("") }
    val filtered = remember(filter) {
        if (filter.isBlank()) RobloxTemplates.creatableClasses
        else RobloxTemplates.creatableClasses.filter {
            it.className.contains(filter, ignoreCase = true) ||
                it.category.contains(filter, ignoreCase = true)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ForktColors.BgCard,
        title = {
            Column {
                Text("Insert Object", fontWeight = FontWeight.Bold)
                Text("Parent: $targetParentName", fontSize = 12.sp, color = ForktColors.TextSecondary)
            }
        },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = filter,
                    onValueChange = { filter = it },
                    placeholder = { Text("Filter classes (Part, Script, UI...)", fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                LazyColumn(
                    modifier = Modifier.weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(filtered, key = { it.className }) { spec ->
                        val (icon, tint) = iconForClass(spec.className, false)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(ForktColors.BgPanel)
                                .clickable { onCreate(spec.className) }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(spec.className, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                Text(spec.summary, fontSize = 11.sp, color = ForktColors.TextSecondary)
                            }
                            Text(
                                spec.category,
                                fontSize = 10.sp,
                                color = ForktColors.AccentCyan,
                                fontFamily = JetBrainsMonoFamily
                            )
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = customClass,
                        onValueChange = { customClass = it },
                        placeholder = { Text("Custom ClassName", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        enabled = customClass.isNotBlank(),
                        onClick = { onCreate(customClass.trim()) }
                    ) {
                        Text("Create")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
private fun ReparentDialog(
    project: com.forkt.studio.data.model.RobloxProject,
    movingUid: String,
    onDismiss: () -> Unit,
    onSelectParent: (String?) -> Unit
) {
    val flat = remember(project.rootInstances) {
        val out = mutableListOf<FlatTreeRow>()
        fun walk(node: RobloxInstance, depth: Int) {
            if (node.uid == movingUid) return
            out.add(FlatTreeRow(node, depth))
            node.children.forEach { walk(it, depth + 1) }
        }
        project.rootInstances.forEach { walk(it, 0) }
        out
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ForktColors.BgCard,
        title = { Text("Move Instance To...", fontWeight = FontWeight.Bold) },
        text = {
            LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onSelectParent(null) }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Public, null, tint = ForktColors.AccentCyan, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Root (DataModel)", fontWeight = FontWeight.SemiBold)
                    }
                }
                items(flat, key = { it.instance.uid }) { row ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectParent(row.instance.uid) }
                            .padding(start = (10 + row.depth * 14).dp, top = 8.dp, bottom = 8.dp, end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(row.instance.name, fontSize = 13.sp)
                        Spacer(Modifier.width(6.dp))
                        Text(row.instance.className, fontSize = 10.sp, color = ForktColors.TextMuted)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

fun iconForClass(className: String, isService: Boolean): Pair<ImageVector, Color> = when {
    className == "Script" -> Icons.Default.Description to ForktColors.AccentEmerald
    className == "LocalScript" -> Icons.Default.Person to ForktColors.AccentCyan
    className == "ModuleScript" -> Icons.Default.Extension to ForktColors.AccentViolet
    className == "Part" || className == "MeshPart" || className == "WedgePart" || className == "SpawnLocation" ->
        Icons.Default.ViewInAr to ForktColors.AccentBlue
    className == "Model" -> Icons.Default.Widgets to ForktColors.AccentAmber
    className == "Folder" -> Icons.Default.Folder to ForktColors.AccentAmber
    className == "Workspace" -> Icons.Default.Public to ForktColors.AccentCyan
    className == "Players" -> Icons.Default.Groups to ForktColors.AccentBlue
    className == "Lighting" -> Icons.Default.LightMode to ForktColors.AccentAmber
    className.contains("Gui") || className in setOf("Frame", "TextLabel", "TextButton", "ImageLabel", "ScrollingFrame") ->
        Icons.Default.Dashboard to ForktColors.AccentViolet
    className.contains("Remote") || className.contains("Bindable") ->
        Icons.Default.Bolt to ForktColors.AccentRose
    className == "Sound" -> Icons.Default.VolumeUp to ForktColors.AccentEmerald
    isService -> Icons.Default.Dns to ForktColors.AccentBlue
    else -> Icons.Default.Category to ForktColors.TextSecondary
}
