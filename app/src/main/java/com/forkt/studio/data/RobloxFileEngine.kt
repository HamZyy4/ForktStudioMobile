package com.forkt.studio.data

import com.forkt.studio.data.codec.RobloxBinaryCodec
import com.forkt.studio.data.codec.RobloxXmlCodec
import com.forkt.studio.data.model.RobloxFormat
import com.forkt.studio.data.model.RobloxProject
import java.util.Locale

object RobloxFileEngine {

    fun detectFormat(displayName: String, bytes: ByteArray): RobloxFormat {
        if (RobloxBinaryCodec.isBinaryRoblox(bytes)) {
            val ext = displayName.substringAfterLast('.', "").lowercase(Locale.ROOT)
            return if (ext == "rbxl") RobloxFormat.RBXL else RobloxFormat.RBXM
        }
        val head = bytes.take(256).toByteArray().toString(Charsets.UTF_8).trimStart()
        val ext = displayName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        if (head.startsWith("<roblox")) {
            return when (ext) {
                "rbxlx" -> RobloxFormat.RBXLX
                "rbxmx" -> RobloxFormat.RBXMX
                else -> if (head.contains("Workspace") || head.contains("ServerScriptService")) {
                    RobloxFormat.RBXLX
                } else {
                    RobloxFormat.RBXMX
                }
            }
        }
        return when (ext) {
            "rbxm" -> RobloxFormat.RBXM
            "rbxl" -> RobloxFormat.RBXL
            "rbxmx" -> RobloxFormat.RBXMX
            "rbxlx" -> RobloxFormat.RBXLX
            else -> RobloxFormat.UNKNOWN
        }
    }

    fun openProject(
        displayName: String,
        bytes: ByteArray,
        sourceUriString: String? = null
    ): RobloxProject {
        val format = detectFormat(displayName, bytes)
        val project = when (format) {
            RobloxFormat.RBXM, RobloxFormat.RBXL -> {
                RobloxBinaryCodec.decode(displayName, bytes, format)
            }
            RobloxFormat.RBXMX, RobloxFormat.RBXLX -> {
                RobloxXmlCodec.decode(displayName, bytes, format)
            }
            RobloxFormat.UNKNOWN -> {
                // Attempt XML decode if text looks like XML, otherwise fail cleanly
                val head = bytes.take(64).toByteArray().toString(Charsets.UTF_8).trimStart()
                if (head.startsWith("<")) {
                    RobloxXmlCodec.decode(displayName, bytes, RobloxFormat.RBXMX)
                } else {
                    error("Unrecognized Roblox file format for '$displayName'")
                }
            }
        }
        return project.copy(sourceUriString = sourceUriString, isDirty = false)
    }

    fun encodeProject(
        project: RobloxProject,
        targetFormat: RobloxFormat = project.format
    ): ByteArray {
        val effectiveFormat = if (targetFormat == RobloxFormat.UNKNOWN) RobloxFormat.RBXLX else targetFormat
        return if (effectiveFormat.isBinary) {
            RobloxBinaryCodec.encode(project.copy(format = effectiveFormat))
        } else {
            RobloxXmlCodec.encode(project.copy(format = effectiveFormat))
        }
    }

    fun suggestedFileName(project: RobloxProject, targetFormat: RobloxFormat = project.format): String {
        val base = project.displayName.substringBeforeLast('.', project.displayName).ifBlank { "ForktProject" }
        val ext = targetFormat.extension.ifBlank { "rbxlx" }
        return "$base.$ext"
    }
}
