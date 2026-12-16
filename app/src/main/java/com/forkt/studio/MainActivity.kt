package com.forkt.studio

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.lifecycleScope
import com.forkt.studio.data.RobloxDocument
import com.forkt.studio.data.RobloxFileEngine
import com.forkt.studio.ui.StudioScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            var document by remember { mutableStateOf<RobloxDocument?>(null) }
            var status by remember { mutableStateOf("Ready. Import an RBXM or RBXL file to begin.") }

            val importLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocument()
            ) { uri: Uri? ->
                if (uri != null) {
                    lifecycleScope.launch {
                        runCatching {
                            val loaded = withContext(Dispatchers.IO) {
                                contentResolver.openInputStream(uri)?.use { input ->
                                    val bytes = input.readBytes()
                                    val name = queryDisplayName(uri) ?: "Imported.robxm"
                                    RobloxFileEngine.inspect(name, bytes)
                                } ?: error("Unable to open selected file.")
                            }
                            document = loaded
                            status = loaded.note
                        }.onFailure { status = "Import failed: ${it.message}" }
                    }
                }
            }

            val exportLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.CreateDocument("application/octet-stream")
            ) { uri: Uri? ->
                val current = document
                if (uri != null && current != null) {
                    lifecycleScope.launch {
                        runCatching {
                            withContext(Dispatchers.IO) {
                                contentResolver.openOutputStream(uri, "wt")?.use { it.write(current.bytes) }
                                    ?: error("Unable to create output file.")
                            }
                            status = "Export complete. Original file bytes were preserved."
                        }.onFailure { status = "Export failed: ${it.message}" }
                    }
                }
            }

            MaterialTheme(colorScheme = darkColorScheme(
                primary = Color(0xFFB8C7E0),
                background = Color(0xFF101216),
                surface = Color(0xFF1A1E25)
            )) {
                StudioScreen(
                    document = document,
                    status = status,
                    onImport = {
                        importLauncher.launch(arrayOf(
                            "application/octet-stream", "application/xml", "text/xml", "*/*"
                        ))
                    },
                    onExport = {
                        val current = document
                        if (current != null) {
                            val suggested = current.displayName.ifBlank { "ForktStudioExport.rbxm" }
                            exportLauncher.launch(suggested)
                        } else status = "Import a document before exporting."
                    }
                )
            }
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                    if (index >= 0) return cursor.getString(index)
                }
            }
        return uri.lastPathSegment
    }
}
