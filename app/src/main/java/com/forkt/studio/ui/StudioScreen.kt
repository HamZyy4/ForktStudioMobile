package com.forkt.studio.ui

import com.forkt.studio.ui.panels.DesktopLayout
import androidx.compose.ui.graphics.Color
import com.forkt.studio.ui.panels.ScriptWorkspace
import com.forkt.studio.ui.panels.CreditsDialog
import com.forkt.studio.ui.panels.ViewportWithProperties
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forkt.studio.data.model.RobloxFormat
import com.forkt.studio.data.model.RobloxTemplates
import com.forkt.studio.ui.panels.*
import com.forkt.studio.ui.theme.ForktColors
import com.forkt.studio.ui.theme.JetBrainsMonoFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudioScreen(
    vm: StudioViewModel,
    onOpenFile: () -> Unit,
    onSaveQuick: () -> Unit,
    onSaveAsFormat: (RobloxFormat) -> Unit
) {
    var fileMenuExpanded by remember { mutableStateOf(false) }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFF0B1022), Color(0xFF070912), Color(0xFF130B26))))
    ) {
        val isWide = maxWidth >= 600.dp

        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                Column {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = ForktColors.BgPanel),
                        title = {
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        "Forkt Studio",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 17.sp,
                                        maxLines = 1
                                    )
                                    Text(
                                        "MOBILE",
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = ForktColors.AccentCyan,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(ForktColors.AccentCyan.copy(alpha = 0.14f))
                                            .padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                                Text(
                                    text = buildString {
                                        append(vm.project.displayName)
                                        if (vm.project.isDirty) append(" •")
                                    },
                                    fontSize = 11.sp,
                                    color = ForktColors.TextSecondary,
                                    fontFamily = JetBrainsMonoFamily,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        },
                        actions = {
                            IconButton(
                                onClick = { vm.undo() },
                                enabled = vm.canUndo
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo")
                            }
                            IconButton(
                                onClick = { vm.redo() },
                                enabled = vm.canRedo
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo")
                            }
                            Box {
                                IconButton(onClick = { fileMenuExpanded = true }) {
                                    Icon(Icons.Default.FolderOpen, contentDescription = "Project File Menu")
                                }
                                DropdownMenu(
                                    expanded = fileMenuExpanded,
                                    onDismissRequest = { fileMenuExpanded = false },
                                    containerColor = ForktColors.BgElevated
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Open Roblox File (.rbxm/.rbxl/.rbxmx/.rbxlx)") },
                                        leadingIcon = { Icon(Icons.Default.FileOpen, null, tint = ForktColors.AccentCyan) },
                                        onClick = { fileMenuExpanded = false; onOpenFile() }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Save") },
                                        leadingIcon = { Icon(Icons.Default.Save, null, tint = ForktColors.AccentEmerald) },
                                        onClick = { fileMenuExpanded = false; onSaveQuick() }
                                    )
                                    HorizontalDivider(color = ForktColors.BorderSubtle)
                                    DropdownMenuItem(
                                        text = { Text("Export Place Binary (.rbxl)") },
                                        leadingIcon = { Icon(Icons.Default.SaveAs, null) },
                                        onClick = { fileMenuExpanded = false; onSaveAsFormat(RobloxFormat.RBXL) }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Export Place XML (.rbxlx)") },
                                        leadingIcon = { Icon(Icons.Default.SaveAs, null) },
                                        onClick = { fileMenuExpanded = false; onSaveAsFormat(RobloxFormat.RBXLX) }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Export Model Binary (.rbxm)") },
                                        leadingIcon = { Icon(Icons.Default.SaveAs, null) },
                                        onClick = { fileMenuExpanded = false; onSaveAsFormat(RobloxFormat.RBXM) }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Export Model XML (.rbxmx)") },
                                        leadingIcon = { Icon(Icons.Default.SaveAs, null) },
                                        onClick = { fileMenuExpanded = false; onSaveAsFormat(RobloxFormat.RBXMX) }
                                    )
                                    HorizontalDivider(color = ForktColors.BorderSubtle)
                                    DropdownMenuItem(
                                        text = { Text("New Baseplate Place") },
                                        leadingIcon = { Icon(Icons.Default.AddBox, null) },
                                        onClick = {
                                            fileMenuExpanded = false
                                            vm.loadTemplate(RobloxTemplates.createBaseplatePlace())
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("New Obby Starter Place") },
                                        leadingIcon = { Icon(Icons.Default.SportsScore, null) },
                                        onClick = {
                                            fileMenuExpanded = false
                                            vm.loadTemplate(RobloxTemplates.createObbyStarterPlace())
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("New Empty Model") },
                                        leadingIcon = { Icon(Icons.Default.Widgets, null) },
                                        onClick = {
                                            fileMenuExpanded = false
                                            vm.loadTemplate(RobloxTemplates.createEmptyModel())
                                        }
                                    )
                                }
                            }
                            // Roblox Account Avatar Pill
                            Box(
                                modifier = Modifier
                                    .padding(end = 4.dp)
                                    .clip(CircleShape)
                                    .clickable { vm.activeTab = StudioTab.CLOUD }
                                    .padding(4.dp)
                            ) {
                                val bmp = vm.avatarBitmap
                                if (bmp != null) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "Roblox Account",
                                        modifier = Modifier
                                            .size(26.dp)
                                            .clip(CircleShape)
                                            .border(1.dp, ForktColors.AccentEmerald, CircleShape)
                                    )
                                } else {
                                    Icon(
                                        Icons.Default.Cloud,
                                        contentDescription = "Roblox Cloud",
                                        tint = if (vm.robloxSession.isConnected) ForktColors.AccentEmerald else ForktColors.TextSecondary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                            IconButton(onClick = { vm.showCreditsDialog = true }) {
                                Icon(Icons.Default.Info, contentDescription = "Credits & About")
                            }
                        }
                    )
                    // Status Strip + Progress Bar
                    if (vm.isBusy) {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth().height(2.dp),
                            color = ForktColors.AccentCyan,
                            trackColor = ForktColors.BgPanel
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(ForktColors.BgPanel.copy(alpha = 0.7f))
                            .padding(horizontal = 14.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            vm.statusBanner,
                            fontSize = 11.sp,
                            color = ForktColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "@sukitovone · @forkt",
                            fontSize = 10.sp,
                            color = ForktColors.AccentCyan,
                            fontFamily = JetBrainsMonoFamily,
                            modifier = Modifier.clickable { vm.showCreditsDialog = true }
                        )
                    }
                }
            },
            bottomBar = {
                if (!isWide) {
                    NavigationBar(containerColor = ForktColors.BgPanel) {
                        StudioTab.entries.forEach { tab ->
                            NavigationBarItem(
                                selected = vm.activeTab == tab,
                                onClick = { vm.activeTab = tab },
                                icon = { Icon(iconForTab(tab), contentDescription = tab.label) },
                                label = { Text(tab.label, fontSize = 10.sp, maxLines = 1) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = ForktColors.AccentCyan,
                                    selectedTextColor = ForktColors.AccentCyan,
                                    indicatorColor = ForktColors.AccentBlue.copy(alpha = 0.22f)
                                )
                            )
                        }
                    }
                }
            }
        ) { padding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                if (isWide) {
                    NavigationRail(containerColor = ForktColors.BgPanel) {
                        Spacer(Modifier.height(8.dp))
                        StudioTab.entries.forEach { tab ->
                            NavigationRailItem(
                                selected = vm.activeTab == tab,
                                onClick = { vm.activeTab = tab },
                                icon = { Icon(iconForTab(tab), contentDescription = tab.label) },
                                label = { Text(tab.label, fontSize = 10.sp) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = ForktColors.AccentCyan,
                                    selectedTextColor = ForktColors.AccentCyan,
                                    indicatorColor = ForktColors.AccentBlue.copy(alpha = 0.22f)
                                )
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    if (isWide && vm.activeTab in setOf(StudioTab.EXPLORER, StudioTab.VIEWPORT, StudioTab.PROPERTIES)) DesktopLayout(vm)
                    else when (vm.activeTab) {
                        StudioTab.EXPLORER -> ExplorerPanel(vm)
                        StudioTab.VIEWPORT -> ViewportWithProperties(vm)
                        StudioTab.SCRIPT -> ScriptWorkspace(vm)
                        StudioTab.PROPERTIES -> PropertiesPanel(vm)
                        StudioTab.CLOUD -> CloudAndDocsPanel(vm)
                    }
                }
            }
        }
    }

    if (vm.showCreditsDialog) {
        CreditsDialog(
            onDismiss = { vm.showCreditsDialog = false }
        )
    }
}

