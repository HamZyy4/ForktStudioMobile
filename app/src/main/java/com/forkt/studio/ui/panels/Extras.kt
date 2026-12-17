package com.forkt.studio.ui.panels

import androidx.compose.foundation.horizontalScroll
import com.forkt.studio.data.AssetRepo
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.window.*
import androidx.compose.ui.text.font.FontWeight
import kotlinx.coroutines.*
import com.forkt.studio.data.*
import com.forkt.studio.data.model.*
import com.forkt.studio.ui.StudioViewModel
import com.forkt.studio.ui.theme.ForktColors

private fun meshId(n: RobloxInstance): String? =
    (n.properties["MeshId"] ?: n.properties["MeshContent"])?.toString()?.let { Regex("\\d{5,}").find(it)?.value }

fun meshKey(n: RobloxInstance): String {
    meshId(n)?.let { if (AssetRepo.meshes.containsKey(it)) return it }
    val special = n.children.firstOrNull { it.className == "SpecialMesh" }
    if (special != null) {
        meshId(special)?.let { if (AssetRepo.meshes.containsKey(it)) return it }
        return when ((special.properties["MeshType"] as? RobloxPropertyValue.EnumVal)?.value ?: 0) {
            0 -> "head"; 2 -> "wedge"; 3 -> "ball"; 4 -> "head"; else -> ""
        }
    }
    if (n.className == "WedgePart") return "wedge"
    return when ((n.properties["shape"] as? RobloxPropertyValue.EnumVal)?.value) { 0 -> "ball"; 2 -> "cyl"; else -> "" }
}

suspend fun loadSceneMeshes(vm: StudioViewModel, key: String): String {
    val ids = mutableSetOf<String>()
    fun walk(n: RobloxInstance) { meshId(n)?.let(ids::add); n.children.forEach(::walk) }
    vm.project.rootInstances.forEach(::walk)
    var error = ""
    for (m in ids.filterNot(AssetRepo.meshes::containsKey)) {
        try {
            AssetRepo.meshes[m] = withContext(Dispatchers.IO) { AssetRepo.parseMesh(AssetRepo.download(m, key)) }
        } catch (e: CancellationException) { throw e } catch (e: Exception) { error = "\nMesh $m: ${e.message}" }
    }
    return "${ids.count(AssetRepo.meshes::containsKey)} dari ${ids.size} mesh dimuat$error"
}

@Composable
fun AssetImportDialog(vm: StudioViewModel, onClose: () -> Unit) {
    var key by remember { mutableStateOf(AssetRepo.apiKey) }
    var id by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun run(block: suspend () -> String) {
        busy = true
        status = "Memuat..."
        scope.launch {
            status = try { block() } catch (e: CancellationException) { throw e } catch (e: Exception) { "Gagal: ${e.message}" }
            busy = false
        }
    }
    AlertDialog(
        onDismissRequest = onClose,
        containerColor = ForktColors.BgCard,
        title = { Text("Asset Roblox") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(key, { key = it.trim(); AssetRepo.apiKey = key }, label = { Text("API key (legacy-asset:manage)") }, singleLine = true,
                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation())
                OutlinedTextField(id, { id = it.filter(Char::isDigit) }, label = { Text("Model Asset ID") }, singleLine = true)
                Button(enabled = !busy && key.isNotEmpty() && id.isNotEmpty(), onClick = {
                    run {
                        val roots = withContext(Dispatchers.IO) {
                            val bytes = AssetRepo.download(id, key)
                            val name = if (String(bytes, 0, minOf(8, bytes.size)) == "<roblox!") "asset.rbxm" else "asset.rbxmx"
                            RobloxFileEngine.openProject(name, bytes, null).rootInstances
                                .first { it.className == "Workspace" }.children
                        }
                        vm.importModel(roots)
                        "${roots.size} objek masuk ke Workspace"
                    }
                }) { Text("Import model") }
                OutlinedButton(enabled = !busy && key.isNotEmpty(), onClick = {
                    run { loadSceneMeshes(vm, key) }
                }) { Text("Muat mesh di preview") }
                Text(status, fontSize = 12.sp)
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Tutup") } }
    )
}

/** Explorer script + editor. */
@Composable
fun ScriptWorkspace(vm: StudioViewModel) {
    var browse by remember { mutableStateOf(false) }
    val scripts = remember(vm.project.rootInstances) {
        val out = mutableListOf<Pair<String, RobloxInstance>>()
        fun walk(n: RobloxInstance, path: String) {
            if (n.isScript) out.add(path to n)
            n.children.forEach { walk(it, if (path.isEmpty()) n.name else "$path › ${n.name}") }
        }
        vm.project.rootInstances.forEach { walk(it, "") }
        out
    }
    val current = scripts.firstOrNull { it.second.uid == vm.activeScriptUid }
    Column(Modifier.fillMaxSize()) {
        Surface(color = ForktColors.BgPanel, onClick = { browse = !browse }) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text((if (browse) "▾ " else "▸ ") + "Explorer Script (${scripts.size})", color = Color.White, fontWeight = FontWeight.Bold)
                current?.let { Text("${it.first} › ${it.second.name}", fontSize = 11.sp, color = ForktColors.TextSecondary) }
            }
        }
        if (browse) {
            LazyColumn(Modifier.weight(1f)) {
                scripts.groupBy { it.first }.forEach { (path, list) ->
                    item { Text("📁 $path", Modifier.padding(16.dp, 12.dp, 16.dp, 4.dp), color = ForktColors.AccentCyan, fontSize = 12.sp) }
                    items(list, key = { it.second.uid }) { (_, s) ->
                        Text("📄 ${s.name}  ·  ${s.className}", color = Color.White,
                            modifier = Modifier.fillMaxWidth().clickable { vm.openScriptInEditor(s); browse = false }.padding(32.dp, 10.dp))
                    }
                }
            }
        } else ScriptEditorPanel(vm, Modifier.weight(1f))
    }
}

