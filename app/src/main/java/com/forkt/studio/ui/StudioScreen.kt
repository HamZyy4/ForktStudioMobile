package com.forkt.studio.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forkt.studio.data.RobloxDocument
import com.forkt.studio.data.RobloxNode

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudioScreen(
    document: RobloxDocument?,
    status: String,
    onImport: () -> Unit,
    onExport: () -> Unit
) {
    Scaffold(
        containerColor = Color(0xFF101216),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Forkt Studio", fontWeight = FontWeight.Bold)
                        Text("Mobile Roblox Editor · 0.1.0", fontSize = 11.sp, color = Color.LightGray)
                    }
                },
                actions = { Icon(Icons.Default.Settings, contentDescription = "Settings", modifier = Modifier.padding(16.dp)) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xFF171B22))
            )
        },
        bottomBar = {
            NavigationBar(containerColor = Color(0xFF171B22)) {
                NavigationBarItem(selected = true, onClick = {}, icon = { Icon(Icons.Default.FileOpen, null) }, label = { Text("Explorer") })
                NavigationBarItem(selected = false, onClick = {}, icon = { Icon(Icons.Default.Code, null) }, label = { Text("Script") })
                NavigationBarItem(selected = false, onClick = {}, icon = { Icon(Icons.Default.Settings, null) }, label = { Text("Properties") })
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(vertical = 14.dp)
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = onImport, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.FileOpen, null); Spacer(Modifier.width(6.dp)); Text("Import")
                    }
                    OutlinedButton(onClick = onExport, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Save, null); Spacer(Modifier.width(6.dp)); Text("Export")
                    }
                }
            }
            item {
                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1A2029))) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("3D Viewport", fontWeight = FontWeight.SemiBold)
                        Box(
                            Modifier.fillMaxWidth().height(190.dp)
                                .background(Color(0xFF111820), RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("◇", fontSize = 42.sp, color = Color(0xFF9EADC2))
                                Text("3D renderer integration planned", color = Color.LightGray)
                                Text("Viewport foundation", fontSize = 11.sp, color = Color.Gray)
                            }
                        }
                    }
                }
            }
            item {
                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1A2029))) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Document", fontWeight = FontWeight.SemiBold)
                        Text(document?.displayName ?: "No file imported", color = Color.White)
                        Text(document?.kind?.label ?: "Supported: RBXM · RBXL · RBXMX · RBXLX", color = Color.LightGray, fontSize = 12.sp)
                        Text(status, color = Color(0xFFB8C7E0), fontSize = 12.sp)
                    }
                }
            }
            item { Text("Explorer", fontWeight = FontWeight.Bold, fontSize = 18.sp) }
            if (document == null || document.hierarchy.isEmpty()) {
                item {
                    Text(
                        if (document == null) "Import a Roblox file to inspect its hierarchy."
                        else "No readable XML hierarchy. Binary hierarchy decoding is not included yet.",
                        color = Color.Gray,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                }
            } else {
                items(document.hierarchy) { node -> TreeNode(node, 0) }
            }
            item {
                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1A2029))) {
                    Column(Modifier.padding(14.dp)) {
                        Text("Properties", fontWeight = FontWeight.SemiBold)
                        Text("Select an Instance to inspect its properties. Editing will be added in a later milestone.", color = Color.Gray, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun TreeNode(node: RobloxNode, depth: Int) {
    Column(Modifier.padding(start = (depth * 14).dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("◇", color = Color(0xFF9FB5D5), modifier = Modifier.padding(end = 8.dp))
            Text(node.name, color = Color.White, fontSize = 14.sp)
            Spacer(Modifier.width(8.dp))
            Text(node.className, color = Color.Gray, fontSize = 11.sp)
        }
        node.children.forEach { TreeNode(it, depth + 1) }
    }
}