@Composable
private fun CreditsAndAboutDialog(
    vm: StudioViewModel,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ForktColors.BgCard,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            Brush.linearGradient(listOf(ForktColors.AccentBlue, ForktColors.AccentCyan))
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.ViewInAr, null, tint = Color.White)
                }
                Column {
                    Text("Forkt Studio Mobile", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Text("Full Roblox Studio Mobile Edition · v1.0.0", fontSize = 11.sp, color = ForktColors.TextSecondary)
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = ForktColors.BgPanel),
                    shape = RoundedCornerShape(12.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, ForktColors.AccentBlue.copy(alpha = 0.4f))
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("CREDITS", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = ForktColors.AccentCyan, fontFamily = JetBrainsMonoFamily)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Developer", color = ForktColors.TextSecondary, fontSize = 13.sp)
                            Text("@sukitovone", fontWeight = FontWeight.Bold, color = Color.White, fontFamily = JetBrainsMonoFamily)
                        }
                        HorizontalDivider(color = ForktColors.BorderSubtle)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Pengembang By", color = ForktColors.TextSecondary, fontSize = 13.sp)
                            Text("@forkt", fontWeight = FontWeight.Bold, color = ForktColors.AccentCyan, fontFamily = JetBrainsMonoFamily)
                        }
                    }
                }

                Text(
                    "Capabilities:\n" +
                        "• Lossless Binary (.rbxm/.rbxl) & XML (.rbxmx/.rbxlx) codec\n" +
                        "• Interactive 3D Viewport, Explorer CRUD & Property Inspector\n" +
                        "• Luau Syntax Editor with Roblox Cloud Execution\n" +
                        "• Roblox OAuth 2.0 PKCE + Open Cloud API Integration & Docs",
                    fontSize = 12.sp,
                    color = ForktColors.TextSecondary
                )

                Text(
                    "Active Project: ${vm.project.displayName} (${vm.project.countInstances()} instances)",
                    fontSize = 11.sp,
                    fontFamily = JetBrainsMonoFamily,
                    color = ForktColors.AccentEmerald
                )
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text("Close") }
        }
    )
}

private fun iconForTab(tab: StudioTab): ImageVector = when (tab) {
    StudioTab.EXPLORER -> Icons.Default.AccountTree
    StudioTab.VIEWPORT -> Icons.Default.ViewInAr
    StudioTab.SCRIPT -> Icons.Default.Code
    StudioTab.PROPERTIES -> Icons.Default.Tune
    StudioTab.CLOUD -> Icons.Default.Cloud
}