@Composable
fun GuiPreviewDialog(vm: StudioViewModel, onClose: () -> Unit) {
    val gui = vm.project.rootInstances.firstOrNull { it.className == "StarterGui" }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxWidth().background(ForktColors.BgPanel).padding(8.dp)) {
            Text("Preview StarterGui (800×450)", fontWeight = FontWeight.Bold)
            BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Color(0xFF3B4A63)).clipToBounds()) {
                val k = maxWidth.value / 800f
                gui?.children?.forEach { GuiNode(it, 800f, 450f, k) }
            }
            TextButton(onClick = onClose) { Text("Tutup") }
        }
    }
}

@Composable
private fun GuiNode(n: RobloxInstance, pw: Float, ph: Float, k: Float) {
    val p = n.properties
    if ((p["Visible"] as? RobloxPropertyValue.BoolVal)?.value == false) return
    if (n.className == "ScreenGui" || n.className == "Folder") {
        n.children.forEach { GuiNode(it, pw, ph, k) }
        return
    }
    val size = p["Size"] as? RobloxPropertyValue.UDim2Val ?: return
    val pos = p["Position"] as? RobloxPropertyValue.UDim2Val
    val anchor = p["AnchorPoint"] as? RobloxPropertyValue.Vector2Val
    val w = (pw * size.xScale + size.xOffset).coerceAtLeast(0f)
    val h = (ph * size.yScale + size.yOffset).coerceAtLeast(0f)
    val x = pw * (pos?.xScale ?: 0f) + (pos?.xOffset ?: 0) - w * (anchor?.x ?: 0f)
    val y = ph * (pos?.yScale ?: 0f) + (pos?.yOffset ?: 0) - h * (anchor?.y ?: 0f)
    fun color(name: String, fallback: Color) = when (val c = p[name]) {
        is RobloxPropertyValue.Color3Val -> Color(c.r.coerceIn(0f, 1f), c.g.coerceIn(0f, 1f), c.b.coerceIn(0f, 1f))
        else -> fallback
    }
    val alpha = 1f - ((p["BackgroundTransparency"] as? RobloxPropertyValue.Float32Val)?.value ?: 0f).coerceIn(0f, 1f)
    Box(
        Modifier.wrapContentSize(Alignment.TopStart, unbounded = true).offset((x * k).dp, (y * k).dp).requiredSize((w * k).dp, (h * k).dp)
            .background(color("BackgroundColor3", Color(0xFFA3A2A5)).copy(alpha = alpha)),
    ) {
        (p["Text"] as? RobloxPropertyValue.StringVal)?.let {
            Text(it.value, Modifier.align(Alignment.Center), color = color("TextColor3", Color.Black), fontSize = (14 * k).sp)
        }
        n.children.forEach { GuiNode(it, w, h, k) }
    }
}

