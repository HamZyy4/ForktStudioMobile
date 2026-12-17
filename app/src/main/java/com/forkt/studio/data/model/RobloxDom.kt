package com.forkt.studio.data.model

import java.util.UUID

enum class RobloxFormat(val extension: String, val label: String, val isBinary: Boolean) {
    RBXM("rbxm", "Roblox Model (Binary)", true),
    RBXL("rbxl", "Roblox Place (Binary)", true),
    RBXMX("rbxmx", "Roblox Model (XML)", false),
    RBXLX("rbxlx", "Roblox Place (XML)", false),
    UNKNOWN("", "Unknown Format", false)
}

class ByteBlob(val bytes: ByteArray) {
    override fun equals(other: Any?): Boolean =
        this === other || (other is ByteBlob && bytes.contentEquals(other.bytes))

    override fun hashCode(): Int = bytes.contentHashCode()

    override fun toString(): String = "ByteBlob(${bytes.size} bytes)"
}

data class RawBinaryChunk(
    val name: String,
    val data: ByteBlob
)

data class NumberSequencePoint(
    val time: Float,
    val value: Float,
    val envelope: Float
)

data class ColorSequencePoint(
    val time: Float,
    val r: Float,
    val g: Float,
    val b: Float,
    val envelope: Float = 0f
)

data class AssetContentMapEntry(
    val key: String,
    val data: ByteBlob
)

sealed interface RobloxPropertyValue {
    val typeLabel: String

    data class StringVal(val value: String) : RobloxPropertyValue {
        override val typeLabel: String = "string"
    }

    data class ProtectedStringVal(val value: String) : RobloxPropertyValue {
        override val typeLabel: String = "ProtectedString"
    }

    data class BoolVal(val value: Boolean) : RobloxPropertyValue {
        override val typeLabel: String = "bool"
    }

    data class Int32Val(val value: Int) : RobloxPropertyValue {
        override val typeLabel: String = "int"
    }

    data class Int64Val(val value: Long) : RobloxPropertyValue {
        override val typeLabel: String = "int64"
    }

    data class Float32Val(val value: Float) : RobloxPropertyValue {
        override val typeLabel: String = "float"
    }

    data class Float64Val(val value: Double) : RobloxPropertyValue {
        override val typeLabel: String = "double"
    }

    data class BrickColorVal(val number: Int) : RobloxPropertyValue {
        override val typeLabel: String = "BrickColor"
    }

    data class Color3Val(val r: Float, val g: Float, val b: Float) : RobloxPropertyValue {
        override val typeLabel: String = "Color3"
    }

    data class Color3uint8Val(val argb: Long) : RobloxPropertyValue {
        override val typeLabel: String = "Color3uint8"
        val r: Int get() = ((argb shr 16) and 0xFF).toInt()
        val g: Int get() = ((argb shr 8) and 0xFF).toInt()
        val b: Int get() = (argb and 0xFF).toInt()

        companion object {
            fun fromRgb(r: Int, g: Int, b: Int): Color3uint8Val {
                val packed = 0xFF000000L or
                    ((r.coerceIn(0, 255).toLong()) shl 16) or
                    ((g.coerceIn(0, 255).toLong()) shl 8) or
                    b.coerceIn(0, 255).toLong()
                return Color3uint8Val(packed)
            }
        }
    }

    data class Vector2Val(val x: Float, val y: Float) : RobloxPropertyValue {
        override val typeLabel: String = "Vector2"
    }

    data class Vector3Val(val x: Float, val y: Float, val z: Float) : RobloxPropertyValue {
        override val typeLabel: String = "Vector3"
    }

    data class Vector3int16Val(val x: Short, val y: Short, val z: Short) : RobloxPropertyValue {
        override val typeLabel: String = "Vector3int16"
    }

