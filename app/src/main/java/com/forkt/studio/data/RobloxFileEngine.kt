package com.forkt.studio.data

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.nio.charset.Charset
import java.util.Locale

/**
 * Safe first-stage file engine.
 * Binary files are retained byte-for-byte; this class does not decode Roblox binary chunks.
 */
object RobloxFileEngine {
    fun inspect(displayName: String, bytes: ByteArray): RobloxDocument {
        val ext = displayName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        val kind = when (ext) {
            "rbxm" -> RobloxFileKind.RBXM
            "rbxl" -> RobloxFileKind.RBXL
            "rbxmx" -> RobloxFileKind.RBXMX
            "rbxlx" -> RobloxFileKind.RBXLX
            else -> detectBySignature(bytes)
        }

        val isXml = kind == RobloxFileKind.RBXMX || kind == RobloxFileKind.RBXLX
        val tree = if (isXml) runCatching { parseXmlHierarchy(bytes) }.getOrDefault(emptyList()) else emptyList()
        val note = when (kind) {
            RobloxFileKind.RBXM, RobloxFileKind.RBXL ->
                "Binary document recognized. Original bytes are preserved for export; structural editing is not implemented yet."
            RobloxFileKind.RBXMX, RobloxFileKind.RBXLX ->
                if (tree.isNotEmpty()) "XML hierarchy parsed in read-only mode. Original bytes are preserved for export."
                else "XML document recognized, but no hierarchy could be extracted. Original bytes are preserved."
            RobloxFileKind.UNKNOWN -> "Unrecognized extension/signature. File is retained unchanged; verify that it is a Roblox file."
        }
        return RobloxDocument(displayName, kind, bytes, tree, note)
    }

    private fun detectBySignature(bytes: ByteArray): RobloxFileKind {
        val header = bytes.take(16).toByteArray().toString(Charsets.US_ASCII)
        return when {
            header.startsWith("<roblox") || header.contains("<roblox") -> RobloxFileKind.RBXMX
            header.startsWith("<") && header.contains("roblox") -> RobloxFileKind.RBXLX
            header.startsWith("<roblox!") -> RobloxFileKind.RBXM
            else -> RobloxFileKind.UNKNOWN
        }
    }

    private fun parseXmlHierarchy(bytes: ByteArray): List<RobloxNode> {
        val parser = Xml.newPullParser()
        parser.setInput(ByteArrayInputStream(bytes), "UTF-8")
        val roots = mutableListOf<MutableNode>()
        val stack = ArrayDeque<MutableNode>()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && parser.name == "Item") {
                val cls = parser.getAttributeValue(null, "class") ?: "Instance"
                val node = MutableNode(cls, cls)
                if (stack.isEmpty()) roots += node else stack.last().children += node
                stack.addLast(node)
            } else if (event == XmlPullParser.START_TAG && parser.name == "string" &&
                parser.getAttributeValue(null, "name") == "Name" && stack.isNotEmpty()) {
                val value = parser.nextText()
                if (value.isNotBlank()) stack.last().name = value
            } else if (event == XmlPullParser.END_TAG && parser.name == "Item" && stack.isNotEmpty()) {
                stack.removeLast()
            }
            event = parser.next()
        }
        return roots.map { it.freeze() }
    }

    private data class MutableNode(
        var name: String,
        val className: String,
        val children: MutableList<MutableNode> = mutableListOf()
    ) {
        fun freeze() = RobloxNode(name, className, children.map { it.freeze() })
    }
}
