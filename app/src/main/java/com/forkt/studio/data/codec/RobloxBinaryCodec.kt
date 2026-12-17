package com.forkt.studio.data.codec

import com.forkt.studio.data.model.*
import com.github.luben.zstd.Zstd
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.Base64
import kotlin.math.abs

object RobloxBinaryCodec {

    private val MAGIC = "<roblox!".toByteArray(Charsets.US_ASCII)
    private val SIGNATURE = byteArrayOf(
        0x89.toByte(), 0xFF.toByte(), 0x0D, 0x0A, 0x1A, 0x0A
    )
    private val ZSTD_MAGIC = byteArrayOf(0x28, 0xB5.toByte(), 0x2F, 0xFD.toByte())
    private val END_MAGIC = "</roblox>".toByteArray(Charsets.US_ASCII)

    private data class InstBlock(
        val classId: Int,
        val className: String,
        val isService: Boolean,
        val referents: IntArray
    )

    private data class RawPropBlock(
        val classId: Int,
        val name: String,
        val typeId: Int,
        val values: List<Any>
    )

    fun isBinaryRoblox(bytes: ByteArray): Boolean {
        if (bytes.size < 32) return false
        for (i in MAGIC.indices) {
            if (bytes[i] != MAGIC[i]) return false
        }
        return true
    }

    fun decode(displayName: String, bytes: ByteArray, format: RobloxFormat): RobloxProject {
        if (bytes.size < 32) error("File too small to be a valid Roblox binary file (${bytes.size} bytes)")
        if (!isBinaryRoblox(bytes)) error("Missing <roblox!> binary signature")

        val header = ByteBuffer.wrap(bytes, 0, 32).order(ByteOrder.LITTLE_ENDIAN)
        // Absolute reads avoid Buffer.position() covariant-return NoSuchMethodError on older Android.
        val version = header.getShort(14).toInt() and 0xFFFF
        if (version != 0) error("Unsupported Roblox binary version: $version")
        val classCount = header.getInt(16)
        val instanceCount = header.getInt(20)
        // remaining 8 reserved bytes

        val meta = LinkedHashMap<String, String>()
        val sharedStringsList = mutableListOf<Pair<String, ByteBlob>>()
        val sharedStringsMap = LinkedHashMap<String, ByteBlob>()
        val instBlocks = mutableListOf<InstBlock>()
        val propBlocks = mutableListOf<RawPropBlock>()
        val extraChunks = mutableListOf<RawBinaryChunk>()

        var childReferents = IntArray(0)
        var parentReferents = IntArray(0)

        var offset = 32
        while (offset + 16 <= bytes.size) {
            val chunkName = String(bytes, offset, 4, Charsets.US_ASCII).trimEnd('\u0000')
            val chunkHeader = ByteBuffer.wrap(bytes, offset + 4, 12).order(ByteOrder.LITTLE_ENDIAN)
            val compressedLen = chunkHeader.int
            val uncompressedLen = chunkHeader.int
            chunkHeader.int // reserved
            offset += 16

            if (chunkName == "END") {
                break
            }

            val payloadLen = if (compressedLen == 0) uncompressedLen else compressedLen
            if (payloadLen < 0 || offset + payloadLen > bytes.size) {
                error("Truncated chunk '$chunkName' at offset $offset")
            }

            val rawSlice = bytes.copyOfRange(offset, offset + payloadLen)
            offset += payloadLen

            val data = if (compressedLen == 0) {
                rawSlice
            } else if (rawSlice.size >= 4 &&
                rawSlice[0] == ZSTD_MAGIC[0] &&
                rawSlice[1] == ZSTD_MAGIC[1] &&
                rawSlice[2] == ZSTD_MAGIC[2] &&
                rawSlice[3] == ZSTD_MAGIC[3]
            ) {
                Zstd.decompress(rawSlice, uncompressedLen)
            } else {
                Lz4BlockCodec.decompress(rawSlice, uncompressedLen)
            }

            when (chunkName) {
                "META" -> parseMetaChunk(data, meta)
                "SSTR" -> parseSstrChunk(data, sharedStringsList, sharedStringsMap)
                "INST" -> instBlocks.add(parseInstChunk(data))
                "PROP" -> {
                    val classId = ByteBuffer.wrap(data, 0, 4).order(ByteOrder.LITTLE_ENDIAN).int
                    val targetInst = instBlocks.firstOrNull { it.classId == classId }
                        ?: error("PROP references unknown classId=$classId")
                    propBlocks.add(parsePropChunk(data, targetInst.referents.size, sharedStringsList))
                }
                "PRNT" -> {
                    val parsed = parsePrntChunk(data)
                    childReferents = parsed.first
                    parentReferents = parsed.second
                }
                else -> extraChunks.add(RawBinaryChunk(chunkName, ByteBlob(data)))
            }
        }

        // Map binary integer referents -> RobloxInstance
        val referentToString = HashMap<Int, String>(instanceCount.coerceAtLeast(16))
        val instancesByRef = HashMap<Int, MutableBinaryNode>(instanceCount.coerceAtLeast(16))

        for (block in instBlocks) {
            for (refId in block.referents) {
                val refStr = "RBXBIN_$refId"
                referentToString[refId] = refStr
                instancesByRef[refId] = MutableBinaryNode(
                    referent = refStr,
                    className = block.className,
                    isService = block.isService
                )
            }
        }

        // Assign properties to instances
        val blockByClassId = instBlocks.associateBy { it.classId }
        for (prop in propBlocks) {
            val instBlock = blockByClassId[prop.classId] ?: continue
            val isScriptClass = instBlock.className == "Script" ||
                instBlock.className == "LocalScript" ||
                instBlock.className == "ModuleScript"

            for (i in instBlock.referents.indices) {
                val node = instancesByRef[instBlock.referents[i]] ?: continue
                val rawVal = prop.values[i]
                // Resolve integer referent IDs into string referents
                val resolved: RobloxPropertyValue = when (rawVal) {
                    is BinaryRefPlaceholder -> RobloxPropertyValue.RefVal(
                        if (rawVal.refId == -1) null else (referentToString[rawVal.refId] ?: "RBXBIN_${rawVal.refId}")
                    )
                    is BinaryContentObjectRefPlaceholder -> RobloxPropertyValue.ContentVal(
                        sourceType = 2,
                        objectRef = if (rawVal.refId == -1) null else (referentToString[rawVal.refId] ?: "RBXBIN_${rawVal.refId}")
                    )
                    is RobloxPropertyValue.StringVal -> {
                        if (isScriptClass && prop.name == "Source") {
                            RobloxPropertyValue.ProtectedStringVal(rawVal.value)
                        } else {
                            rawVal
                        }
                    }
                    is RobloxPropertyValue -> rawVal
                    else -> error("Unexpected decoded property value: $rawVal")
                }
                node.properties[prop.name] = resolved
            }
        }

        // Assemble parent-child tree via PRNT
        val roots = mutableListOf<MutableBinaryNode>()
        val parented = HashSet<Int>(instanceCount.coerceAtLeast(16))
        for (i in childReferents.indices) {
            val childId = childReferents[i]
            val parentId = parentReferents[i]
            val childNode = instancesByRef[childId] ?: continue
            parented.add(childId)
            val parentNode = if (parentId == -1) null else instancesByRef[parentId]
            if (parentNode == null) {
                roots.add(childNode)
            } else {
                parentNode.children.add(childNode)
            }
        }
        // Fallback if any instance wasn't in PRNT
        for (block in instBlocks) {
            for (refId in block.referents) {
                if (refId !in parented) {
                    instancesByRef[refId]?.let { roots.add(it) }
                }
            }
        }

        return RobloxProject(
            displayName = displayName,
            format = format,
            meta = meta,
            externalElements = listOf("null", "null"),
            sharedStrings = sharedStringsMap,
            rootInstances = roots.map { it.freeze() },
            extraBinaryChunks = extraChunks,
            isDirty = false
        )
    }