@Composable
fun Splash(content: @Composable () -> Unit) {
    var done by rememberSaveableFlag()
    val progress = remember { Animatable(0f) }
    val pulse = rememberInfiniteTransition(label = "pulse").animateFloat(
        0.92f, 1.06f, infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "p"
    )
    LaunchedEffect(Unit) {
        if (!done) progress.animateTo(1f, tween(2000, easing = FastOutSlowInEasing))
        done = true
    }
    content()
    androidx.compose.animation.AnimatedVisibility(!done, exit = androidx.compose.animation.fadeOut(tween(400))) {
        Box(
            Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFF0B1022), Color(0xFF070912), Color(0xFF1A0F33)))),
            contentAlignment = Alignment.Center
        ) {
            Box(Modifier.size(260.dp).scale(pulse.value).background(
                androidx.compose.ui.graphics.Brush.radialGradient(listOf(Color(0x552563EB), Color.Transparent)), CircleShape))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                androidx.compose.foundation.Image(
                    androidx.compose.ui.res.painterResource(com.forkt.studio.R.drawable.ic_logo), null,
                    Modifier.size(104.dp).scale(pulse.value).clip(RoundedCornerShape(28.dp))
                )
                Spacer(Modifier.height(22.dp))
                Text("FORKT STUDIO", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Black, letterSpacing = 6.sp)
                Text("Roblox editor for mobile", color = Color(0xFF94A3B8), fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                Spacer(Modifier.height(28.dp))
                LinearProgressIndicator(progress = progress.value, Modifier.width(220.dp).height(4.dp).clip(CircleShape),
                    color = Color(0xFF60A5FA), trackColor = Color(0xFF1E293B))
                Text(
                    when { progress.value < 0.35f -> "Memuat engine..."; progress.value < 0.7f -> "Menyiapkan viewport 3D..."; else -> "Hampir siap..." },
                    color = Color(0xFF64748B), fontSize = 11.sp, modifier = Modifier.padding(top = 10.dp)
                )
            }
        }
    }
}

@Composable
private fun rememberSaveableFlag() = androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }

private val changelog = listOf(
    "Terbaru" to listOf("Tab pindah ke bar atas (tanpa rail samping), area kerja lebih lebar", "Enum (Material, Font, Surface, dll) jadi dropdown bernama, Explorer dengan garis kedalaman, viewport membuang objek di luar layar", "Properti dikelompokkan seperti Studio, tombol + untuk properti yang belum ada", "Kamera dan gizmo Move/Scale/Rotate dengan sentuhan: 1 jari putar, 2 jari geser dan zoom, ketuk dua kali untuk fokus", "Layout landscape ala Studio desktop, kamera pan/fokus/WASD, tema gelap gradien", "Area ketik editor baru: nomor baris, sorot baris aktif, auto-indent, Undo/Redo", "Color picker untuk properti warna", "Nama script di Explorer Script terlihat", "Bentuk Head, Ball, Cylinder, Wedge di preview", "SpecialMesh didukung, mesh dimuat otomatis", "Properti bawaan GUI dan lampu"),
    "Sebelumnya" to listOf("Impor model lewat Asset ID", "Explorer Script dan preview StarterGui", "Service utama selalu ada", "Editor native untuk script besar")
)

