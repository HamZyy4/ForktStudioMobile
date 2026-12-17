package com.forkt.studio.ui.panels

import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forkt.studio.data.roblox.RobloxAccountSession
import com.forkt.studio.data.roblox.RobloxApiDocsRepository
import com.forkt.studio.data.roblox.RobloxAuthMode
import com.forkt.studio.ui.StudioViewModel
import com.forkt.studio.ui.theme.ForktColors
import com.forkt.studio.ui.theme.JetBrainsMonoFamily

private enum class CloudSubTab(val label: String) {
    CLOUD("Roblox Cloud"),
    DOCS("API Docs"),
    CONSOLE("Console")
}

@Composable
fun CloudAndDocsPanel(
    vm: StudioViewModel,
    modifier: Modifier = Modifier
) {
    var subTab by remember { mutableStateOf(CloudSubTab.CLOUD) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ForktColors.BgVoid)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Sub-Tab Switcher
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(ForktColors.BgPanel)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            CloudSubTab.entries.forEach { tab ->
                val selected = subTab == tab
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (selected) ForktColors.AccentBlue else Color.Transparent)
                        .clickable { subTab = tab }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        tab.label,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) Color.White else ForktColors.TextSecondary
                    )
                }
            }
        }

        when (subTab) {
            CloudSubTab.CLOUD -> RobloxCloudTab(vm)
            CloudSubTab.DOCS -> RobloxDocsTab(vm)
            CloudSubTab.CONSOLE -> ConsoleTab(vm)
        }
    }
}

