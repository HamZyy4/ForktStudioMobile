package com.forkt.studio.ui.panels

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forkt.studio.data.model.RobloxPropertyValue
import com.forkt.studio.ui.StudioViewModel
import com.forkt.studio.ui.theme.ForktColors
import com.forkt.studio.ui.theme.JetBrainsMonoFamily

private val luauKeywords = setOf(
    "and", "break", "do", "else", "elseif", "end", "false", "for", "function",
    "if", "in", "local", "nil", "not", "or", "repeat", "return", "then", "true",
    "until", "while", "continue", "export", "type"
)

private val luauGlobals = setOf(
    "game", "workspace", "script", "plugin", "shared", "task", "math", "table",
    "string", "coroutine", "os", "debug", "utf8", "bit32", "Vector3", "Vector2",
    "CFrame", "Color3", "UDim", "UDim2", "Instance", "Enum", "TweenInfo",
    "NumberRange", "BrickColor", "Ray", "Rect", "print", "warn", "error",
    "pcall", "xpcall", "require", "pairs", "ipairs", "next", "select",
    "tonumber", "tostring", "typeof", "assert", "wait", "spawn", "delay"
)

private class LuauSyntaxTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        if (raw.length > 20_000) return TransformedText(text, OffsetMapping.Identity)
        val highlighted = buildAnnotatedString {
            append(raw)
            var i = 0
            val len = raw.length
            while (i < len) {
                val ch = raw[i]
                when {
                    // Single-line or block comments -- ...
                    ch == '-' && i + 1 < len && raw[i + 1] == '-' -> {
                        val start = i
                        if (i + 3 < len && raw[i + 2] == '[' && raw[i + 3] == '[') {
                            val endIdx = raw.indexOf("]]", i + 4)
                            i = if (endIdx >= 0) endIdx + 2 else len
                        } else {
                            while (i < len && raw[i] != '\n') i++
                        }
                        addStyle(SpanStyle(color = Color(0xFF6A788E)), start, i)
                    }
                    // Quoted string
                    ch == '"' || ch == '\'' -> {
                        val quote = ch
                        val start = i
                        i++
                        while (i < len) {
                            if (raw[i] == '\\' && i + 1 < len) {
                                i += 2
                            } else if (raw[i] == quote) {
                                i++
                                break
                            } else if (raw[i] == '\n') {
                                break
                            } else {
                                i++
                            }
                        }
                        addStyle(SpanStyle(color = Color(0xFF86EFAC)), start, i)
                    }
                    // Numbers
                    ch.isDigit() -> {
                        val start = i
                        while (i < len && (raw[i].isLetterOrDigit() || raw[i] == '.' || raw[i] == '_')) i++
                        addStyle(SpanStyle(color = Color(0xFFFBBF24)), start, i)
                    }
                    // Identifiers & Keywords
                    ch.isLetter() || ch == '_' -> {
                        val start = i
                        while (i < len && (raw[i].isLetterOrDigit() || raw[i] == '_')) i++
                        val word = raw.substring(start, i)
                        when {
                            word in luauKeywords ->
                                addStyle(SpanStyle(color = Color(0xFFF472B6), fontWeight = FontWeight.SemiBold), start, i)
                            word in luauGlobals ->
                                addStyle(SpanStyle(color = Color(0xFF38BDF8)), start, i)
                        }
                    }
                    else -> i++
                }
            }
        }
        return TransformedText(highlighted, OffsetMapping.Identity)
    }
}