@Composable
fun CreditsDialog(onDismiss: () -> Unit) {
    val uri = LocalUriHandler.current
    var logs by remember { mutableStateOf(false) }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.clip(RoundedCornerShape(28.dp)).background(Color(0xFF0F1224)).animateContentSize()
        ) {
            Row(
                Modifier.fillMaxWidth()
                    .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFF2563EB), Color(0xFF7C3AED))))
                    .padding(20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(com.forkt.studio.R.drawable.ic_logo), null,
                    Modifier.size(64.dp).clip(RoundedCornerShape(18.dp)))
                Column(Modifier.padding(start = 14.dp)) {
                    Text("Forkt Studio", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Black)
                    Text("ForktHubX · @sukitovone", color = Color(0xFFDDE3FF), fontSize = 12.sp)
                }
            }
            Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !logs, onClick = { logs = false }, label = { Text("Tentang") })
                FilterChip(selected = logs, onClick = { logs = true }, label = { Text("Change Log") })
            }
            Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                if (logs) changelog.forEach { (title, items) ->
                    Text(title, color = Color(0xFFA5B4FC), fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 6.dp))
                    items.forEach { Text("•  $it", color = Color.White, fontSize = 13.sp) }
                } else {
                    Text("Editor file Roblox di Android. Ikuti komunitas kami:", color = Color.White, fontSize = 13.sp)
                    listOf(
                        Triple("Saluran WhatsApp", "https://whatsapp.com/channel/0029VbDd3WGCnA7vWfsEBE3y", Color(0xFF16A34A)),
                        Triple("Server Discord", "https://discord.gg/wCVUTHgsQV", Color(0xFF5865F2))
                    ).forEach { (label, link, tint) ->
                        Button(onClick = { uri.openUri(link) }, Modifier.fillMaxWidth().padding(top = 8.dp),
                            shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.buttonColors(containerColor = tint)) { Text(label) }
                    }
                }
            }
            TextButton(onClick = onDismiss, Modifier.align(Alignment.End).padding(8.dp)) { Text("Tutup") }
        }
    }
}

/** Layout ala Roblox Studio desktop: Explorer | Viewport | Properties. */
@Composable
fun DesktopLayout(vm: StudioViewModel) {
    var askAsset by remember { mutableStateOf(false) }
    var askImport by remember { mutableStateOf(false) }
    var showGui by remember { mutableStateOf(false) }
    var plugin by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxSize()) {
        Box(Modifier.width(250.dp).fillMaxHeight().background(ForktColors.BgPanel)) { ExplorerPanel(vm) }
        Box(Modifier.width(1.dp).fillMaxHeight().background(ForktColors.BorderSubtle))
        Column(Modifier.weight(1f).fillMaxHeight()) {
            Row(Modifier.fillMaxWidth().background(ForktColors.BgPanel).horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp)) {
                Box {
                    TextButton(onClick = { plugin = true }) { Text("Plugin") }
                    DropdownMenu(plugin, onDismissRequest = { plugin = false }) {
                        listOf("Anchor semua" to ("Anchored" to true), "Unanchor semua" to ("Anchored" to false),
                            "Matikan collision" to ("CanCollide" to false), "Nyalakan collision" to ("CanCollide" to true))
                            .forEach { (label, p) -> DropdownMenuItem(text = { Text(label) }, onClick = { vm.setAllParts(p.first, p.second); plugin = false }) }
                    }
                }
                TextButton(onClick = { askAsset = true }) { Text("+ ID") }
                TextButton(onClick = { askImport = true }) { Text("Asset") }
                TextButton(onClick = { showGui = true }) { Text("GUI") }
            }
            LaunchedEffect(vm.project.rootInstances) {
                if (AssetRepo.apiKey.isNotEmpty()) loadSceneMeshes(vm, AssetRepo.apiKey)
            }
            Box(Modifier.weight(1f).fillMaxWidth()) { Viewport3DPanel(vm) }
        }
        Box(Modifier.width(1.dp).fillMaxHeight().background(ForktColors.BorderSubtle))
        Box(Modifier.width(290.dp).fillMaxHeight().background(ForktColors.BgPanel)) { PropertiesPanel(vm) }
    }
    if (askAsset) AssetDialog(vm) { askAsset = false }
    if (askImport) AssetImportDialog(vm) { askImport = false }
    if (showGui) GuiPreviewDialog(vm) { showGui = false }
}

/** Tab di bar atas, menggantikan NavigationRail agar area kerja lebih lega. */
@Composable
fun TabPills(vm: StudioViewModel) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        com.forkt.studio.ui.StudioTab.entries.forEach { tab ->
            val on = vm.activeTab == tab
            Text(
                tab.label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                color = if (on) Color.White else Color(0xFF94A3B8),
                modifier = Modifier.clip(RoundedCornerShape(50))
                    .background(if (on) androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(Color(0xFF2563EB), Color(0xFF7C3AED))) else androidx.compose.ui.graphics.SolidColor(Color.Transparent))
                    .clickable { vm.activeTab = tab }
                    .padding(horizontal = 14.dp, vertical = 7.dp)
            )
        }
    }
}
