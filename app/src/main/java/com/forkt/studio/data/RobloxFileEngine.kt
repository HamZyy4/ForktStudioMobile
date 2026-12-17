package com.forkt.studio.data

import com.forkt.studio.data.model.RobloxPropertyValue
import com.forkt.studio.data.model.RobloxInstance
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
        return withServices(project).copy(sourceUriString = sourceUriString, isDirty = false)
    }

    private val services = listOf(
        "Workspace", "Players", "Lighting", "MaterialService", "ReplicatedFirst", "ReplicatedStorage",
        "ServerScriptService", "ServerStorage", "StarterGui", "StarterPack", "StarterPlayer",
        "Teams", "SoundService", "TextChatService"
    )
    private val playerFolders = listOf("StarterPlayerScripts", "StarterCharacterScripts")

    private fun make(name: String, service: Boolean, children: List<RobloxInstance> = emptyList()) = RobloxInstance(
        className = name, isService = service,
        properties = linkedMapOf("Name" to RobloxPropertyValue.StringVal(name)), children = children
    )

    /** Lengkapi service utama. Isi file model masuk ke Workspace. */
    private fun withServices(project: RobloxProject): RobloxProject {
        val model = project.format == RobloxFormat.RBXM || project.format == RobloxFormat.RBXMX
        val (existing, loose) = project.rootInstances.partition { !model || it.className in services }
        val all = existing.toMutableList()
        services.forEach { name ->
            if (all.none { it.className == name }) {
                val kids = if (name == "StarterPlayer") playerFolders.map { make(it, false) } else emptyList()
                all.add(make(name, true, kids))
            }
        }
        val i = all.indexOfFirst { it.className == "Workspace" }
        all[i] = all[i].copy(children = all[i].children + loose)
        return project.copy(rootInstances = all)
    }

    /** Saat ekspor model, buang pembungkus service. */
    private fun exportable(project: RobloxProject, format: RobloxFormat): RobloxProject {
        val out = project.copy(format = format)
        if (format != RobloxFormat.RBXM && format != RobloxFormat.RBXMX) return out
        return out.copy(rootInstances = out.rootInstances.flatMap { root ->
            if (!root.isService) listOf(root)
            else root.children.filterNot { it.className in playerFolders && it.children.isEmpty() }
        })
    }

    fun encodeProject(
        project: RobloxProject,
        targetFormat: RobloxFormat = project.format
    ): ByteArray {
        val effectiveFormat = if (targetFormat == RobloxFormat.UNKNOWN) RobloxFormat.RBXLX else targetFormat
        return if (effectiveFormat.isBinary) {
            RobloxBinaryCodec.encode(exportable(project, effectiveFormat))
        } else {
            RobloxXmlCodec.encode(exportable(project, effectiveFormat))
        }
    }

    fun suggestedFileName(project: RobloxProject, targetFormat: RobloxFormat = project.format): String {
        val base = project.displayName.substringBeforeLast('.', project.displayName).ifBlank { "ForktProject" }
        val ext = targetFormat.extension.ifBlank { "rbxlx" }
        return "$base.$ext"
    }
}
