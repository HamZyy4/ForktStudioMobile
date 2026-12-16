package com.forkt.studio.data

data class RobloxNode(
    val name: String,
    val className: String,
    val children: List<RobloxNode> = emptyList()
)

enum class RobloxFileKind(val extension: String, val label: String) {
    RBXM("rbxm", "Roblox Model (Binary)"),
    RBXL("rbxl", "Roblox Place (Binary)"),
    RBXMX("rbxmx", "Roblox Model (XML)"),
    RBXLX("rbxlx", "Roblox Place (XML)"),
    UNKNOWN("", "Unknown")
}

data class RobloxDocument(
    val displayName: String,
    val kind: RobloxFileKind,
    val bytes: ByteArray,
    val hierarchy: List<RobloxNode> = emptyList(),
    val note: String
)