@Composable
private fun RobloxCloudTab(vm: StudioViewModel) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val session = vm.robloxSession

    var authTab by remember { mutableIntStateOf(0) } // 0 = API Key, 1 = OAuth 2.0 PKCE
    var apiKeyInput by remember(session.apiKey) { mutableStateOf(session.apiKey) }
    var showApiKey by remember { mutableStateOf(false) }
    var usernameInput by remember(session.username) { mutableStateOf(session.username) }

    var clientIdInput by remember(session.oauthClientId) { mutableStateOf(session.oauthClientId) }
    var scopesInput by remember(session.oauthScopes) { mutableStateOf(session.oauthScopes) }

    var msgTopic by remember { mutableStateOf("GlobalAlert") }
    var msgBody by remember { mutableStateOf("Hello from Forkt Studio Mobile!") }

    var dsEntryKey by remember { mutableStateOf("") }
    var dsEntryJson by remember { mutableStateOf("{\"Coins\": 100}") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Connected Account Banner or Sign-In Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = ForktColors.BgCard),
                shape = RoundedCornerShape(14.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, ForktColors.BorderSubtle)
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            val bmp = vm.avatarBitmap
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "Roblox Avatar",
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .border(1.5.dp, ForktColors.AccentCyan, CircleShape)
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(ForktColors.AccentBlue.copy(alpha = 0.2f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.AccountCircle, null, tint = ForktColors.AccentCyan)
                                }
                            }
                            Column {
                                Text(
                                    if (session.isConnected) session.displayName.ifBlank { "Roblox Connected" }
                                    else "Connect Roblox Account",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp
                                )
                                Text(
                                    if (session.isConnected) {
                                        val handle = if (session.username.isNotBlank()) "@${session.username}" else "API Key"
                                        "$handle · ${session.mode.label}"
                                    } else "OAuth 2.0 PKCE or Open Cloud API Key",
                                    color = if (session.isConnected) ForktColors.AccentEmerald else ForktColors.TextSecondary,
                                    fontSize = 12.sp
                                )
                            }
                        }
                        if (session.isConnected) {
                            OutlinedButton(
                                onClick = { vm.disconnectRoblox() },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text("Disconnect", fontSize = 11.sp, color = ForktColors.AccentRose)
                            }
                        }
                    }

                    // Mode Switcher
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = authTab == 0,
                            onClick = { authTab = 0 },
                            label = { Text("Open Cloud API Key", fontSize = 11.sp) }
                        )
                        FilterChip(
                            selected = authTab == 1,
                            onClick = { authTab = 1 },
                            label = { Text("OAuth 2.0 (PKCE)", fontSize = 11.sp) }
                        )
                    }

                    if (authTab == 0) {
                        OutlinedTextField(
                            value = usernameInput,
                            onValueChange = { usernameInput = it },
                            label = { Text("Roblox Username or User ID (optional)") },
                            placeholder = { Text("e.g. Builderman or 156") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = apiKeyInput,
                            onValueChange = { apiKeyInput = it },
                            label = { Text("Roblox Open Cloud API Key (x-api-key)") },
                            singleLine = true,
                            visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { showApiKey = !showApiKey }) {
                                    Icon(
                                        if (showApiKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = "Toggle key"
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { vm.connectWithApiKey(apiKeyInput, usernameInput) },
                                enabled = apiKeyInput.isNotBlank() && !vm.isBusy,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.CloudDone, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Connect API Key")
                            }
                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Intent.ACTION_VIEW, Uri.parse("https://create.roblox.com/dashboard/credentials"))
                                        )
                                    }
                                }
                            ) {
                                Text("Get Key", fontSize = 12.sp)
                            }
                        }
                    } else {
                        Text(
                            "Register Redirect URI di Roblox Creator Hub → OAuth 2.0 Apps:",
                            fontSize = 11.sp,
                            color = ForktColors.TextSecondary
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(ForktColors.BgPanel)
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                RobloxAccountSession.REDIRECT_URI,
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 11.sp,
                                color = ForktColors.AccentCyan
                            )
                            IconButton(
                                onClick = { clipboard.setText(AnnotatedString(RobloxAccountSession.REDIRECT_URI)) },
                                modifier = Modifier.size(26.dp)
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = "Copy", modifier = Modifier.size(14.dp))
                            }
                        }
                        OutlinedTextField(
                            value = clientIdInput,
                            onValueChange = { clientIdInput = it },
                            label = { Text("OAuth 2.0 Client ID") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = scopesInput,
                            onValueChange = { scopesInput = it },
                            label = { Text("Scopes") },
                            maxLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = {
                                val authUri = vm.beginOAuthLogin(clientIdInput, scopesInput)
                                CustomTabsIntent.Builder().build().launchUrl(context, authUri)
                            },
                            enabled = clientIdInput.isNotBlank(),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Login, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Sign In with Roblox OAuth 2.0")
                        }
                    }
                }
            }
        }

        // Experiences List (if fetched)
        if (vm.userExperiences.isNotEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = ForktColors.BgCard),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Your Roblox Experiences", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            IconButton(onClick = { vm.refreshUserExperiences() }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Default.Refresh, contentDescription = "Refresh", modifier = Modifier.size(16.dp))
                            }
                        }
                        vm.userExperiences.forEach { exp ->
                            val isSelected = exp.universeId == vm.selectedUniverseId
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isSelected) ForktColors.AccentBlue.copy(alpha = 0.16f) else ForktColors.BgPanel)
                                    .clickable {
                                        vm.selectedUniverseId = exp.universeId
                                        vm.selectedPlaceId = exp.rootPlaceId
                                    }
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(exp.name, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        "Universe ${exp.universeId} · Place ${exp.rootPlaceId} · ${exp.visits} visits",
                                        fontSize = 10.sp,
                                        fontFamily = JetBrainsMonoFamily,
                                        color = ForktColors.TextSecondary
                                    )
                                }
                                if (isSelected) {
                                    Icon(Icons.Default.CheckCircle, null, tint = ForktColors.AccentCyan, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        // Place Publishing Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = ForktColors.BgCard),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Publish Place to Roblox Cloud", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text(
                        "Uploads the current open project directly via apis.roblox.com/universes/v1.",
                        color = ForktColors.TextSecondary,
                        fontSize = 11.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = vm.selectedUniverseId,
                            onValueChange = { vm.selectedUniverseId = it },
                            label = { Text("Universe ID", fontSize = 11.sp) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = vm.selectedPlaceId,
                            onValueChange = { vm.selectedPlaceId = it },
                            label = { Text("Place ID", fontSize = 11.sp) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { vm.publishCurrentPlaceToRoblox(publishLive = true) },
                            enabled = session.isConnected && !vm.isBusy,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.CloudUpload, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Publish Live", fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = { vm.publishCurrentPlaceToRoblox(publishLive = false) },
                            enabled = session.isConnected && !vm.isBusy,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Save Version", fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        // DataStores v2 Browser
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = ForktColors.BgCard),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Open Cloud DataStores v2", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        FilledTonalButton(
                            onClick = { vm.loadDataStores() },
                            enabled = session.isConnected && !vm.isBusy,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                        ) {
                            Text("Fetch Stores", fontSize = 11.sp)
                        }
                    }
                    if (vm.dataStores.isNotEmpty()) {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            vm.dataStores.forEach { ds ->
                                FilterChip(
                                    selected = ds.id == vm.selectedDataStoreId,
                                    onClick = { vm.loadDataStoreEntries(ds.id) },
                                    label = { Text(ds.id, fontSize = 11.sp) }
                                )
                            }
                        }
                    }
                    vm.dataStoreEntries.forEach { entry ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(ForktColors.BgPanel)
                                .clickable {
                                    dsEntryKey = entry.id
                                    dsEntryJson = entry.valueJson
                                }
                                .padding(8.dp)
                        ) {
                            Text(entry.id, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = ForktColors.AccentCyan)
                            Text(entry.valueJson, fontFamily = JetBrainsMonoFamily, fontSize = 11.sp, color = ForktColors.TextSecondary, maxLines = 2)
                        }
                    }
                    if (vm.selectedDataStoreId.isNotBlank()) {
                        OutlinedTextField(
                            value = dsEntryKey,
                            onValueChange = { dsEntryKey = it },
                            label = { Text("Entry Key", fontSize = 11.sp) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = dsEntryJson,
                            onValueChange = { dsEntryJson = it },
                            label = { Text("JSON Value", fontSize = 11.sp) },
                            textStyle = LocalTextStyle.current.copy(fontFamily = JetBrainsMonoFamily, fontSize = 12.sp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = { vm.writeDataStoreEntry(vm.selectedDataStoreId, dsEntryKey, dsEntryJson) },
                            enabled = dsEntryKey.isNotBlank() && !vm.isBusy,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Save Entry to DataStore", fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        // MessagingService Broadcast
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = ForktColors.BgCard),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("MessagingService Broadcast", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    OutlinedTextField(
                        value = msgTopic,
                        onValueChange = { msgTopic = it },
                        label = { Text("Topic", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = msgBody,
                        onValueChange = { msgBody = it },
                        label = { Text("Message Payload", fontSize = 11.sp) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    FilledTonalButton(
                        onClick = { vm.sendMessagingBroadcast(msgTopic, msgBody) },
                        enabled = session.isConnected && !vm.isBusy,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Campaign, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Publish Live Message", fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun RobloxDocsTab(vm: StudioViewModel) {
    val context = LocalContext.current
    var search by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }
    var expandedId by remember { mutableStateOf<String?>(null) }

    val filtered = remember(search, selectedCategory) {
        RobloxApiDocsRepository.entries.filter { doc ->
            val catOk = selectedCategory == "All" || doc.category == selectedCategory
            val qOk = search.isBlank() ||
                doc.title.contains(search, ignoreCase = true) ||
                doc.summary.contains(search, ignoreCase = true) ||
                doc.endpointOrSignature.contains(search, ignoreCase = true)
            catOk && qOk
        }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            placeholder = { Text("Search Roblox API & Open Cloud Docs...", fontSize = 13.sp) },
            leadingIcon = { Icon(Icons.Default.Search, null, modifier = Modifier.size(18.dp)) },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        )
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            RobloxApiDocsRepository.categories.forEach { cat ->
                FilterChip(
                    selected = selectedCategory == cat,
                    onClick = { selectedCategory = cat },
                    label = { Text(cat, fontSize = 11.sp) }
                )
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(filtered, key = { it.id }) { doc ->
                val isExpanded = expandedId == doc.id
                Card(
                    colors = CardDefaults.cardColors(containerColor = ForktColors.BgCard),
                    shape = RoundedCornerShape(12.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, ForktColors.BorderSubtle),
                    modifier = Modifier.clickable { expandedId = if (isExpanded) null else doc.id }
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(doc.title, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text(doc.category, color = ForktColors.AccentCyan, fontSize = 10.sp, fontFamily = JetBrainsMonoFamily)
                            }
                            Icon(
                                if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = null,
                                tint = ForktColors.TextSecondary
                            )
                        }
                        Text(doc.summary, color = ForktColors.TextSecondary, fontSize = 12.sp)
                        Text(
                            doc.endpointOrSignature,
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 11.sp,
                            color = ForktColors.AccentAmber,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(ForktColors.BgPanel)
                                .padding(8.dp)
                        )
                        if (isExpanded) {
                            Text(
                                doc.codeSnippet,
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 11.sp,
                                color = Color(0xFF86EFAC),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFF0C1018))
                                    .padding(10.dp)
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { vm.insertDocSnippetIntoActiveScript(doc.codeSnippet) },
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(vertical = 6.dp)
                                ) {
                                    Icon(Icons.Default.Code, null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Insert to Script", fontSize = 11.sp)
                                }
                                OutlinedButton(
                                    onClick = {
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(doc.docsUrl)))
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Icon(Icons.Default.OpenInNew, null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Docs", fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConsoleTab(vm: StudioViewModel) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Studio Output & Cloud Logs", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            TextButton(onClick = { vm.clearLogs() }) {
                Text("Clear", fontSize = 12.sp)
            }
        }
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF0C1018))
                .border(1.dp, ForktColors.BorderSubtle, RoundedCornerShape(12.dp))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items(vm.consoleLogs) { line ->
                val color = when (line.level) {
                    "ERROR" -> ForktColors.AccentRose
                    "WARN" -> ForktColors.AccentAmber
                    "CLOUD" -> ForktColors.AccentCyan
                    else -> ForktColors.TextPrimary
                }
                Text(
                    text = "[${line.timestamp}] [${line.level}] ${line.message}",
                    color = color,
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 11.sp
                )
            }
        }
    }
}
