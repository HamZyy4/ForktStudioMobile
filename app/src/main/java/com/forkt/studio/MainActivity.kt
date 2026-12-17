package com.forkt.studio

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.*
import androidx.lifecycle.lifecycleScope
import com.forkt.studio.data.RobloxFileEngine
import com.forkt.studio.data.model.RobloxFormat
import com.forkt.studio.data.roblox.RobloxAccountSession
import com.forkt.studio.ui.StudioScreen
import com.forkt.studio.ui.StudioViewModel
import com.forkt.studio.ui.theme.ForktStudioTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    private val viewModel: StudioViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        handleIncomingIntent(intent)

        setContent {
            var pendingExportFormat by remember { mutableStateOf(RobloxFormat.RBXLX) }

            val openLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocument()
            ) { uri: Uri? ->
                if (uri != null) {
                    runCatching {
                        contentResolver.takePersistableUriPermission(
                            uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                        )
                    }
                    lifecycleScope.launch {
                        runCatching {
                            withContext(Dispatchers.IO) {
                                val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() }
                                    ?: error("Unable to open selected file.")
                                val name = queryDisplayName(uri) ?: "Project.rbxlx"
                                name to bytes
                            }
                        }.onSuccess { (name, bytes) ->
                            viewModel.importBytes(name, bytes, uri.toString())
                        }.onFailure { err ->
                            viewModel.log("ERROR", "Open failed: ${err.message}")
                        }
                    }
                }
            }

            val saveAsLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.CreateDocument("application/octet-stream")
            ) { uri: Uri? ->
                if (uri != null) {
                    val formatToWrite = pendingExportFormat
                    lifecycleScope.launch {
                        runCatching {
                            val encoded = withContext(Dispatchers.Default) {
                                viewModel.encodeProjectBytes(formatToWrite)
                            }
                            val savedName = withContext(Dispatchers.IO) {
                                contentResolver.openOutputStream(uri, "wt")?.use { it.write(encoded) }
                                    ?: error("Unable to write to target document.")
                                queryDisplayName(uri) ?: RobloxFileEngine.suggestedFileName(viewModel.project, formatToWrite)
                            }
                            savedName
                        }.onSuccess { savedName ->
                            viewModel.markSaved(savedName, formatToWrite, uri.toString())
                        }.onFailure { err ->
                            viewModel.log("ERROR", "Save As failed: ${err.message}")
                        }
                    }
                }
            }

            fun performQuickSave() {
                val existingUri = viewModel.project.sourceUriString?.let { Uri.parse(it) }
                if (existingUri != null) {
                    lifecycleScope.launch {
                        runCatching {
                            val encoded = withContext(Dispatchers.Default) {
                                viewModel.encodeProjectBytes(viewModel.project.format)
                            }
                            withContext(Dispatchers.IO) {
                                contentResolver.openOutputStream(existingUri, "wt")?.use { it.write(encoded) }
                                    ?: error("Permission denied for original URI; use Save As.")
                            }
                        }.onSuccess {
                            viewModel.markSaved()
                        }.onFailure {
                            // Fall back to CreateDocument chooser if provider denies overwrite
                            pendingExportFormat = viewModel.project.format
                            saveAsLauncher.launch(RobloxFileEngine.suggestedFileName(viewModel.project))
                        }
                    }
                } else {
                    pendingExportFormat = viewModel.project.format
                    saveAsLauncher.launch(RobloxFileEngine.suggestedFileName(viewModel.project))
                }
            }

            ForktStudioTheme {
                com.forkt.studio.ui.panels.Splash {
                StudioScreen(
                    vm = viewModel,
                    onOpenFile = {
                        openLauncher.launch(
                            arrayOf("application/octet-stream", "application/xml", "text/xml", "*/*")
                        )
                    },
                    onSaveQuick = { performQuickSave() },
                    onSaveAsFormat = { targetFormat ->
                        pendingExportFormat = targetFormat
                        saveAsLauncher.launch(
                            RobloxFileEngine.suggestedFileName(viewModel.project, targetFormat)
                        )
                    }
                )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.toString().startsWith(RobloxAccountSession.REDIRECT_URI)) {
            viewModel.handleOAuthRedirect(data)
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (index >= 0) return cursor.getString(index)
                }
            }
        return uri.lastPathSegment
    }
}