    fun encode(project: RobloxProject): ByteArray {
        // Flatten instances in tree order and assign sequential integer referents 0..N-1
        val allNodes = mutableListOf<RobloxInstance>()
        val parentMap = HashMap<String, Int>() // child.uid -> parent int ref (-1 for root)
        val uidToRefId = HashMap<String, Int>()

        fun assignIds(node: RobloxInstance) {
            val id = allNodes.size
            uidToRefId[node.uid] = id
            allNodes.add(node)
            for (child in node.children) {
                assignIds(child)
            }
        }
        for (root in project.rootInstances) {
            assignIds(root)
        }

        val referentStringToId = HashMap<String, Int>(allNodes.size)
        for (node in allNodes) {
            referentStringToId[node.referent] = uidToRefId[node.uid]!!
        }

        // Record parent links
        fun recordParents(node: RobloxInstance, parentId: Int) {
            parentMap[node.uid] = parentId
            val myId = uidToRefId[node.uid]!!
            for (child in node.children) {
                recordParents(child, myId)
            }
        }
        for (root in project.rootInstances) {
            recordParents(root, -1)
        }

        // Group instances by (className, isService) preserving discovery order
        data class ClassGroupKey(val className: String, val isService: Boolean)
        val grouped = LinkedHashMap<ClassGroupKey, MutableList<RobloxInstance>>()
        for (node in allNodes) {
            val key = ClassGroupKey(node.className, node.isService)
            grouped.getOrPut(key) { mutableListOf() }.add(node)
        }

        // Collect all SharedStrings
        val sharedStringsOrdered = LinkedHashMap<String, ByteBlob>(project.sharedStrings)
        val sharedStringIndex = HashMap<String, Int>()
        sharedStringsOrdered.keys.forEachIndexed { idx, key -> sharedStringIndex[key] = idx }

        val out = ByteArrayOutputStream(8192)

        // Write 32-byte header
        out.write(MAGIC)
        out.write(SIGNATURE)
        writeU16LE(out, 0)
        writeI32LE(out, grouped.size)
        writeI32LE(out, allNodes.size)
        out.write(ByteArray(8))

        // Write META chunk if non-empty
        if (project.meta.isNotEmpty()) {
            val metaBuf = ByteArrayOutputStream()
            writeI32LE(metaBuf, project.meta.size)
            for ((k, v) in project.meta) {
                writeBinString(metaBuf, k)
                writeBinString(metaBuf, v)
            }
            writeChunk(out, "META", metaBuf.toByteArray(), compress = true)
        }

        // Write SSTR chunk if non-empty
        if (sharedStringsOrdered.isNotEmpty()) {
            val sstrBuf = ByteArrayOutputStream()
            writeI32LE(sstrBuf, 0) // version
            writeI32LE(sstrBuf, sharedStringsOrdered.size)
            val md5Digest = MessageDigest.getInstance("MD5")
            for ((_, blob) in sharedStringsOrdered) {
                val hash = md5Digest.digest(blob.bytes)
                sstrBuf.write(hash)
                writeI32LE(sstrBuf, blob.bytes.size)
                sstrBuf.write(blob.bytes)
            }
            writeChunk(out, "SSTR", sstrBuf.toByteArray(), compress = true)
        }

        // Write INST chunks
        var classIdCounter = 0
        val classGroups = mutableListOf<Pair<Int, List<RobloxInstance>>>()
        for ((key, list) in grouped) {
            val classId = classIdCounter++
            classGroups.add(classId to list)

            val instBuf = ByteArrayOutputStream()
            writeI32LE(instBuf, classId)
            writeBinString(instBuf, key.className)
            instBuf.write(if (key.isService) 1 else 0)
            writeI32LE(instBuf, list.size)
            val refs = IntArray(list.size) { uidToRefId[list[it].uid]!! }
            writeReferentsArray(instBuf, refs)
            if (key.isService) {
                for (i in list.indices) instBuf.write(1)
            }
            writeChunk(out, "INST", instBuf.toByteArray(), compress = true)
        }

        // Write PROP chunks (ensure every instance in a class group has uniform property type)
        for ((classId, list) in classGroups) {
            val propNames = LinkedHashSet<String>()
            for (inst in list) {
                propNames.addAll(inst.properties.keys)
            }
            for (propName in propNames) {
                val sample = list.firstNotNullOfOrNull { it.properties[propName] } ?: continue
                val values = list.map { inst ->
                    inst.properties[propName] ?: defaultForSample(sample)
                }
                val propData = encodePropChunk(
                    classId = classId,
                    propName = propName,
                    sample = sample,
                    values = values,
                    referentStringToId = referentStringToId,
                    sharedStringIndex = sharedStringIndex
                )
                if (propData != null) {
                    writeChunk(out, "PROP", propData, compress = true)
                }
            }
        }

        // Write PRNT chunk in depth-first post-order for Roblox Studio compatibility
        val childRefsPostOrder = ArrayList<Int>(allNodes.size)
        val parentRefsPostOrder = ArrayList<Int>(allNodes.size)
        fun walkPostOrder(node: RobloxInstance, parentId: Int) {
            val myId = uidToRefId[node.uid]!!
            for (child in node.children) {
                walkPostOrder(child, myId)
            }
            childRefsPostOrder.add(myId)
            parentRefsPostOrder.add(parentId)
        }
        for (root in project.rootInstances) {
            walkPostOrder(root, -1)
        }
        val prntBuf = ByteArrayOutputStream()
        prntBuf.write(0) // version 0
        writeI32LE(prntBuf, childRefsPostOrder.size)
        writeReferentsArray(prntBuf, childRefsPostOrder.toIntArray())
        writeReferentsArray(prntBuf, parentRefsPostOrder.toIntArray())
        writeChunk(out, "PRNT", prntBuf.toByteArray(), compress = true)

        // Preserve any extra chunks (if any)
        for (extra in project.extraBinaryChunks) {
            writeChunk(out, extra.name, extra.data.bytes, compress = false)
        }

        // END chunk (must NOT be compressed)
        writeChunk(out, "END", END_MAGIC, compress = false)
        return out.toByteArray()
    }

    private fun writeChunk(out: ByteArrayOutputStream, name: String, data: ByteArray, compress: Boolean) {
        val nameBytes = ByteArray(4)
        val ascii = name.toByteArray(Charsets.US_ASCII)
        System.arraycopy(ascii, 0, nameBytes, 0, minOf(4, ascii.size))
        out.write(nameBytes)

        val compressed = if (compress && data.size >= 32) Lz4BlockCodec.compress(data) else null
        if (compressed != null && compressed.size < data.size) {
            writeI32LE(out, compressed.size)
            writeI32LE(out, data.size)
            out.write(ByteArray(4))
            out.write(compressed)
        } else {
            writeI32LE(out, 0) // uncompressed
            writeI32LE(out, data.size)
            out.write(ByteArray(4))
            out.write(data)
        }
    }