    data class CFrameVal(
        val x: Float,
        val y: Float,
        val z: Float,
        val r00: Float = 1f,
        val r01: Float = 0f,
        val r02: Float = 0f,
        val r10: Float = 0f,
        val r11: Float = 1f,
        val r12: Float = 0f,
        val r20: Float = 0f,
        val r21: Float = 0f,
        val r22: Float = 1f
    ) : RobloxPropertyValue {
        override val typeLabel: String = "CFrame"
    }

    data class OptionalCFrameVal(val value: CFrameVal?) : RobloxPropertyValue {
        override val typeLabel: String = "OptionalCFrame"
    }

    data class UDimVal(val scale: Float, val offset: Int) : RobloxPropertyValue {
        override val typeLabel: String = "UDim"
    }

    data class UDim2Val(
        val xScale: Float,
        val xOffset: Int,
        val yScale: Float,
        val yOffset: Int
    ) : RobloxPropertyValue {
        override val typeLabel: String = "UDim2"
    }

    data class EnumVal(val value: Int) : RobloxPropertyValue {
        override val typeLabel: String = "Enum"
    }

    data class RefVal(val referent: String?) : RobloxPropertyValue {
        override val typeLabel: String = "Ref"
    }

    data class ContentIdVal(val url: String?) : RobloxPropertyValue {
        override val typeLabel: String = "ContentId"
    }

    data class ContentVal(
        val sourceType: Int, // 0=None, 1=Uri, 2=Object
        val uri: String? = null,
        val objectRef: String? = null
    ) : RobloxPropertyValue {
        override val typeLabel: String = "Content"
    }

    data class NumberRangeVal(val min: Float, val max: Float) : RobloxPropertyValue {
        override val typeLabel: String = "NumberRange"
    }

    data class RectVal(
        val minX: Float,
        val minY: Float,
        val maxX: Float,
        val maxY: Float
    ) : RobloxPropertyValue {
        override val typeLabel: String = "Rect2D"
    }

    data class RayVal(
        val originX: Float,
        val originY: Float,
        val originZ: Float,
        val dirX: Float,
        val dirY: Float,
        val dirZ: Float
    ) : RobloxPropertyValue {
        override val typeLabel: String = "Ray"
    }

    data class FacesVal(val mask: Int) : RobloxPropertyValue {
        override val typeLabel: String = "Faces"
    }

    data class AxesVal(val mask: Int) : RobloxPropertyValue {
        override val typeLabel: String = "Axes"
    }

    data class PhysicalPropertiesVal(
        val customPhysics: Boolean,
        val density: Float = 0.7f,
        val friction: Float = 0.3f,
        val elasticity: Float = 0.5f,
        val frictionWeight: Float = 1f,
        val elasticityWeight: Float = 1f,
        val acousticAbsorption: Float = 1f,
        val hasAcousticAbsorption: Boolean = true
    ) : RobloxPropertyValue {
        override val typeLabel: String = "PhysicalProperties"
    }

    data class FontVal(
        val family: String,
        val weight: Int = 400,
        val style: String = "Normal",
        val cachedFaceId: String? = null
    ) : RobloxPropertyValue {
        override val typeLabel: String = "Font"
    }

    data class NumberSequenceVal(val keypoints: List<NumberSequencePoint>) : RobloxPropertyValue {
        override val typeLabel: String = "NumberSequence"
    }

    data class ColorSequenceVal(val keypoints: List<ColorSequencePoint>) : RobloxPropertyValue {
        override val typeLabel: String = "ColorSequence"
    }

    data class SharedStringVal(val md5Key: String) : RobloxPropertyValue {
        override val typeLabel: String = "SharedString"
    }

    data class NetAssetRefVal(val md5Key: String) : RobloxPropertyValue {
        override val typeLabel: String = "NetAssetRef"
    }

    data class UniqueIdVal(
        val index: Int,
        val time: Int,
        val random: Long
    ) : RobloxPropertyValue {
        override val typeLabel: String = "UniqueId"
    }

    data class BinaryStringVal(val data: ByteBlob) : RobloxPropertyValue {
        override val typeLabel: String = "BinaryString"
    }

