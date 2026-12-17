package com.forkt.studio.ui.panels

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

fun meshKey(n: RobloxInstance): String = meshId(n).orEmpty()

@Composable
fun AssetImportDialog(vm: StudioViewModel, onClose: () -> Unit) {
    var key by remember { mutableStateOf("") }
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
                OutlinedTextField(key, { key = it.trim() }, label = { Text("API key (legacy-asset:manage)") }, singleLine = true,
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
                    run {
                        val ids = mutableSetOf<String>()
                        fun walk(n: RobloxInstance) { meshId(n)?.let(ids::add); n.children.forEach(::walk) }
                        vm.project.rootInstances.forEach(::walk)
                        var ok = 0
                        for (m in ids) {
                            val mesh = withContext(Dispatchers.IO) { runCatching { AssetRepo.parseMesh(AssetRepo.download(m, key)) }.getOrNull() }
                            if (mesh != null) { AssetRepo.meshes[m] = mesh; ok++ }
                        }
                        "$ok dari ${ids.size} mesh dimuat"
                    }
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
                Text((if (browse) "▾ " else "▸ ") + "Explorer Script (${scripts.size})", fontWeight = FontWeight.Bold)
                current?.let { Text("${it.first} › ${it.second.name}", fontSize = 11.sp, color = ForktColors.TextSecondary) }
            }
        }
        if (browse) {
            LazyColumn(Modifier.weight(1f)) {
                scripts.groupBy { it.first }.forEach { (path, list) ->
                    item { Text("📁 $path", Modifier.padding(16.dp, 12.dp, 16.dp, 4.dp), color = ForktColors.AccentCyan, fontSize = 12.sp) }
                    items(list, key = { it.second.uid }) { (_, s) ->
                        Text("📄 ${s.name}  ·  ${s.className}",
                            Modifier.fillMaxWidth().clickable { vm.openScriptInEditor(s); browse = false }.padding(32.dp, 10.dp))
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
    LaunchedEffect(Unit) {
        if (!done) progress.animateTo(1f, tween(1400, easing = FastOutSlowInEasing))
        done = true
    }
    content()
    androidx.compose.animation.AnimatedVisibility(!done, exit = androidx.compose.animation.fadeOut(tween(350))) {
        Column(Modifier.fillMaxSize().background(Color(0xFF0B1020)), Arrangement.Center, Alignment.CenterHorizontally) {
            androidx.compose.foundation.Image(
                androidx.compose.ui.res.painterResource(com.forkt.studio.R.drawable.ic_logo), null,
                Modifier.size(128.dp).scale(0.7f + 0.3f * progress.value).clip(RoundedCornerShape(32.dp))
            )
            Spacer(Modifier.height(20.dp))
            Text("FORKT STUDIO", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Black, letterSpacing = 4.sp)
            Spacer(Modifier.height(24.dp))
            LinearProgressIndicator(progress = progress.value, Modifier.width(180.dp).clip(CircleShape))
        }
    }
}

@Composable
private fun rememberSaveableFlag() = androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }

@Composable
fun CreditsDialog(onDismiss: () -> Unit) {
    val uri = LocalUriHandler.current
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.clip(RoundedCornerShape(28.dp))
                .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFF1E1B4B), Color(0xFF0B1020))))
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(com.forkt.studio.R.drawable.ic_logo), null,
                Modifier.size(88.dp).clip(RoundedCornerShape(22.dp)))
            Text("Forkt Studio Mobile", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Black)
            Text("by ForktHubX · @sukitovone", color = Color(0xFFA5B4FC), fontSize = 13.sp)
            listOf(
                Triple("Saluran WhatsApp", "https://whatsapp.com/channel/0029VbDd3WGCnA7vWfsEBE3y", Color(0xFF16A34A)),
                Triple("Discord", "https://discord.gg/wCVUTHgsQV", Color(0xFF5865F2))
            ).forEach { (label, link, tint) ->
                Button(onClick = { uri.openUri(link) }, Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = tint)) { Text(label) }
            }
            TextButton(onClick = onDismiss) { Text("Tutup") }
        }
    }
}