@Composable
fun ScriptEditorPanel(
    vm: StudioViewModel,
    modifier: Modifier = Modifier
) {
    val scripts = remember(vm.project.rootInstances) { vm.project.collectScripts() }
    val activeScript = vm.activeScript()
    var showFindBar by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }
    var replaceQuery by remember { mutableStateOf("") }
    var showNewScriptMenu by remember { mutableStateOf(false) }

    var editorField by remember(activeScript?.uid) {
        val initial = activeScript?.scriptSource.orEmpty()
        mutableStateOf(TextFieldValue(initial, TextRange(initial.length)))
    }

    // Keep editor synced when an external action (e.g. API Docs insert) modifies the script
    LaunchedEffect(activeScript?.uid, activeScript?.scriptSource) {
        val latest = activeScript?.scriptSource.orEmpty()
        if (latest != editorField.text) {
            editorField = TextFieldValue(latest, TextRange(latest.length))
        }
    }

    fun insertSnippetAtCursor(snippet: String) {
        val cur = editorField
        val start = cur.selection.min.coerceIn(0, cur.text.length)
        val end = cur.selection.max.coerceIn(0, cur.text.length)
        val nextText = cur.text.substring(0, start) + snippet + cur.text.substring(end)
        val cursorPos = start + snippet.length
        editorField = TextFieldValue(nextText, TextRange(cursorPos))
        activeScript?.let { vm.updateScriptSource(it.uid, nextText) }
    }

    val syntaxTransformation = remember { LuauSyntaxTransformation() }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ForktColors.BgVoid)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Script Tabs Strip
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LazyRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(scripts, key = { it.uid }) { sc ->
                    val isSelected = sc.uid == activeScript?.uid
                    val tint = when (sc.className) {
                        "LocalScript" -> ForktColors.AccentCyan
                        "ModuleScript" -> ForktColors.AccentViolet
                        else -> ForktColors.AccentEmerald
                    }
                    FilterChip(
                        selected = isSelected,
                        onClick = { vm.openScriptInEditor(sc) },
                        leadingIcon = {
                            Icon(Icons.Default.Code, null, tint = tint, modifier = Modifier.size(15.dp))
                        },
                        label = {
                            Text(
                                sc.name,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = tint.copy(alpha = 0.18f),
                            containerColor = ForktColors.BgCard
                        )
                    )
                }
            }
            Box {
                FilledTonalIconButton(
                    onClick = { showNewScriptMenu = true },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = "New Script", modifier = Modifier.size(18.dp))
                }
                DropdownMenu(
                    expanded = showNewScriptMenu,
                    onDismissRequest = { showNewScriptMenu = false },
                    containerColor = ForktColors.BgElevated
                ) {
                    DropdownMenuItem(
                        text = { Text("New Server Script") },
                        leadingIcon = { Icon(Icons.Default.Description, null, tint = ForktColors.AccentEmerald) },
                        onClick = {
                            showNewScriptMenu = false
                            val parent = vm.project.rootInstances.firstOrNull { it.className == "ServerScriptService" }?.uid
                                ?: vm.selectedUid
                            vm.addInstance("Script", parent)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("New LocalScript") },
                        leadingIcon = { Icon(Icons.Default.Person, null, tint = ForktColors.AccentCyan) },
                        onClick = {
                            showNewScriptMenu = false
                            val parent = vm.project.rootInstances.firstOrNull { it.className == "StarterGui" }?.uid
                                ?: vm.selectedUid
                            vm.addInstance("LocalScript", parent)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("New ModuleScript") },
                        leadingIcon = { Icon(Icons.Default.Extension, null, tint = ForktColors.AccentViolet) },
                        onClick = {
                            showNewScriptMenu = false
                            val parent = vm.project.rootInstances.firstOrNull { it.className == "ReplicatedStorage" }?.uid
                                ?: vm.selectedUid
                            vm.addInstance("ModuleScript", parent)
                        }
                    )
                }
            }
        }

        if (activeScript == null) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(ForktColors.BgPanel)
                    .border(1.dp, ForktColors.BorderSubtle, RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                    Icon(Icons.Default.Code, null, tint = ForktColors.AccentEmerald, modifier = Modifier.size(44.dp))
                    Spacer(Modifier.height(10.dp))
                    Text("No Scripts in Project", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Spacer(Modifier.height(4.dp))
                    Text("Create a Script, LocalScript, or ModuleScript to start coding Luau.", color = ForktColors.TextSecondary, fontSize = 12.sp)
                    Spacer(Modifier.height(14.dp))
                    Button(onClick = {
                        val parent = vm.project.rootInstances.firstOrNull { it.className == "ServerScriptService" }?.uid
                            ?: vm.project.rootInstances.firstOrNull()?.uid
                        vm.addInstance("Script", parent)
                    }) {
                        Icon(Icons.Default.Add, null)
                        Spacer(Modifier.width(6.dp))
                        Text("Create Script")
                    }
                }
            }
        } else {
            // Editor Toolbar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(ForktColors.BgCard)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        activeScript.className,
                        fontSize = 11.sp,
                        fontFamily = JetBrainsMonoFamily,
                        color = ForktColors.AccentCyan
                    )
                    if (activeScript.className != "ModuleScript") {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Enabled", fontSize = 11.sp, color = ForktColors.TextSecondary)
                            Spacer(Modifier.width(4.dp))
                            Switch(
                                checked = !activeScript.isDisabled,
                                onCheckedChange = { enabled ->
                                    vm.updateProperty(
                                        activeScript.uid,
                                        "Disabled",
                                        RobloxPropertyValue.BoolVal(!enabled)
                                    )
                                },
                                modifier = Modifier.height(24.dp)
                            )
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    IconButton(
                        onClick = { vm.scriptFontSizeSp = (vm.scriptFontSizeSp - 1f).coerceAtLeast(10f) },
                        modifier = Modifier.size(30.dp)
                    ) {
                        Text("A-", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    IconButton(
                        onClick = { vm.scriptFontSizeSp = (vm.scriptFontSizeSp + 1f).coerceAtMost(20f) },
                        modifier = Modifier.size(30.dp)
                    ) {
                        Text("A+", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    IconButton(
                        onClick = { showFindBar = !showFindBar },
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(Icons.Default.FindReplace, contentDescription = "Find/Replace", modifier = Modifier.size(16.dp))
                    }
                    FilledTonalButton(
                        onClick = { vm.runScriptInRobloxCloud(editorField.text) },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                        modifier = Modifier.height(30.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = ForktColors.AccentEmerald.copy(alpha = 0.2f),
                            contentColor = ForktColors.AccentEmerald
                        )
                    ) {
                        Icon(Icons.Default.PlayArrow, null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("Cloud Run", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            // Find & Replace Bar
            AnimatedVisibility(visible = showFindBar) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(ForktColors.BgPanel)
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = findQuery,
                        onValueChange = { findQuery = it },
                        placeholder = { Text("Find", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = replaceQuery,
                        onValueChange = { replaceQuery = it },
                        placeholder = { Text("Replace", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        enabled = findQuery.isNotEmpty(),
                        onClick = {
                            val replaced = editorField.text.replace(findQuery, replaceQuery)
                            editorField = TextFieldValue(replaced, TextRange(replaced.length))
                            vm.updateScriptSource(activeScript.uid, replaced)
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp)
                    ) {
                        Text("All", fontSize = 11.sp)
                    }
                }
            }

            // Code Canvas with Line Numbers + Syntax Highlighting
            val scrollState = rememberScrollState()
            val lines = remember(editorField.text) { editorField.text.split('\n').size.coerceAtLeast(1) }

            val big = editorField.text.length > 30_000 || editorField.text.count { it == '\n' } > 800
            if (big) {
                // EditText native: hanya menggambar baris yang terlihat dan menggulir sendiri
                key(activeScript.uid) {
                    LargeScriptEditor(editorField, vm.scriptFontSizeSp.toFloat(), Modifier.weight(1f).fillMaxWidth()) {
                        editorField = it
                        vm.updateScriptSource(activeScript.uid, it.text)
                    }
                }
            } else {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF0C1018))
                    .border(1.dp, ForktColors.BorderSubtle, RoundedCornerShape(14.dp))
                    .verticalScroll(scrollState)
                    .padding(vertical = 10.dp)
            ) {
                // Gutter
                Column(
                    modifier = Modifier
                        .width(42.dp)
                        .padding(end = 8.dp),
                    horizontalAlignment = Alignment.End
                ) {
                    Text(
                        text = remember(lines) { (1..lines).joinToString("\n") },
                        color = ForktColors.TextMuted,
                        textAlign = androidx.compose.ui.text.style.TextAlign.End,
                        fontSize = vm.scriptFontSizeSp.sp,
                        lineHeight = (vm.scriptFontSizeSp * 1.42f).sp,
                        fontFamily = JetBrainsMonoFamily
                    )
                }
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .fillMaxHeight()
                        .background(ForktColors.BorderSubtle)
                )
                BasicTextField(
                    value = editorField,
                    onValueChange = { updated ->
                        editorField = updated
                        vm.updateScriptSource(activeScript.uid, updated.text)
                    },
                    textStyle = TextStyle(
                        color = ForktColors.TextPrimary,
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = vm.scriptFontSizeSp.sp,
                        lineHeight = (vm.scriptFontSizeSp * 1.42f).sp
                    ),
                    cursorBrush = SolidColor(ForktColors.AccentCyan),
                    visualTransformation = syntaxTransformation,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 10.dp)
                )
            }
            }

            // Mobile Luau Quick-Symbol Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val quickKeys = listOf(
                    "Tab" to "\t",
                    "local" to "local ",
                    "fn()" to "function()\n\t\nend",
                    "if/then" to "if  then\n\t\nend",
                    "Service" to "game:GetService(\"\")",
                    "task.wait" to "task.wait(1)",
                    "print" to "print()",
                    "()" to "()",
                    "{}" to "{}",
                    ":" to ":",
                    "=" to " = ",
                    "--" to "-- "
                )
                quickKeys.forEach { (label, insert) ->
                    SuggestionChip(
                        onClick = { insertSnippetAtCursor(insert) },
                        label = {
                            Text(
                                label,
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 11.sp,
                                color = ForktColors.AccentCyan
                            )
                        },
                        colors = SuggestionChipDefaults.suggestionChipColors(
                            containerColor = ForktColors.BgCard
                        ),
                        border = SuggestionChipDefaults.suggestionChipBorder(
                            enabled = true,
                            borderColor = ForktColors.BorderSubtle
                        )
                    )
                }
            }
        }
    }
}