    // ---- Chunk Parsers ----

    private fun parseMetaChunk(data: ByteArray, out: LinkedHashMap<String, String>) {
        val r = BinReader(data)
        val count = r.readI32LE()
        repeat(count) {
            val k = r.readString()
            val v = r.readString()
            out[k] = v
        }
    }

    private fun parseSstrChunk(
        data: ByteArray,
        outList: MutableList<Pair<String, ByteBlob>>,
        outMap: LinkedHashMap<String, ByteBlob>
    ) {
        val r = BinReader(data)
        r.readI32LE() // version
        val count = r.readI32LE()
        repeat(count) {
            val md5 = r.readBytes(16)
            val strBytes = r.readRawByteString()
            val key = Base64.getEncoder().encodeToString(md5)
            val blob = ByteBlob(strBytes)
            outList.add(key to blob)
            outMap[key] = blob
        }
    }

    private fun parseInstChunk(data: ByteArray): InstBlock {
        val r = BinReader(data)
        val classId = r.readI32LE()
        val className = r.readString()
        val objectFormat = r.readU8()
        val count = r.readI32LE()
        val referents = r.readReferentsArray(count)
        return InstBlock(
            classId = classId,
            className = className,
            isService = objectFormat == 1,
            referents = referents
        )
    }

    private fun parsePrntChunk(data: ByteArray): Pair<IntArray, IntArray> {
        val r = BinReader(data)
        r.readU8() // version
        val count = r.readI32LE()
        val children = r.readReferentsArray(count)
        val parents = r.readReferentsArray(count)
        return children to parents
    }

    private fun parsePropChunk(
        data: ByteArray,
        count: Int,
        sharedStrings: List<Pair<String, ByteBlob>>
    ): RawPropBlock {
        val r = BinReader(data)
        val classId = r.readI32LE()
        val propName = r.readString()
        val typeId = r.readU8()

        val values: List<Any> = when (typeId) {
            0x01 -> List(count) { RobloxPropertyValue.StringVal(r.readString()) }
            0x02 -> List(count) { RobloxPropertyValue.BoolVal(r.readU8() != 0) }
            0x03 -> r.readInterleavedInt32(count).map { RobloxPropertyValue.Int32Val(it) }
            0x04 -> r.readInterleavedFloat32(count).map { RobloxPropertyValue.Float32Val(it) }
            0x05 -> List(count) { RobloxPropertyValue.Float64Val(r.readF64LE()) }
            0x06 -> {
                val scales = r.readInterleavedFloat32(count)
                val offsets = r.readInterleavedInt32(count)
                List(count) { i -> RobloxPropertyValue.UDimVal(scales[i], offsets[i]) }
            }
            0x07 -> {
                val xs = r.readInterleavedFloat32(count)
                val ys = r.readInterleavedFloat32(count)
                val xo = r.readInterleavedInt32(count)
                val yo = r.readInterleavedInt32(count)
                List(count) { i -> RobloxPropertyValue.UDim2Val(xs[i], xo[i], ys[i], yo[i]) }
            }
            0x08 -> List(count) {
                RobloxPropertyValue.RayVal(
                    r.readF32LE(), r.readF32LE(), r.readF32LE(),
                    r.readF32LE(), r.readF32LE(), r.readF32LE()
                )
            }
            0x09 -> List(count) { RobloxPropertyValue.FacesVal(r.readU8()) }
            0x0A -> List(count) { RobloxPropertyValue.AxesVal(r.readU8()) }
            0x0B -> r.readInterleavedU32Raw(count).map { RobloxPropertyValue.BrickColorVal(it) }
            0x0C -> {
                val rs = r.readInterleavedFloat32(count)
                val gs = r.readInterleavedFloat32(count)
                val bs = r.readInterleavedFloat32(count)
                List(count) { i -> RobloxPropertyValue.Color3Val(rs[i], gs[i], bs[i]) }
            }
            0x0D -> {
                val xs = r.readInterleavedFloat32(count)
                val ys = r.readInterleavedFloat32(count)
                List(count) { i -> RobloxPropertyValue.Vector2Val(xs[i], ys[i]) }
            }
            0x0E -> {
                val xs = r.readInterleavedFloat32(count)
                val ys = r.readInterleavedFloat32(count)
                val zs = r.readInterleavedFloat32(count)
                List(count) { i -> RobloxPropertyValue.Vector3Val(xs[i], ys[i], zs[i]) }
            }
            0x10 -> readCFrameArray(r, count)
            0x12 -> r.readInterleavedU32Raw(count).map { RobloxPropertyValue.EnumVal(it) }
            0x13 -> r.readReferentsArray(count).map { BinaryRefPlaceholder(it) }
            0x14 -> List(count) {
                RobloxPropertyValue.Vector3int16Val(r.readI16LE(), r.readI16LE(), r.readI16LE())
            }
            0x15 -> List(count) {
                val kpCount = r.readI32LE()
                val kps = List(kpCount) {
                    NumberSequencePoint(r.readF32LE(), r.readF32LE(), r.readF32LE())
                }
                RobloxPropertyValue.NumberSequenceVal(kps)
            }
            0x16 -> List(count) {
                val kpCount = r.readI32LE()
                val kps = List(kpCount) {
                    ColorSequencePoint(r.readF32LE(), r.readF32LE(), r.readF32LE(), r.readF32LE(), r.readF32LE())
                }
                RobloxPropertyValue.ColorSequenceVal(kps)
            }
            0x17 -> List(count) { RobloxPropertyValue.NumberRangeVal(r.readF32LE(), r.readF32LE()) }
            0x18 -> {
                val minX = r.readInterleavedFloat32(count)
                val minY = r.readInterleavedFloat32(count)
                val maxX = r.readInterleavedFloat32(count)
                val maxY = r.readInterleavedFloat32(count)
                List(count) { i -> RobloxPropertyValue.RectVal(minX[i], minY[i], maxX[i], maxY[i]) }
            }
            0x19 -> List(count) {
                val flags = r.readU8()
                val custom = (flags and 1) != 0
                val hasAcoustic = (flags and 2) != 0
                if (!custom) {
                    RobloxPropertyValue.PhysicalPropertiesVal(customPhysics = false, hasAcousticAbsorption = hasAcoustic)
                } else {
                    RobloxPropertyValue.PhysicalPropertiesVal(
                        customPhysics = true,
                        density = r.readF32LE(),
                        friction = r.readF32LE(),
                        elasticity = r.readF32LE(),
                        frictionWeight = r.readF32LE(),
                        elasticityWeight = r.readF32LE(),
                        acousticAbsorption = if (hasAcoustic) r.readF32LE() else 1f,
                        hasAcousticAbsorption = hasAcoustic
                    )
                }
            }
            0x1A -> {
                val rs = r.readBytes(count)
                val gs = r.readBytes(count)
                val bs = r.readBytes(count)
                List(count) { i ->
                    RobloxPropertyValue.Color3uint8Val.fromRgb(
                        rs[i].toInt() and 0xFF,
                        gs[i].toInt() and 0xFF,
                        bs[i].toInt() and 0xFF
                    )
                }
            }
            0x1B -> r.readInterleavedInt64(count).map { RobloxPropertyValue.Int64Val(it) }
            0x1C -> r.readInterleavedU32Raw(count).map { idx ->
                val key = sharedStrings.getOrNull(idx)?.first ?: ""
                RobloxPropertyValue.SharedStringVal(key)
            }
            0x1D -> List(count) { RobloxPropertyValue.BytecodeVal(ByteBlob(r.readRawByteString())) }
            0x1E -> {
                r.readU8() // 0x10
                val cframes = readCFrameArray(r, count)
                r.readU8() // 0x02
                val flags = BooleanArray(count) { r.readU8() != 0 }
                List(count) { i ->
                    RobloxPropertyValue.OptionalCFrameVal(if (flags[i]) cframes[i] else null)
                }
            }
            0x1F -> {
                val raw = r.readDeinterleavedBytes(count, 16)
                List(count) { i ->
                    val b = ByteBuffer.wrap(raw[i]).order(ByteOrder.LITTLE_ENDIAN)
                    val index = b.int
                    val time = b.int
                    val random = b.long
                    RobloxPropertyValue.UniqueIdVal(index, time, random)
                }
            }
            0x20 -> List(count) {
                val family = r.readString()
                val weight = r.readU16LE()
                val styleCode = r.readU8()
                val cachedFace = r.readString().takeIf { it.isNotEmpty() }
                RobloxPropertyValue.FontVal(
                    family = family,
                    weight = weight,
                    style = if (styleCode == 1) "Italic" else "Normal",
                    cachedFaceId = cachedFace
                )
            }
            0x22 -> {
                val sourceTypes = r.readInterleavedU32Raw(count)
                val uriCount = r.readI32LE()
                val uris = List(uriCount) { r.readString() }
                val objCount = r.readI32LE()
                val objRefs = r.readReferentsArray(objCount)
                val extCount = r.readI32LE()
                r.readReferentsArray(extCount) // external object refs (discarded across file boundaries)

                var uriIdx = 0
                var objIdx = 0
                List(count) { i ->
                    when (sourceTypes[i]) {
                        1 -> RobloxPropertyValue.ContentVal(1, uri = uris.getOrElse(uriIdx++) { "" })
                        2 -> BinaryContentObjectRefPlaceholder(objRefs.getOrElse(objIdx++) { -1 })
                        else -> RobloxPropertyValue.ContentVal(0)
                    }
                }
            }
            0x23 -> List(count) {
                val flags = r.readU8()
                val bundleId = if ((flags and 1) != 0) r.readString() else null
                val entries = if ((flags and 2) != 0) {
                    val entryCount = r.readI64LE().toInt().coerceAtLeast(0)
                    List(entryCount) {
                        val key = r.readString()
                        val entryData = r.readRawByteString()
                        AssetContentMapEntry(key, ByteBlob(entryData))
                    }
                } else emptyList()
                RobloxPropertyValue.AssetContentMapVal(flags, bundleId, entries)
            }
            else -> {
                val remaining = r.remainingBytes()
                List(count) { i ->
                    RobloxPropertyValue.RawBinaryVal(typeId, ByteBlob(if (i == 0) remaining else ByteArray(0)))
                }
            }
        }

        return RawPropBlock(classId, propName, typeId, values)
    }