    data class BytecodeVal(val data: ByteBlob) : RobloxPropertyValue {
        override val typeLabel: String = "Bytecode"
    }

    data class AssetContentMapVal(
        val flags: Int,
        val bundleAssetId: String?,
        val entries: List<AssetContentMapEntry>
    ) : RobloxPropertyValue {
        override val typeLabel: String = "AssetContentMap"
    }

    /**
     * Preserves any unrecognized XML property tag verbatim for 100% lossless round-trip.
     */
    data class RawXmlVal(
        val tagName: String,
        val attributes: Map<String, String>,
        val rawInnerXml: String
    ) : RobloxPropertyValue {
        override val typeLabel: String = "RawXML:$tagName"
    }

    /**
     * Preserves any unrecognized binary PROP value bytes verbatim for lossless binary round-trip.
     */
    data class RawBinaryVal(
        val typeId: Int,
        val rawBytes: ByteBlob
    ) : RobloxPropertyValue {
        override val typeLabel: String = "RawBin:0x${typeId.toString(16)}"
    }
}

data class RobloxInstance(
    val uid: String = UUID.randomUUID().toString(),
    val referent: String = newReferent(),
    val className: String,
    val isService: Boolean = false,
    val properties: Map<String, RobloxPropertyValue> = linkedMapOf(),
    val children: List<RobloxInstance> = emptyList()
) {
    val name: String
        get() = (properties["Name"] as? RobloxPropertyValue.StringVal)?.value
            ?: className

    val isScript: Boolean
        get() = className == "Script" || className == "LocalScript" || className == "ModuleScript"

    val scriptSource: String?
        get() = when (val prop = properties["Source"]) {
            is RobloxPropertyValue.ProtectedStringVal -> prop.value
            is RobloxPropertyValue.StringVal -> prop.value
            else -> null
        }

    val isDisabled: Boolean
        get() = (properties["Disabled"] as? RobloxPropertyValue.BoolVal)?.value ?: false

    val positionVec3: RobloxPropertyValue.Vector3Val?
        get() = when (val cf = properties["CFrame"]) {
            is RobloxPropertyValue.CFrameVal -> RobloxPropertyValue.Vector3Val(cf.x, cf.y, cf.z)
            else -> properties["Position"] as? RobloxPropertyValue.Vector3Val
        }

    val sizeVec3: RobloxPropertyValue.Vector3Val?
        get() = (properties["size"] as? RobloxPropertyValue.Vector3Val)
            ?: (properties["Size"] as? RobloxPropertyValue.Vector3Val)

    val partColorRgb: Triple<Float, Float, Float>?
        get() = when (val c = properties["Color3uint8"] ?: properties["Color"]) {
            is RobloxPropertyValue.Color3uint8Val -> Triple(c.r / 255f, c.g / 255f, c.b / 255f)
            is RobloxPropertyValue.Color3Val -> Triple(c.r, c.g, c.b)
            else -> null
        }

    val transparency: Float
        get() = (properties["Transparency"] as? RobloxPropertyValue.Float32Val)?.value ?: 0f

    fun withProperty(propName: String, value: RobloxPropertyValue): RobloxInstance {
        val next = LinkedHashMap(properties)
        next[propName] = value
        return copy(properties = next)
    }

    fun withoutProperty(propName: String): RobloxInstance {
        if (!properties.containsKey(propName)) return this
        val next = LinkedHashMap(properties)
        next.remove(propName)
        return copy(properties = next)
    }

    fun deepClone(newUidAndReferent: Boolean = true): RobloxInstance {
        return RobloxInstance(
            uid = if (newUidAndReferent) UUID.randomUUID().toString() else uid,
            referent = if (newUidAndReferent) newReferent() else referent,
            className = className,
            isService = isService,
            properties = LinkedHashMap(properties),
            children = children.map { it.deepClone(newUidAndReferent) }
        )
    }

    companion object {
        fun newReferent(): String =
            "RBX" + UUID.randomUUID().toString().replace("-", "").uppercase()
    }
}

data class RobloxProject(
    val displayName: String,
    val format: RobloxFormat,
    val meta: Map<String, String> = linkedMapOf("ExplicitAutoJoints" to "true"),
    val externalElements: List<String> = listOf("null", "null"),
    val sharedStrings: Map<String, ByteBlob> = linkedMapOf(),
    val rootInstances: List<RobloxInstance> = emptyList(),
    val extraBinaryChunks: List<RawBinaryChunk> = emptyList(),
    val sourceUriString: String? = null,
    val isDirty: Boolean = false,
    val warnings: List<String> = emptyList()
) {
    fun countInstances(): Int {
        fun countNode(node: RobloxInstance): Int = 1 + node.children.sumOf { countNode(it) }
        return rootInstances.sumOf { countNode(it) }
    }

    fun collectScripts(): List<RobloxInstance> {
        val list = mutableListOf<RobloxInstance>()
        fun walk(node: RobloxInstance) {
            if (node.isScript) list.add(node)
            node.children.forEach { walk(it) }
        }
        rootInstances.forEach { walk(it) }
        return list
    }

    fun findByUid(uid: String): RobloxInstance? {
        fun search(node: RobloxInstance): RobloxInstance? {
            if (node.uid == uid) return node
            for (child in node.children) {
                val found = search(child)
                if (found != null) return found
            }
            return null
        }
        for (root in rootInstances) {
            val found = search(root)
            if (found != null) return found
        }
        return null
    }

    fun findParentUid(targetUid: String): String? {
        fun search(parent: RobloxInstance): String? {
            for (child in parent.children) {
                if (child.uid == targetUid) return parent.uid
                val nested = search(child)
                if (nested != null) return nested
            }
            return null
        }
        for (root in rootInstances) {
            if (root.uid == targetUid) return null
            val found = search(root)
            if (found != null) return found
        }
        return null
    }

    fun updateInstance(uid: String, transform: (RobloxInstance) -> RobloxInstance): RobloxProject {
        fun mapNode(node: RobloxInstance): RobloxInstance {
            val mappedChildren = node.children.map { mapNode(it) }
            val updated = if (mappedChildren !== node.children) node.copy(children = mappedChildren) else node
            return if (updated.uid == uid) transform(updated) else updated
        }
        return copy(
            rootInstances = rootInstances.map { mapNode(it) },
            isDirty = true
        )
    }

    fun addChild(parentUid: String?, newChild: RobloxInstance): RobloxProject {
        if (parentUid == null) {
            return copy(rootInstances = rootInstances + newChild, isDirty = true)
        }
        return updateInstance(parentUid) { parent ->
            parent.copy(children = parent.children + newChild)
        }
    }

    fun deleteInstance(uid: String): RobloxProject {
        fun filterNodes(nodes: List<RobloxInstance>): List<RobloxInstance> {
            return nodes.filterNot { it.uid == uid }
                .map { it.copy(children = filterNodes(it.children)) }
        }
        return copy(rootInstances = filterNodes(rootInstances), isDirty = true)
    }

    fun duplicateInstance(uid: String): Pair<RobloxProject, RobloxInstance?> {
        val target = findByUid(uid) ?: return this to null
        val cloned = target.deepClone(newUidAndReferent = true).let {
            it.withProperty("Name", RobloxPropertyValue.StringVal("${it.name} Copy"))
        }
        val parentUid = findParentUid(uid)
        return addChild(parentUid, cloned) to cloned
    }

    fun reparentInstance(uid: String, newParentUid: String?): RobloxProject {
        if (uid == newParentUid) return this
        val target = findByUid(uid) ?: return this
        // Prevent moving an ancestor into its own descendant
        fun containsUid(node: RobloxInstance, checkUid: String): Boolean {
            if (node.uid == checkUid) return true
            return node.children.any { containsUid(it, checkUid) }
        }
        if (newParentUid != null && containsUid(target, newParentUid)) return this
        val removed = deleteInstance(uid)
        return removed.addChild(newParentUid, target)
    }
}