    private fun readCFrameArray(r: BinReader, count: Int): List<RobloxPropertyValue.CFrameVal> {
        val matrices = Array(count) { FloatArray(9) }
        for (i in 0 until count) {
            val id = r.readU8()
            if (id == 0) {
                for (m in 0 until 9) {
                    matrices[i][m] = r.readF32LE()
                }
            } else {
                matrices[i] = rotationMatrixForId(id)
            }
        }
        val xs = r.readInterleavedFloat32(count)
        val ys = r.readInterleavedFloat32(count)
        val zs = r.readInterleavedFloat32(count)
        return List(count) { i ->
            val m = matrices[i]
            RobloxPropertyValue.CFrameVal(
                x = xs[i], y = ys[i], z = zs[i],
                r00 = m[0], r01 = m[1], r02 = m[2],
                r10 = m[3], r11 = m[4], r12 = m[5],
                r20 = m[6], r21 = m[7], r22 = m[8]
            )
        }
    }

    // ---- Property Encoders ----

    private fun encodePropChunk(
        classId: Int,
        propName: String,
        sample: RobloxPropertyValue,
        values: List<RobloxPropertyValue>,
        referentStringToId: Map<String, Int>,
        sharedStringIndex: Map<String, Int>
    ): ByteArray? {
        val typeId = when (sample) {
            is RobloxPropertyValue.StringVal,
            is RobloxPropertyValue.ProtectedStringVal,
            is RobloxPropertyValue.BinaryStringVal -> 0x01
            is RobloxPropertyValue.BoolVal -> 0x02
            is RobloxPropertyValue.Int32Val -> 0x03
            is RobloxPropertyValue.Float32Val -> 0x04
            is RobloxPropertyValue.Float64Val -> 0x05
            is RobloxPropertyValue.UDimVal -> 0x06
            is RobloxPropertyValue.UDim2Val -> 0x07
            is RobloxPropertyValue.RayVal -> 0x08
            is RobloxPropertyValue.FacesVal -> 0x09
            is RobloxPropertyValue.AxesVal -> 0x0A
            is RobloxPropertyValue.BrickColorVal -> 0x0B
            is RobloxPropertyValue.Color3Val -> 0x0C
            is RobloxPropertyValue.Vector2Val -> 0x0D
            is RobloxPropertyValue.Vector3Val -> 0x0E
            is RobloxPropertyValue.CFrameVal -> 0x10
            is RobloxPropertyValue.EnumVal -> 0x12
            is RobloxPropertyValue.RefVal -> 0x13
            is RobloxPropertyValue.Vector3int16Val -> 0x14
            is RobloxPropertyValue.NumberSequenceVal -> 0x15
            is RobloxPropertyValue.ColorSequenceVal -> 0x16
            is RobloxPropertyValue.NumberRangeVal -> 0x17
            is RobloxPropertyValue.RectVal -> 0x18
            is RobloxPropertyValue.PhysicalPropertiesVal -> 0x19
            is RobloxPropertyValue.Color3uint8Val -> 0x1A
            is RobloxPropertyValue.Int64Val -> 0x1B
            is RobloxPropertyValue.SharedStringVal, is RobloxPropertyValue.NetAssetRefVal -> 0x1C
            is RobloxPropertyValue.BytecodeVal -> 0x1D
            is RobloxPropertyValue.OptionalCFrameVal -> 0x1E
            is RobloxPropertyValue.UniqueIdVal -> 0x1F
            is RobloxPropertyValue.FontVal -> 0x20
            is RobloxPropertyValue.ContentIdVal -> 0x01 // ContentId legacy serializes as String in binary
            is RobloxPropertyValue.ContentVal -> 0x22
            is RobloxPropertyValue.AssetContentMapVal -> 0x23
            is RobloxPropertyValue.RawBinaryVal -> sample.typeId
            is RobloxPropertyValue.RawXmlVal -> return null
        }

        val out = ByteArrayOutputStream()
        writeI32LE(out, classId)
        writeBinString(out, propName)
        out.write(typeId)

        when (typeId) {
            0x01 -> {
                for (v in values) {
                    when (v) {
                        is RobloxPropertyValue.BinaryStringVal -> {
                            writeI32LE(out, v.data.bytes.size)
                            out.write(v.data.bytes)
                        }
                        is RobloxPropertyValue.StringVal -> writeBinString(out, v.value)
                        is RobloxPropertyValue.ProtectedStringVal -> writeBinString(out, v.value)
                        is RobloxPropertyValue.ContentIdVal -> writeBinString(out, v.url ?: "")
                        else -> writeBinString(out, "")
                    }
                }
            }
            0x02 -> {
                for (v in values) {
                    out.write(if ((v as? RobloxPropertyValue.BoolVal)?.value == true) 1 else 0)
                }
            }
            0x03 -> {
                val ints = IntArray(values.size) { (values[it] as? RobloxPropertyValue.Int32Val)?.value ?: 0 }
                writeInterleavedInt32(out, ints)
            }
            0x04 -> {
                val floats = FloatArray(values.size) { (values[it] as? RobloxPropertyValue.Float32Val)?.value ?: 0f }
                writeInterleavedFloat32(out, floats)
            }
            0x05 -> {
                for (v in values) {
                    writeF64LE(out, (v as? RobloxPropertyValue.Float64Val)?.value ?: 0.0)
                }
            }
            0x06 -> {
                val scales = FloatArray(values.size) { (values[it] as? RobloxPropertyValue.UDimVal)?.scale ?: 0f }
                val offsets = IntArray(values.size) { (values[it] as? RobloxPropertyValue.UDimVal)?.offset ?: 0 }
                writeInterleavedFloat32(out, scales)
                writeInterleavedInt32(out, offsets)
            }
            0x07 -> {
                val xs = FloatArray(values.size) { (values[it] as? RobloxPropertyValue.UDim2Val)?.xScale ?: 0f }
                val ys = FloatArray(values.size) { (values[it] as? RobloxPropertyValue.UDim2Val)?.yScale ?: 0f }
                val xo = IntArray(values.size) { (values[it] as? RobloxPropertyValue.UDim2Val)?.xOffset ?: 0 }
                val yo = IntArray(values.size) { (values[it] as? RobloxPropertyValue.UDim2Val)?.yOffset ?: 0 }
                writeInterleavedFloat32(out, xs)
                writeInterleavedFloat32(out, ys)
                writeInterleavedInt32(out, xo)
                writeInterleavedInt32(out, yo)
            }
            0x08 -> {
                for (v in values) {
                    val r = v as? RobloxPropertyValue.RayVal ?: RobloxPropertyValue.RayVal(0f, 0f, 0f, 0f, 0f, 0f)
                    writeF32LE(out, r.originX); writeF32LE(out, r.originY); writeF32LE(out, r.originZ)
                    writeF32LE(out, r.dirX); writeF32LE(out, r.dirY); writeF32LE(out, r.dirZ)
                }
            }
            0x09 -> for (v in values) out.write((v as? RobloxPropertyValue.FacesVal)?.mask ?: 0)
            0x0A -> for (v in values) out.write((v as? RobloxPropertyValue.AxesVal)?.mask ?: 0)
            0x0B -> {
                val ints = IntArray(values.size) { (values[it] as? RobloxPropertyValue.BrickColorVal)?.number ?: 194 }
                writeInterleavedU32Raw(out, ints)
            }
            0x0C -> {
                val rs = FloatArray(values.size) { (values[it] as? RobloxPropertyValue.Color3Val)?.r ?: 0f }
                val gs = FloatArray(values.size) { (values[it] as? RobloxPropertyValue.Color3Val)?.g ?: 0f }
                val bs = FloatArray(values.size) { (values[it] as? RobloxPropertyValue.Color3Val)?.b ?: 0f }
                writeInterleavedFloat32(out, rs)
                writeInterleavedFloat32(out, gs)
                writeInterleavedFloat32(out, bs)
            }
            0x0D -> {
                val xs = FloatArray(values.size) { (values[it] as? RobloxPropertyValue.Vector2Val)?.x ?: 0f }
                val ys = FloatArray(values.size) { (values[it] as? RobloxPropertyValue.Vector2Val)?.y ?: 0f }
                writeInterleavedFloat32(out, xs)
                writeInterleavedFloat32(out, ys)
            }
            0x0E -> {
                val xs = FloatArray(values.size) { (values[it] as? RobloxPropertyValue.Vector3Val)?.x ?: 0f }
                val ys = FloatArray(values.size) { (values[it] as? RobloxPropertyValue.Vector3Val)?.y ?: 0f }
                val zs = FloatArray(values.size) { (values[it] as? RobloxPropertyValue.Vector3Val)?.z ?: 0f }
                writeInterleavedFloat32(out, xs)
                writeInterleavedFloat32(out, ys)
                writeInterleavedFloat32(out, zs)
            }
            0x10 -> {
                val cframes = values.map { (it as? RobloxPropertyValue.CFrameVal) ?: RobloxPropertyValue.CFrameVal(0f, 0f, 0f) }
                writeCFrameArray(out, cframes)
            }
            0x12 -> {
                val enums = IntArray(values.size) { (values[it] as? RobloxPropertyValue.EnumVal)?.value ?: 0 }
                writeInterleavedU32Raw(out, enums)
            }
            0x13 -> {
                val refs = IntArray(values.size) { idx ->
                    val refStr = (values[idx] as? RobloxPropertyValue.RefVal)?.referent
                    if (refStr == null) -1 else (referentStringToId[refStr] ?: -1)
                }
                writeReferentsArray(out, refs)
            }
            0x14 -> {
                for (v in values) {
                    val vec = v as? RobloxPropertyValue.Vector3int16Val ?: RobloxPropertyValue.Vector3int16Val(0, 0, 0)
                    writeI16LE(out, vec.x); writeI16LE(out, vec.y); writeI16LE(out, vec.z)
                }
            }
            0x15 -> {
                for (v in values) {
                    val kps = (v as? RobloxPropertyValue.NumberSequenceVal)?.keypoints ?: emptyList()
                    writeI32LE(out, kps.size)
                    for (kp in kps) {
                        writeF32LE(out, kp.time); writeF32LE(out, kp.value); writeF32LE(out, kp.envelope)
                    }
                }
            }
            0x16 -> {
                for (v in values) {
                    val kps = (v as? RobloxPropertyValue.ColorSequenceVal)?.keypoints ?: emptyList()
                    writeI32LE(out, kps.size)
                    for (kp in kps) {
                        writeF32LE(out, kp.time); writeF32LE(out, kp.r); writeF32LE(out, kp.g); writeF32LE(out, kp.b); writeF32LE(out, kp.envelope)
                    }
                }
            }
            0x17 -> {
                for (v in values) {
                    val nr = v as? RobloxPropertyValue.NumberRangeVal ?: RobloxPropertyValue.NumberRangeVal(0f, 0f)
                    writeF32LE(out, nr.min); writeF32LE(out, nr.max)
                }
            }
            0x18 -> {
                val minX = FloatArray(values.size) { (values[it] as? RobloxPropertyValue.RectVal)?.minX ?: 0f }
                val minY = FloatArray(values.size) { (values[it] as? RobloxPropertyValue.RectVal)?.minY ?: 0f }
                val maxX = FloatArray(values.size) { (values[it] as? RobloxPropertyValue.RectVal)?.maxX ?: 0f }
                val maxY = FloatArray(values.size) { (values[it] as? RobloxPropertyValue.RectVal)?.maxY ?: 0f }
                writeInterleavedFloat32(out, minX)
                writeInterleavedFloat32(out, minY)
                writeInterleavedFloat32(out, maxX)
                writeInterleavedFloat32(out, maxY)
            }
            0x19 -> {
                for (v in values) {
                    val p = v as? RobloxPropertyValue.PhysicalPropertiesVal ?: RobloxPropertyValue.PhysicalPropertiesVal(false)
                    val flags = (if (p.customPhysics) 1 else 0) or (if (p.hasAcousticAbsorption) 2 else 0)
                    out.write(flags)
                    if (p.customPhysics) {
                        writeF32LE(out, p.density)
                        writeF32LE(out, p.friction)
                        writeF32LE(out, p.elasticity)
                        writeF32LE(out, p.frictionWeight)
                        writeF32LE(out, p.elasticityWeight)
                        if (p.hasAcousticAbsorption) writeF32LE(out, p.acousticAbsorption)
                    }
                }
            }
            0x1A -> {
                for (v in values) out.write((v as? RobloxPropertyValue.Color3uint8Val)?.r ?: 163)
                for (v in values) out.write((v as? RobloxPropertyValue.Color3uint8Val)?.g ?: 162)
                for (v in values) out.write((v as? RobloxPropertyValue.Color3uint8Val)?.b ?: 165)
            }
            0x1B -> {
                val longs = LongArray(values.size) { (values[it] as? RobloxPropertyValue.Int64Val)?.value ?: 0L }
                writeInterleavedInt64(out, longs)
            }
            0x1C -> {
                val indices = IntArray(values.size) { i ->
                    val key = when (val v = values[i]) {
                        is RobloxPropertyValue.SharedStringVal -> v.md5Key
                        is RobloxPropertyValue.NetAssetRefVal -> v.md5Key
                        else -> ""
                    }
                    sharedStringIndex[key] ?: 0
                }
                writeInterleavedU32Raw(out, indices)
            }
            0x1D -> {
                for (v in values) {
                    val bytes = (v as? RobloxPropertyValue.BytecodeVal)?.data?.bytes ?: ByteArray(0)
                    writeI32LE(out, bytes.size)
                    out.write(bytes)
                }
            }
            0x1E -> {
                out.write(0x10)
                val cframes = values.map {
                    (it as? RobloxPropertyValue.OptionalCFrameVal)?.value ?: RobloxPropertyValue.CFrameVal(0f, 0f, 0f)
                }
                writeCFrameArray(out, cframes)
                out.write(0x02)
                for (v in values) {
                    out.write(if ((v as? RobloxPropertyValue.OptionalCFrameVal)?.value != null) 1 else 0)
                }
            }
            0x1F -> {
                val items = Array(values.size) { i ->
                    val uid = values[i] as? RobloxPropertyValue.UniqueIdVal ?: RobloxPropertyValue.UniqueIdVal(0, 0, 0L)
                    ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN)
                        .putInt(uid.index)
                        .putInt(uid.time)
                        .putLong(uid.random)
                        .array()
                }
                writeInterleavedBytes(out, items, 16)
            }
            0x20 -> {
                for (v in values) {
                    val f = v as? RobloxPropertyValue.FontVal ?: RobloxPropertyValue.FontVal("")
                    writeBinString(out, f.family)
                    writeU16LE(out, f.weight)
                    out.write(if (f.style.equals("Italic", ignoreCase = true)) 1 else 0)
                    writeBinString(out, f.cachedFaceId ?: "")
                }
            }
            0x22 -> {
                val srcTypes = IntArray(values.size)
                val uris = mutableListOf<String>()
                val objRefs = mutableListOf<Int>()
                for (i in values.indices) {
                    val c = values[i] as? RobloxPropertyValue.ContentVal ?: RobloxPropertyValue.ContentVal(0)
                    srcTypes[i] = c.sourceType
                    if (c.sourceType == 1) uris.add(c.uri ?: "")
                    else if (c.sourceType == 2) {
                        val refId = c.objectRef?.let { referentStringToId[it] } ?: -1
                        objRefs.add(refId)
                    }
                }
                writeInterleavedU32Raw(out, srcTypes)
                writeI32LE(out, uris.size)
                for (u in uris) writeBinString(out, u)
                writeI32LE(out, objRefs.size)
                if (objRefs.isNotEmpty()) writeReferentsArray(out, objRefs.toIntArray())
                writeI32LE(out, 0) // ExternalObjectCount
            }
            0x23 -> {
                for (v in values) {
                    val m = v as? RobloxPropertyValue.AssetContentMapVal
                        ?: RobloxPropertyValue.AssetContentMapVal(2, null, emptyList())
                    out.write(m.flags)
                    if ((m.flags and 1) != 0) writeBinString(out, m.bundleAssetId ?: "0")
                    if ((m.flags and 2) != 0) {
                        writeI64LE(out, m.entries.size.toLong())
                        for (entry in m.entries) {
                            writeBinString(out, entry.key)
                            writeI32LE(out, entry.data.bytes.size)
                            out.write(entry.data.bytes)
                        }
                    }
                }
            }
            else -> {
                val raw = (values.firstOrNull() as? RobloxPropertyValue.RawBinaryVal)?.rawBytes?.bytes ?: return null
                out.write(raw)
            }
        }
        return out.toByteArray()
    }

    private fun writeCFrameArray(out: ByteArrayOutputStream, list: List<RobloxPropertyValue.CFrameVal>) {
        val xs = FloatArray(list.size)
        val ys = FloatArray(list.size)
        val zs = FloatArray(list.size)
        for (i in list.indices) {
            val cf = list[i]
            xs[i] = cf.x; ys[i] = cf.y; zs[i] = cf.z
            val specialId = findRotationId(cf)
            if (specialId != null) {
                out.write(specialId)
            } else {
                out.write(0)
                writeF32LE(out, cf.r00); writeF32LE(out, cf.r01); writeF32LE(out, cf.r02)
                writeF32LE(out, cf.r10); writeF32LE(out, cf.r11); writeF32LE(out, cf.r12)
                writeF32LE(out, cf.r20); writeF32LE(out, cf.r21); writeF32LE(out, cf.r22)
            }
        }
        writeInterleavedFloat32(out, xs)
        writeInterleavedFloat32(out, ys)
        writeInterleavedFloat32(out, zs)
    }

    private fun defaultForSample(sample: RobloxPropertyValue): RobloxPropertyValue = when (sample) {
        is RobloxPropertyValue.StringVal -> RobloxPropertyValue.StringVal("")
        is RobloxPropertyValue.ProtectedStringVal -> RobloxPropertyValue.ProtectedStringVal("")
        is RobloxPropertyValue.BoolVal -> RobloxPropertyValue.BoolVal(false)
        is RobloxPropertyValue.Int32Val -> RobloxPropertyValue.Int32Val(0)
        is RobloxPropertyValue.Int64Val -> RobloxPropertyValue.Int64Val(0L)
        is RobloxPropertyValue.Float32Val -> RobloxPropertyValue.Float32Val(0f)
        is RobloxPropertyValue.Float64Val -> RobloxPropertyValue.Float64Val(0.0)
        is RobloxPropertyValue.BrickColorVal -> RobloxPropertyValue.BrickColorVal(194)
        is RobloxPropertyValue.Color3Val -> RobloxPropertyValue.Color3Val(0f, 0f, 0f)
        is RobloxPropertyValue.Color3uint8Val -> RobloxPropertyValue.Color3uint8Val.fromRgb(163, 162, 165)
        is RobloxPropertyValue.Vector2Val -> RobloxPropertyValue.Vector2Val(0f, 0f)
        is RobloxPropertyValue.Vector3Val -> RobloxPropertyValue.Vector3Val(0f, 0f, 0f)
        is RobloxPropertyValue.Vector3int16Val -> RobloxPropertyValue.Vector3int16Val(0, 0, 0)
        is RobloxPropertyValue.CFrameVal -> RobloxPropertyValue.CFrameVal(0f, 0f, 0f)
        is RobloxPropertyValue.OptionalCFrameVal -> RobloxPropertyValue.OptionalCFrameVal(null)
        is RobloxPropertyValue.UDimVal -> RobloxPropertyValue.UDimVal(0f, 0)
        is RobloxPropertyValue.UDim2Val -> RobloxPropertyValue.UDim2Val(0f, 0, 0f, 0)
        is RobloxPropertyValue.EnumVal -> RobloxPropertyValue.EnumVal(0)
        is RobloxPropertyValue.RefVal -> RobloxPropertyValue.RefVal(null)
        is RobloxPropertyValue.ContentIdVal -> RobloxPropertyValue.ContentIdVal(null)
        is RobloxPropertyValue.ContentVal -> RobloxPropertyValue.ContentVal(0)
        is RobloxPropertyValue.NumberRangeVal -> RobloxPropertyValue.NumberRangeVal(0f, 0f)
        is RobloxPropertyValue.RectVal -> RobloxPropertyValue.RectVal(0f, 0f, 0f, 0f)
        is RobloxPropertyValue.RayVal -> RobloxPropertyValue.RayVal(0f, 0f, 0f, 0f, 0f, 0f)
        is RobloxPropertyValue.FacesVal -> RobloxPropertyValue.FacesVal(0)
        is RobloxPropertyValue.AxesVal -> RobloxPropertyValue.AxesVal(0)
        is RobloxPropertyValue.PhysicalPropertiesVal -> RobloxPropertyValue.PhysicalPropertiesVal(false)
        is RobloxPropertyValue.FontVal -> RobloxPropertyValue.FontVal("")
        is RobloxPropertyValue.NumberSequenceVal -> RobloxPropertyValue.NumberSequenceVal(emptyList())
        is RobloxPropertyValue.ColorSequenceVal -> RobloxPropertyValue.ColorSequenceVal(emptyList())
        is RobloxPropertyValue.SharedStringVal -> RobloxPropertyValue.SharedStringVal("")
        is RobloxPropertyValue.NetAssetRefVal -> RobloxPropertyValue.NetAssetRefVal("")
        is RobloxPropertyValue.UniqueIdVal -> RobloxPropertyValue.UniqueIdVal(0, 0, 0L)
        is RobloxPropertyValue.BinaryStringVal -> RobloxPropertyValue.BinaryStringVal(ByteBlob(ByteArray(0)))
        is RobloxPropertyValue.BytecodeVal -> RobloxPropertyValue.BytecodeVal(ByteBlob(ByteArray(0)))
        is RobloxPropertyValue.AssetContentMapVal -> RobloxPropertyValue.AssetContentMapVal(2, null, emptyList())
        is RobloxPropertyValue.RawXmlVal -> sample
        is RobloxPropertyValue.RawBinaryVal -> sample
    }

    // ---- Helper Binary Reader & Interleaving ----

    private class BinReader(private val data: ByteArray) {
        var pos = 0

        fun remainingBytes(): ByteArray {
            val slice = data.copyOfRange(pos, data.size)
            pos = data.size
            return slice
        }

        fun readU8(): Int = data[pos++].toInt() and 0xFF

        fun readU16LE(): Int {
            val v = (data[pos].toInt() and 0xFF) or ((data[pos + 1].toInt() and 0xFF) shl 8)
            pos += 2
            return v
        }

        fun readI16LE(): Short = readU16LE().toShort()

        fun readI32LE(): Int {
            val v = (data[pos].toInt() and 0xFF) or
                ((data[pos + 1].toInt() and 0xFF) shl 8) or
                ((data[pos + 2].toInt() and 0xFF) shl 16) or
                ((data[pos + 3].toInt() and 0xFF) shl 24)
            pos += 4
            return v
        }

        fun readI64LE(): Long {
            var v = 0L
            for (i in 0 until 8) {
                v = v or ((data[pos + i].toLong() and 0xFFL) shl (i * 8))
            }
            pos += 8
            return v
        }

        fun readF32LE(): Float = java.lang.Float.intBitsToFloat(readI32LE())

        fun readF64LE(): Double = java.lang.Double.longBitsToDouble(readI64LE())

        fun readBytes(n: Int): ByteArray {
            val out = data.copyOfRange(pos, pos + n)
            pos += n
            return out
        }

        fun readRawByteString(): ByteArray {
            val len = readI32LE()
            return readBytes(len)
        }

        fun readString(): String = String(readRawByteString(), Charsets.UTF_8)

        fun readDeinterleavedBytes(count: Int, width: Int): Array<ByteArray> {
            val total = count * width
            val out = Array(count) { ByteArray(width) }
            for (b in 0 until width) {
                for (i in 0 until count) {
                    out[i][b] = data[pos + b * count + i]
                }
            }
            pos += total
            return out
        }

        fun readInterleavedU32Raw(count: Int): IntArray {
            val items = readDeinterleavedBytes(count, 4)
            return IntArray(count) { i ->
                val b = items[i]
                ((b[0].toInt() and 0xFF) shl 24) or
                    ((b[1].toInt() and 0xFF) shl 16) or
                    ((b[2].toInt() and 0xFF) shl 8) or
                    (b[3].toInt() and 0xFF)
            }
        }

        fun readInterleavedInt32(count: Int): IntArray {
            val raw = readInterleavedU32Raw(count)
            return IntArray(count) { untransformInt32(raw[it]) }
        }

        fun readInterleavedFloat32(count: Int): FloatArray {
            val raw = readInterleavedU32Raw(count)
            return FloatArray(count) { robloxBitsToFloat(raw[it]) }
        }

        fun readInterleavedInt64(count: Int): LongArray {
            val items = readDeinterleavedBytes(count, 8)
            return LongArray(count) { i ->
                val b = items[i]
                var packed = 0L
                for (k in 0 until 8) {
                    packed = (packed shl 8) or (b[k].toLong() and 0xFFL)
                }
                untransformInt64(packed)
            }
        }

        fun readReferentsArray(count: Int): IntArray {
            val deltas = readInterleavedInt32(count)
            val result = IntArray(count)
            var acc = 0
            for (i in 0 until count) {
                acc += deltas[i]
                result[i] = acc
            }
            return result
        }
    }

    // ---- Low-level Bitwise & Interleave Helpers ----

    private fun transformInt32(x: Int): Int = (x shl 1) xor (x shr 31)
    private fun untransformInt32(x: Int): Int = (x ushr 1) xor -(x and 1)

    private fun transformInt64(x: Long): Long = (x shl 1) xor (x shr 63)
    private fun untransformInt64(x: Long): Long = (x ushr 1) xor -(x and 1L)

    private fun floatToRobloxBits(v: Float): Int {
        val ieee = java.lang.Float.floatToRawIntBits(v)
        return Integer.rotateLeft(ieee, 1)
    }

    private fun robloxBitsToFloat(bits: Int): Float {
        val ieee = Integer.rotateRight(bits, 1)
        return java.lang.Float.intBitsToFloat(ieee)
    }

    private fun writeU16LE(out: ByteArrayOutputStream, v: Int) {
        out.write(v and 0xFF)
        out.write((v ushr 8) and 0xFF)
    }

    private fun writeI16LE(out: ByteArrayOutputStream, v: Short) = writeU16LE(out, v.toInt())

    private fun writeI32LE(out: ByteArrayOutputStream, v: Int) {
        out.write(v and 0xFF)
        out.write((v ushr 8) and 0xFF)
        out.write((v ushr 16) and 0xFF)
        out.write((v ushr 24) and 0xFF)
    }

    private fun writeI64LE(out: ByteArrayOutputStream, v: Long) {
        for (i in 0 until 8) out.write(((v ushr (i * 8)) and 0xFFL).toInt())
    }

    private fun writeF32LE(out: ByteArrayOutputStream, v: Float) =
        writeI32LE(out, java.lang.Float.floatToRawIntBits(v))

    private fun writeF64LE(out: ByteArrayOutputStream, v: Double) =
        writeI64LE(out, java.lang.Double.doubleToRawLongBits(v))

    private fun writeBinString(out: ByteArrayOutputStream, s: String) {
        val bytes = s.toByteArray(Charsets.UTF_8)
        writeI32LE(out, bytes.size)
        out.write(bytes)
    }

    private fun writeInterleavedBytes(out: ByteArrayOutputStream, items: Array<ByteArray>, width: Int) {
        for (b in 0 until width) {
            for (i in items.indices) {
                out.write(items[i][b].toInt() and 0xFF)
            }
        }
    }

    private fun writeInterleavedU32Raw(out: ByteArrayOutputStream, values: IntArray) {
        for (shift in intArrayOf(24, 16, 8, 0)) {
            for (v in values) {
                out.write((v ushr shift) and 0xFF)
            }
        }
    }

    private fun writeInterleavedInt32(out: ByteArrayOutputStream, values: IntArray) {
        val transformed = IntArray(values.size) { transformInt32(values[it]) }
        writeInterleavedU32Raw(out, transformed)
    }

    private fun writeInterleavedFloat32(out: ByteArrayOutputStream, values: FloatArray) {
        val bits = IntArray(values.size) { floatToRobloxBits(values[it]) }
        writeInterleavedU32Raw(out, bits)
    }

    private fun writeInterleavedInt64(out: ByteArrayOutputStream, values: LongArray) {
        val transformed = LongArray(values.size) { transformInt64(values[it]) }
        for (byteIdx in 7 downTo 0) {
            val shift = byteIdx * 8
            for (v in transformed) {
                out.write(((v ushr shift) and 0xFFL).toInt())
            }
        }
    }

    private fun writeReferentsArray(out: ByteArrayOutputStream, refs: IntArray) {
        val deltas = IntArray(refs.size)
        var prev = 0
        for (i in refs.indices) {
            deltas[i] = refs[i] - prev
            prev = refs[i]
        }
        writeInterleavedInt32(out, deltas)
    }

    // ---- CFrame 24 Special Rotation Matrix Table ----

    private val specialRotations: Map<Int, FloatArray> = mapOf(
        0x02 to eulerYXZ(0, 0, 0),
        0x03 to eulerYXZ(90, 0, 0),
        0x05 to eulerYXZ(0, 180, 180),
        0x06 to eulerYXZ(-90, 0, 0),
        0x07 to eulerYXZ(0, 180, 90),
        0x09 to eulerYXZ(0, 90, 90),
        0x0A to eulerYXZ(0, 0, 90),
        0x0C to eulerYXZ(0, -90, 90),
        0x0D to eulerYXZ(-90, -90, 0),
        0x0E to eulerYXZ(0, -90, 0),
        0x10 to eulerYXZ(90, -90, 0),
        0x11 to eulerYXZ(0, 90, 180),
        0x14 to eulerYXZ(0, 180, 0),
        0x15 to eulerYXZ(-90, -180, 0),
        0x17 to eulerYXZ(0, 0, 180),
        0x18 to eulerYXZ(90, 180, 0),
        0x19 to eulerYXZ(0, 0, -90),
        0x1B to eulerYXZ(0, -90, -90),
        0x1C to eulerYXZ(0, -180, -90),
        0x1E to eulerYXZ(0, 90, -90),
        0x1F to eulerYXZ(90, 90, 0),
        0x20 to eulerYXZ(0, 90, 0),
        0x22 to eulerYXZ(-90, 90, 0),
        0x23 to eulerYXZ(0, -90, 180)
    )

    private fun rotationMatrixForId(id: Int): FloatArray =
        specialRotations[id]?.copyOf() ?: floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f)

    private fun findRotationId(cf: RobloxPropertyValue.CFrameVal): Int? {
        val eps = 1e-5f
        for ((id, m) in specialRotations) {
            if (abs(cf.r00 - m[0]) < eps && abs(cf.r01 - m[1]) < eps && abs(cf.r02 - m[2]) < eps &&
                abs(cf.r10 - m[3]) < eps && abs(cf.r11 - m[4]) < eps && abs(cf.r12 - m[5]) < eps &&
                abs(cf.r20 - m[6]) < eps && abs(cf.r21 - m[7]) < eps && abs(cf.r22 - m[8]) < eps
            ) {
                return id
            }
        }
        return null
    }

    private fun eulerYXZ(degX: Int, degY: Int, degZ: Int): FloatArray {
        val cx = cosDeg(degX); val sx = sinDeg(degX)
        val cy = cosDeg(degY); val sy = sinDeg(degY)
        val cz = cosDeg(degZ); val sz = sinDeg(degZ)

        // Ry * Rx
        val yx00 = cy; val yx01 = sy * sx; val yx02 = sy * cx
        val yx10 = 0f; val yx11 = cx;      val yx12 = -sx
        val yx20 = -sy; val yx21 = cy * sx; val yx22 = cy * cx

        // (Ry * Rx) * Rz
        return floatArrayOf(
            yx00 * cz + yx01 * sz, yx00 * -sz + yx01 * cz, yx02,
            yx10 * cz + yx11 * sz, yx10 * -sz + yx11 * cz, yx12,
            yx20 * cz + yx21 * sz, yx20 * -sz + yx21 * cz, yx22
        )
    }

    private fun sinDeg(deg: Int): Float = when (((deg % 360) + 360) % 360) {
        90 -> 1f
        270 -> -1f
        else -> 0f
    }

    private fun cosDeg(deg: Int): Float = when (((deg % 360) + 360) % 360) {
        0 -> 1f
        180 -> -1f
        else -> 0f
    }

    private data class BinaryRefPlaceholder(val refId: Int)

    private data class BinaryContentObjectRefPlaceholder(val refId: Int)

    private data class MutableBinaryNode(
        val referent: String,
        val className: String,
        val isService: Boolean,
        val properties: LinkedHashMap<String, RobloxPropertyValue> = linkedMapOf(),
        val children: MutableList<MutableBinaryNode> = mutableListOf()
    ) {
        fun freeze(): RobloxInstance = RobloxInstance(
            referent = referent,
            className = className,
            isService = isService,
            properties = properties,
            children = children.map { it.freeze() }
        )
    }
}
