package com.forkt.studio.data.codec

import com.forkt.studio.data.model.*
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.ByteArrayInputStream
import java.io.StringWriter
import java.util.Base64
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.transform.OutputKeys
import javax.xml.transform.TransformerFactory
import javax.xml.transform.dom.DOMSource
import javax.xml.transform.stream.StreamResult

object RobloxXmlCodec {

    private val knownServices = setOf(
        "Workspace", "Players", "Lighting", "MaterialService", "NetworkClient",
        "ReplicatedFirst", "ReplicatedStorage", "ServerScriptService", "ServerStorage",
        "StarterGui", "StarterPack", "StarterPlayer", "StarterPlayerScripts",
        "StarterCharacterScripts", "Teams", "SoundService", "Chat", "TextChatService",
        "LocalizationService", "TestService", "VRService", "RunService"
    )

    fun decode(displayName: String, bytes: ByteArray, format: RobloxFormat): RobloxProject {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            isCoalescing = false
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        }
        val doc = factory.newDocumentBuilder().parse(ByteArrayInputStream(bytes))
        val root = doc.documentElement
        if (root.tagName != "roblox") {
            error("Invalid Roblox XML: expected <roblox> root, found <${root.tagName}>")
        }

        val meta = LinkedHashMap<String, String>()
        val externals = mutableListOf<String>()
        val sharedStrings = LinkedHashMap<String, ByteBlob>()
        val instances = mutableListOf<RobloxInstance>()

        for (child in root.childElements()) {
            when (child.tagName) {
                "Meta" -> {
                    val key = child.getAttribute("name")
                    if (key.isNotEmpty()) meta[key] = child.textContent ?: ""
                }
                "External" -> {
                    externals.add(child.textContent ?: "null")
                }
                "SharedStrings" -> {
                    for (ss in child.childElements()) {
                        if (ss.tagName == "SharedString") {
                            val md5 = ss.getAttribute("md5")
                            val rawB64 = (ss.textContent ?: "").replace("\\s+".toRegex(), "")
                            val decoded = runCatching { Base64.getDecoder().decode(rawB64) }.getOrDefault(ByteArray(0))
                            if (md5.isNotEmpty()) sharedStrings[md5] = ByteBlob(decoded)
                        }
                    }
                }
                "Item" -> {
                    instances.add(parseItem(child, isTopLevel = true))
                }
            }
        }

        return RobloxProject(
            displayName = displayName,
            format = format,
            meta = meta,
            externalElements = externals.ifEmpty { listOf("null", "null") },
            sharedStrings = sharedStrings,
            rootInstances = instances,
            isDirty = false
        )
    }

    private fun parseItem(element: Element, isTopLevel: Boolean): RobloxInstance {
        val className = element.getAttribute("class").ifEmpty { "Instance" }
        val referent = element.getAttribute("referent").ifEmpty { RobloxInstance.newReferent() }
        val props = LinkedHashMap<String, RobloxPropertyValue>()
        val children = mutableListOf<RobloxInstance>()

        for (child in element.childElements()) {
            when (child.tagName) {
                "Properties" -> {
                    for (propEl in child.childElements()) {
                        val propName = propEl.getAttribute("name")
                        if (propName.isNotEmpty()) {
                            props[propName] = parseProperty(propEl)
                        }
                    }
                }
                "Item" -> {
                    children.add(parseItem(child, isTopLevel = false))
                }
            }
        }

        return RobloxInstance(
            referent = referent,
            className = className,
            isService = isTopLevel && className in knownServices,
            properties = props,
            children = children
        )
    }

    private fun parseProperty(el: Element): RobloxPropertyValue {
        val tag = el.tagName
        val text = el.textContent ?: ""
        return when (tag) {
            "string" -> RobloxPropertyValue.StringVal(text)
            "ProtectedString" -> RobloxPropertyValue.ProtectedStringVal(text)
            "bool" -> RobloxPropertyValue.BoolVal(text.trim().equals("true", ignoreCase = true))
            "int" -> RobloxPropertyValue.Int32Val(text.trim().toIntOrNull() ?: 0)
            "int64" -> RobloxPropertyValue.Int64Val(text.trim().toLongOrNull() ?: 0L)
            "float" -> RobloxPropertyValue.Float32Val(parseRobloxFloat(text))
            "double" -> RobloxPropertyValue.Float64Val(parseRobloxDouble(text))
            "BrickColor" -> RobloxPropertyValue.BrickColorVal(text.trim().toIntOrNull() ?: 194)
            "token" -> RobloxPropertyValue.EnumVal(text.trim().toIntOrNull() ?: 0)
            "Ref" -> RobloxPropertyValue.RefVal(text.trim().takeIf { it.isNotEmpty() && it != "null" })
            "SharedString" -> RobloxPropertyValue.SharedStringVal(text.trim())
            "NetAssetRef" -> RobloxPropertyValue.NetAssetRefVal(text.trim())
            "BinaryString" -> {
                val cleaned = text.replace("\\s+".toRegex(), "")
                val bytes = runCatching { Base64.getDecoder().decode(cleaned) }.getOrDefault(ByteArray(0))
                RobloxPropertyValue.BinaryStringVal(ByteBlob(bytes))
            }
            "Color3" -> {
                val r = el.childText("R")?.let(::parseRobloxFloat) ?: 0f
                val g = el.childText("G")?.let(::parseRobloxFloat) ?: 0f
                val b = el.childText("B")?.let(::parseRobloxFloat) ?: 0f
                RobloxPropertyValue.Color3Val(r, g, b)
            }
            "Color3uint8" -> {
                val packed = text.trim().toLongOrNull() ?: 0xFFA3A2A5L
                RobloxPropertyValue.Color3uint8Val(packed)
            }
            "Vector2" -> {
                val x = el.childText("X")?.let(::parseRobloxFloat) ?: 0f
                val y = el.childText("Y")?.let(::parseRobloxFloat) ?: 0f
                RobloxPropertyValue.Vector2Val(x, y)
            }
            "Vector3" -> {
                val x = el.childText("X")?.let(::parseRobloxFloat) ?: 0f
                val y = el.childText("Y")?.let(::parseRobloxFloat) ?: 0f
                val z = el.childText("Z")?.let(::parseRobloxFloat) ?: 0f
                RobloxPropertyValue.Vector3Val(x, y, z)
            }
            "Vector3int16" -> {
                val x = el.childText("X")?.trim()?.toShortOrNull() ?: 0
                val y = el.childText("Y")?.trim()?.toShortOrNull() ?: 0
                val z = el.childText("Z")?.trim()?.toShortOrNull() ?: 0
                RobloxPropertyValue.Vector3int16Val(x, y, z)
            }
            "CoordinateFrame" -> parseCFrameElement(el)
            "OptionalCoordinateFrame" -> {
                val cfEl = el.childElements().firstOrNull { it.tagName == "CFrame" }
                RobloxPropertyValue.OptionalCFrameVal(cfEl?.let(::parseCFrameElement))
            }
            "UDim" -> {
                val s = el.childText("S")?.let(::parseRobloxFloat) ?: 0f
                val o = el.childText("O")?.trim()?.toIntOrNull() ?: 0
                RobloxPropertyValue.UDimVal(s, o)
            }
            "UDim2" -> {
                val xs = el.childText("XS")?.let(::parseRobloxFloat) ?: 0f
                val xo = el.childText("XO")?.trim()?.toIntOrNull() ?: 0
                val ys = el.childText("YS")?.let(::parseRobloxFloat) ?: 0f
                val yo = el.childText("YO")?.trim()?.toIntOrNull() ?: 0
                RobloxPropertyValue.UDim2Val(xs, xo, ys, yo)
            }
            "ContentId" -> {
                val urlEl = el.childElements().firstOrNull { it.tagName == "url" }
                RobloxPropertyValue.ContentIdVal(urlEl?.textContent)
            }
            "Content" -> {
                val first = el.childElements().firstOrNull()
                when (first?.tagName) {
                    "uri" -> RobloxPropertyValue.ContentVal(1, uri = first.textContent ?: "")
                    "Ref" -> RobloxPropertyValue.ContentVal(2, objectRef = first.textContent?.trim())
                    "url" -> RobloxPropertyValue.ContentVal(1, uri = first.textContent ?: "")
                    else -> RobloxPropertyValue.ContentVal(0)
                }
            }
            "NumberRange" -> {
                val parts = text.trim().split("\\s+".toRegex()).filter { it.isNotEmpty() }
                val min = parts.getOrNull(0)?.let(::parseRobloxFloat) ?: 0f
                val max = parts.getOrNull(1)?.let(::parseRobloxFloat) ?: min
                RobloxPropertyValue.NumberRangeVal(min, max)
            }
            "Rect2D" -> {
                val minEl = el.childElements().firstOrNull { it.tagName == "min" }
                val maxEl = el.childElements().firstOrNull { it.tagName == "max" }
                RobloxPropertyValue.RectVal(
                    minX = minEl?.childText("X")?.let(::parseRobloxFloat) ?: 0f,
                    minY = minEl?.childText("Y")?.let(::parseRobloxFloat) ?: 0f,
                    maxX = maxEl?.childText("X")?.let(::parseRobloxFloat) ?: 0f,
                    maxY = maxEl?.childText("Y")?.let(::parseRobloxFloat) ?: 0f
                )
            }
            "Ray" -> {
                val orig = el.childElements().firstOrNull { it.tagName == "origin" }
                val dir = el.childElements().firstOrNull { it.tagName == "direction" }
                RobloxPropertyValue.RayVal(
                    originX = orig?.childText("X")?.let(::parseRobloxFloat) ?: 0f,
                    originY = orig?.childText("Y")?.let(::parseRobloxFloat) ?: 0f,
                    originZ = orig?.childText("Z")?.let(::parseRobloxFloat) ?: 0f,
                    dirX = dir?.childText("X")?.let(::parseRobloxFloat) ?: 0f,
                    dirY = dir?.childText("Y")?.let(::parseRobloxFloat) ?: 0f,
                    dirZ = dir?.childText("Z")?.let(::parseRobloxFloat) ?: 0f
                )
            }
            "Faces" -> {
                val mask = el.childText("faces")?.trim()?.toIntOrNull() ?: 0
                RobloxPropertyValue.FacesVal(mask)
            }
            "Axes" -> {
                val mask = el.childText("axes")?.trim()?.toIntOrNull() ?: 0
                RobloxPropertyValue.AxesVal(mask)
            }
            "PhysicalProperties" -> {
                val custom = el.childText("CustomPhysics")?.trim()?.equals("true", ignoreCase = true) == true
                if (!custom) {
                    RobloxPropertyValue.PhysicalPropertiesVal(customPhysics = false)
                } else {
                    val acousticText = el.childText("AcousticAbsorption")
                    RobloxPropertyValue.PhysicalPropertiesVal(
                        customPhysics = true,
                        density = el.childText("Density")?.let(::parseRobloxFloat) ?: 0.7f,
                        friction = el.childText("Friction")?.let(::parseRobloxFloat) ?: 0.3f,
                        elasticity = el.childText("Elasticity")?.let(::parseRobloxFloat) ?: 0.5f,
                        frictionWeight = el.childText("FrictionWeight")?.let(::parseRobloxFloat) ?: 1f,
                        elasticityWeight = el.childText("ElasticityWeight")?.let(::parseRobloxFloat) ?: 1f,
                        acousticAbsorption = acousticText?.let(::parseRobloxFloat) ?: 1f,
                        hasAcousticAbsorption = acousticText != null
                    )
                }
            }
            "Font" -> {
                val familyEl = el.childElements().firstOrNull { it.tagName == "Family" }
                val familyUri = familyEl?.childElements()?.firstOrNull()?.textContent ?: ""
                val weight = el.childText("Weight")?.trim()?.toIntOrNull() ?: 400
                val style = el.childText("Style")?.trim() ?: "Normal"
                val cachedEl = el.childElements().firstOrNull { it.tagName == "CachedFaceId" }
                val cachedUri = cachedEl?.childElements()?.firstOrNull { it.tagName != "null" }?.textContent
                RobloxPropertyValue.FontVal(familyUri, weight, style, cachedUri)
            }
            "NumberSequence" -> {
                val nums = text.trim().split("\\s+".toRegex()).filter { it.isNotEmpty() }.map(::parseRobloxFloat)
                val pts = nums.chunked(3).mapNotNull { chunk ->
                    if (chunk.size == 3) NumberSequencePoint(chunk[0], chunk[1], chunk[2]) else null
                }
                RobloxPropertyValue.NumberSequenceVal(pts)
            }
            "ColorSequence" -> {
                val nums = text.trim().split("\\s+".toRegex()).filter { it.isNotEmpty() }.map(::parseRobloxFloat)
                val pts = nums.chunked(5).mapNotNull { chunk ->
                    if (chunk.size == 5) ColorSequencePoint(chunk[0], chunk[1], chunk[2], chunk[3], chunk[4]) else null
                }
                RobloxPropertyValue.ColorSequenceVal(pts)
            }
            "UniqueId" -> {
                val hex = text.trim().padEnd(32, '0')
                val bytes = hex.chunked(2).take(16).map { it.toIntOrNull(16)?.toByte() ?: 0 }.toByteArray()
                val xmlRandom = readU64BE(bytes, 0)
                val random = java.lang.Long.rotateRight(xmlRandom, 1)
                val time = readU32BE(bytes, 8).toInt()
                val index = readU32BE(bytes, 12).toInt()
                RobloxPropertyValue.UniqueIdVal(index, time, random)
            }
            else -> {
                val attrs = LinkedHashMap<String, String>()
                for (i in 0 until el.attributes.length) {
                    val attr = el.attributes.item(i)
                    if (attr.nodeName != "name") {
                        attrs[attr.nodeName] = attr.nodeValue
                    }
                }
                RobloxPropertyValue.RawXmlVal(
                    tagName = tag,
                    attributes = attrs,
                    rawInnerXml = serializeInnerNodes(el)
                )
            }
        }
    }

    private fun parseCFrameElement(el: Element): RobloxPropertyValue.CFrameVal {
        return RobloxPropertyValue.CFrameVal(
            x = el.childText("X")?.let(::parseRobloxFloat) ?: 0f,
            y = el.childText("Y")?.let(::parseRobloxFloat) ?: 0f,
            z = el.childText("Z")?.let(::parseRobloxFloat) ?: 0f,
            r00 = el.childText("R00")?.let(::parseRobloxFloat) ?: 1f,
            r01 = el.childText("R01")?.let(::parseRobloxFloat) ?: 0f,
            r02 = el.childText("R02")?.let(::parseRobloxFloat) ?: 0f,
            r10 = el.childText("R10")?.let(::parseRobloxFloat) ?: 0f,
            r11 = el.childText("R11")?.let(::parseRobloxFloat) ?: 1f,
            r12 = el.childText("R12")?.let(::parseRobloxFloat) ?: 0f,
            r20 = el.childText("R20")?.let(::parseRobloxFloat) ?: 0f,
            r21 = el.childText("R21")?.let(::parseRobloxFloat) ?: 0f,
            r22 = el.childText("R22")?.let(::parseRobloxFloat) ?: 1f
        )
    }

    fun encode(project: RobloxProject): ByteArray {
        val sb = StringBuilder(4096)
        sb.append("<roblox xmlns:xmime=\"http://www.w3.org/2005/05/xmlmime\" ")
        sb.append("xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\" ")
        sb.append("xsi:noNamespaceSchemaLocation=\"http://www.roblox.com/roblox.xsd\" ")
        sb.append("version=\"4\">\n")

        for (ext in project.externalElements) {
            sb.append("\t<External>${escapeXml(ext)}</External>\n")
        }
        for ((key, value) in project.meta) {
            sb.append("\t<Meta name=\"${escapeAttr(key)}\">${escapeXml(value)}</Meta>\n")
        }
        for (item in project.rootInstances) {
            writeItem(sb, item, indent = 1)
        }
        if (project.sharedStrings.isNotEmpty()) {
            sb.append("\t<SharedStrings>\n")
            for ((md5, blob) in project.sharedStrings) {
                val b64 = Base64.getEncoder().encodeToString(blob.bytes)
                sb.append("\t\t<SharedString md5=\"${escapeAttr(md5)}\">$b64</SharedString>\n")
            }
            sb.append("\t</SharedStrings>\n")
        }
        sb.append("</roblox>\n")
        return sb.toString().toByteArray(Charsets.UTF_8)
    }

    private fun writeItem(sb: StringBuilder, item: RobloxInstance, indent: Int) {
        val pad = "\t".repeat(indent)
        val propPad = "\t".repeat(indent + 1)
        sb.append("$pad<Item class=\"${escapeAttr(item.className)}\" referent=\"${escapeAttr(item.referent)}\">\n")
        sb.append("$propPad<Properties>\n")
        for ((propName, propVal) in item.properties) {
            writeProperty(sb, propName, propVal, indent + 2)
        }
        sb.append("$propPad</Properties>\n")
        for (child in item.children) {
            writeItem(sb, child, indent + 1)
        }
        sb.append("$pad</Item>\n")
    }

    private fun writeProperty(sb: StringBuilder, name: String, value: RobloxPropertyValue, indent: Int) {
        val pad = "\t".repeat(indent)
        val childPad = "\t".repeat(indent + 1)
        val n = escapeAttr(name)
        when (value) {
            is RobloxPropertyValue.StringVal ->
                sb.append("$pad<string name=\"$n\">${escapeXml(value.value)}</string>\n")
            is RobloxPropertyValue.ProtectedStringVal -> {
                val safeCdata = value.value.replace("]]>", "]]]]><![CDATA[>")
                sb.append("$pad<ProtectedString name=\"$n\"><![CDATA[$safeCdata]]></ProtectedString>\n")
            }
            is RobloxPropertyValue.BoolVal ->
                sb.append("$pad<bool name=\"$n\">${value.value}</bool>\n")
            is RobloxPropertyValue.Int32Val ->
                sb.append("$pad<int name=\"$n\">${value.value}</int>\n")
            is RobloxPropertyValue.Int64Val ->
                sb.append("$pad<int64 name=\"$n\">${value.value}</int64>\n")
            is RobloxPropertyValue.Float32Val ->
                sb.append("$pad<float name=\"$n\">${formatFloat(value.value)}</float>\n")
            is RobloxPropertyValue.Float64Val ->
                sb.append("$pad<double name=\"$n\">${formatDouble(value.value)}</double>\n")
            is RobloxPropertyValue.BrickColorVal ->
                sb.append("$pad<int name=\"$n\">${value.number}</int>\n")
            is RobloxPropertyValue.EnumVal ->
                sb.append("$pad<token name=\"$n\">${value.value}</token>\n")
            is RobloxPropertyValue.RefVal ->
                sb.append("$pad<Ref name=\"$n\">${escapeXml(value.referent ?: "null")}</Ref>\n")
            is RobloxPropertyValue.SharedStringVal ->
                sb.append("$pad<SharedString name=\"$n\">${escapeXml(value.md5Key)}</SharedString>\n")
            is RobloxPropertyValue.NetAssetRefVal ->
                sb.append("$pad<NetAssetRef name=\"$n\">${escapeXml(value.md5Key)}</NetAssetRef>\n")
            is RobloxPropertyValue.BinaryStringVal -> {
                val b64 = Base64.getEncoder().encodeToString(value.data.bytes)
                sb.append("$pad<BinaryString name=\"$n\">$b64</BinaryString>\n")
            }
            is RobloxPropertyValue.BytecodeVal -> {
                val b64 = Base64.getEncoder().encodeToString(value.data.bytes)
                sb.append("$pad<BinaryString name=\"$n\">$b64</BinaryString>\n")
            }
            is RobloxPropertyValue.Color3uint8Val ->
                sb.append("$pad<Color3uint8 name=\"$n\">${value.argb}</Color3uint8>\n")
            is RobloxPropertyValue.Color3Val -> {
                sb.append("$pad<Color3 name=\"$n\">\n")
                sb.append("$childPad<R>${formatFloat(value.r)}</R>\n")
                sb.append("$childPad<G>${formatFloat(value.g)}</G>\n")
                sb.append("$childPad<B>${formatFloat(value.b)}</B>\n")
                sb.append("$pad</Color3>\n")
            }
            is RobloxPropertyValue.Vector2Val -> {
                sb.append("$pad<Vector2 name=\"$n\">\n")
                sb.append("$childPad<X>${formatFloat(value.x)}</X>\n")
                sb.append("$childPad<Y>${formatFloat(value.y)}</Y>\n")
                sb.append("$pad</Vector2>\n")
            }
            is RobloxPropertyValue.Vector3Val -> {
                sb.append("$pad<Vector3 name=\"$n\">\n")
                sb.append("$childPad<X>${formatFloat(value.x)}</X>\n")
                sb.append("$childPad<Y>${formatFloat(value.y)}</Y>\n")
                sb.append("$childPad<Z>${formatFloat(value.z)}</Z>\n")
                sb.append("$pad</Vector3>\n")
            }
            is RobloxPropertyValue.Vector3int16Val -> {
                sb.append("$pad<Vector3int16 name=\"$n\">\n")
                sb.append("$childPad<X>${value.x}</X>\n")
                sb.append("$childPad<Y>${value.y}</Y>\n")
                sb.append("$childPad<Z>${value.z}</Z>\n")
                sb.append("$pad</Vector3int16>\n")
            }
            is RobloxPropertyValue.CFrameVal -> {
                sb.append("$pad<CoordinateFrame name=\"$n\">\n")
                writeCFrameBody(sb, value, indent + 1)
                sb.append("$pad</CoordinateFrame>\n")
            }
            is RobloxPropertyValue.OptionalCFrameVal -> {
                if (value.value == null) {
                    sb.append("$pad<OptionalCoordinateFrame name=\"$n\"></OptionalCoordinateFrame>\n")
                } else {
                    sb.append("$pad<OptionalCoordinateFrame name=\"$n\">\n")
                    sb.append("$childPad<CFrame>\n")
                    writeCFrameBody(sb, value.value, indent + 2)
                    sb.append("$childPad</CFrame>\n")
                    sb.append("$pad</OptionalCoordinateFrame>\n")
                }
            }
            is RobloxPropertyValue.UDimVal -> {
                sb.append("$pad<UDim name=\"$n\">\n")
                sb.append("$childPad<S>${formatFloat(value.scale)}</S>\n")
                sb.append("$childPad<O>${value.offset}</O>\n")
                sb.append("$pad</UDim>\n")
            }
            is RobloxPropertyValue.UDim2Val -> {
                sb.append("$pad<UDim2 name=\"$n\">\n")
                sb.append("$childPad<XS>${formatFloat(value.xScale)}</XS>\n")
                sb.append("$childPad<XO>${value.xOffset}</XO>\n")
                sb.append("$childPad<YS>${formatFloat(value.yScale)}</YS>\n")
                sb.append("$childPad<YO>${value.yOffset}</YO>\n")
                sb.append("$pad</UDim2>\n")
            }
            is RobloxPropertyValue.ContentIdVal -> {
                if (value.url.isNullOrEmpty()) {
                    sb.append("$pad<ContentId name=\"$n\"><null></null></ContentId>\n")
                } else {
                    sb.append("$pad<ContentId name=\"$n\"><url>${escapeXml(value.url)}</url></ContentId>\n")
                }
            }
            is RobloxPropertyValue.ContentVal -> {
                when (value.sourceType) {
                    1 -> sb.append("$pad<Content name=\"$n\"><uri>${escapeXml(value.uri.orEmpty())}</uri></Content>\n")
                    2 -> sb.append("$pad<Content name=\"$n\"><Ref>${escapeXml(value.objectRef ?: "null")}</Ref></Content>\n")
                    else -> sb.append("$pad<Content name=\"$n\"><null></null></Content>\n")
                }
            }
            is RobloxPropertyValue.NumberRangeVal ->
                sb.append("$pad<NumberRange name=\"$n\">${formatFloat(value.min)} ${formatFloat(value.max)} </NumberRange>\n")
            is RobloxPropertyValue.RectVal -> {
                sb.append("$pad<Rect2D name=\"$n\">\n")
                sb.append("$childPad<min><X>${formatFloat(value.minX)}</X><Y>${formatFloat(value.minY)}</Y></min>\n")
                sb.append("$childPad<max><X>${formatFloat(value.maxX)}</X><Y>${formatFloat(value.maxY)}</Y></max>\n")
                sb.append("$pad</Rect2D>\n")
            }
            is RobloxPropertyValue.RayVal -> {
                sb.append("$pad<Ray name=\"$n\">\n")
                sb.append("$childPad<origin><X>${formatFloat(value.originX)}</X><Y>${formatFloat(value.originY)}</Y><Z>${formatFloat(value.originZ)}</Z></origin>\n")
                sb.append("$childPad<direction><X>${formatFloat(value.dirX)}</X><Y>${formatFloat(value.dirY)}</Y><Z>${formatFloat(value.dirZ)}</Z></direction>\n")
                sb.append("$pad</Ray>\n")
            }
            is RobloxPropertyValue.FacesVal ->
                sb.append("$pad<Faces name=\"$n\"><faces>${value.mask}</faces></Faces>\n")
            is RobloxPropertyValue.AxesVal ->
                sb.append("$pad<Axes name=\"$n\"><axes>${value.mask}</axes></Axes>\n")
            is RobloxPropertyValue.PhysicalPropertiesVal -> {
                sb.append("$pad<PhysicalProperties name=\"$n\">\n")
                sb.append("$childPad<CustomPhysics>${value.customPhysics}</CustomPhysics>\n")
                if (value.customPhysics) {
                    sb.append("$childPad<Density>${formatFloat(value.density)}</Density>\n")
                    sb.append("$childPad<Friction>${formatFloat(value.friction)}</Friction>\n")
                    sb.append("$childPad<Elasticity>${formatFloat(value.elasticity)}</Elasticity>\n")
                    sb.append("$childPad<FrictionWeight>${formatFloat(value.frictionWeight)}</FrictionWeight>\n")
                    sb.append("$childPad<ElasticityWeight>${formatFloat(value.elasticityWeight)}</ElasticityWeight>\n")
                    if (value.hasAcousticAbsorption) {
                        sb.append("$childPad<AcousticAbsorption>${formatFloat(value.acousticAbsorption)}</AcousticAbsorption>\n")
                    }
                }
                sb.append("$pad</PhysicalProperties>\n")
            }
            is RobloxPropertyValue.FontVal -> {
                sb.append("$pad<Font name=\"$n\">\n")
                if (value.family.isEmpty()) {
                    sb.append("$childPad<Family><null></null></Family>\n")
                } else {
                    sb.append("$childPad<Family><url>${escapeXml(value.family)}</url></Family>\n")
                }
                sb.append("$childPad<Weight>${value.weight}</Weight>\n")
                sb.append("$childPad<Style>${escapeXml(value.style)}</Style>\n")
                if (!value.cachedFaceId.isNullOrEmpty()) {
                    sb.append("$childPad<CachedFaceId><url>${escapeXml(value.cachedFaceId)}</url></CachedFaceId>\n")
                }
                sb.append("$pad</Font>\n")
            }
            is RobloxPropertyValue.NumberSequenceVal -> {
                val joined = value.keypoints.joinToString(" ") {
                    "${formatFloat(it.time)} ${formatFloat(it.value)} ${formatFloat(it.envelope)}"
                }
                sb.append("$pad<NumberSequence name=\"$n\">$joined </NumberSequence>\n")
            }
            is RobloxPropertyValue.ColorSequenceVal -> {
                val joined = value.keypoints.joinToString(" ") {
                    "${formatFloat(it.time)} ${formatFloat(it.r)} ${formatFloat(it.g)} ${formatFloat(it.b)} ${formatFloat(it.envelope)}"
                }
                sb.append("$pad<ColorSequence name=\"$n\">$joined </ColorSequence>\n")
            }
            is RobloxPropertyValue.UniqueIdVal -> {
                val out = ByteArray(16)
                val xmlRandom = java.lang.Long.rotateLeft(value.random, 1)
                writeU64BE(out, 0, xmlRandom)
                writeU32BE(out, 8, value.time.toLong() and 0xFFFFFFFFL)
                writeU32BE(out, 12, value.index.toLong() and 0xFFFFFFFFL)
                val hex = out.joinToString("") { "%02x".format(it) }
                sb.append("$pad<UniqueId name=\"$n\">$hex</UniqueId>\n")
            }
            is RobloxPropertyValue.AssetContentMapVal -> {
                val json = value.entries.joinToString(",", "[", "]") { entry ->
                    val b64 = Base64.getEncoder().encodeToString(entry.data.bytes)
                    "{\"key\":\"${escapeJson(entry.key)}\",\"data\":\"$b64\"}"
                }
                sb.append("$pad<AssetContentMap name=\"$n\">${escapeXml(json)}</AssetContentMap>\n")
            }
            is RobloxPropertyValue.RawXmlVal -> {
                val attrStr = buildString {
                    append(" name=\"$n\"")
                    for ((k, v) in value.attributes) {
                        append(" ${escapeAttr(k)}=\"${escapeAttr(v)}\"")
                    }
                }
                sb.append("$pad<${value.tagName}$attrStr>${value.rawInnerXml}</${value.tagName}>\n")
            }
            is RobloxPropertyValue.RawBinaryVal -> {
                val b64 = Base64.getEncoder().encodeToString(value.rawBytes.bytes)
                sb.append("$pad<BinaryString name=\"$n\">$b64</BinaryString>\n")
            }
        }
    }

    private fun writeCFrameBody(sb: StringBuilder, cf: RobloxPropertyValue.CFrameVal, indent: Int) {
        val pad = "\t".repeat(indent)
        sb.append("$pad<X>${formatFloat(cf.x)}</X>\n")
        sb.append("$pad<Y>${formatFloat(cf.y)}</Y>\n")
        sb.append("$pad<Z>${formatFloat(cf.z)}</Z>\n")
        sb.append("$pad<R00>${formatFloat(cf.r00)}</R00>\n")
        sb.append("$pad<R01>${formatFloat(cf.r01)}</R01>\n")
        sb.append("$pad<R02>${formatFloat(cf.r02)}</R02>\n")
        sb.append("$pad<R10>${formatFloat(cf.r10)}</R10>\n")
        sb.append("$pad<R11>${formatFloat(cf.r11)}</R11>\n")
        sb.append("$pad<R12>${formatFloat(cf.r12)}</R12>\n")
        sb.append("$pad<R20>${formatFloat(cf.r20)}</R20>\n")
        sb.append("$pad<R21>${formatFloat(cf.r21)}</R21>\n")
        sb.append("$pad<R22>${formatFloat(cf.r22)}</R22>\n")
    }

    private fun Element.childElements(): List<Element> {
        val result = mutableListOf<Element>()
        val list = childNodes
        for (i in 0 until list.length) {
            val item = list.item(i)
            if (item.nodeType == Node.ELEMENT_NODE && item is Element) {
                result.add(item)
            }
        }
        return result
    }

    private fun Element.childText(tagName: String): String? =
        childElements().firstOrNull { it.tagName == tagName }?.textContent

    private fun serializeInnerNodes(el: Element): String {
        val children = el.childNodes
        if (children.length == 0) return ""
        val transformer = TransformerFactory.newInstance().newTransformer().apply {
            setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "yes")
        }
        val writer = StringWriter()
        for (i in 0 until children.length) {
            val child = children.item(i)
            when (child.nodeType) {
                Node.TEXT_NODE -> writer.write(escapeXml(child.nodeValue ?: ""))
                Node.CDATA_SECTION_NODE -> writer.write("<![CDATA[${child.nodeValue ?: ""}]]>")
                else -> transformer.transform(DOMSource(child), StreamResult(writer))
            }
        }
        return writer.toString()
    }

    private fun parseRobloxFloat(raw: String): Float {
        return when (val s = raw.trim()) {
            "INF", "+INF", "Infinity" -> Float.POSITIVE_INFINITY
            "-INF", "-Infinity" -> Float.NEGATIVE_INFINITY
            "NAN", "NaN" -> Float.NaN
            else -> s.toFloatOrNull() ?: 0f
        }
    }

    private fun parseRobloxDouble(raw: String): Double {
        return when (val s = raw.trim()) {
            "INF", "+INF", "Infinity" -> Double.POSITIVE_INFINITY
            "-INF", "-Infinity" -> Double.NEGATIVE_INFINITY
            "NAN", "NaN" -> Double.NaN
            else -> s.toDoubleOrNull() ?: 0.0
        }
    }

    private fun formatFloat(v: Float): String = when {
        v.isNaN() -> "NAN"
        v == Float.POSITIVE_INFINITY -> "INF"
        v == Float.NEGATIVE_INFINITY -> "-INF"
        v == -0.0f -> "0"
        v % 1f == 0f && kotlin.math.abs(v) < 1_000_000f -> v.toInt().toString()
        else -> v.toString()
    }

    private fun formatDouble(v: Double): String = when {
        v.isNaN() -> "NAN"
        v == Double.POSITIVE_INFINITY -> "INF"
        v == Double.NEGATIVE_INFINITY -> "-INF"
        v == -0.0 -> "0"
        v % 1.0 == 0.0 && kotlin.math.abs(v) < 1_000_000_000.0 -> v.toLong().toString()
        else -> v.toString()
    }

    private fun escapeXml(s: String): String = buildString(s.length) {
        for (ch in s) {
            when (ch) {
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '&' -> append("&amp;")
                else -> append(ch)
            }
        }
    }

    private fun escapeAttr(s: String): String = buildString(s.length) {
        for (ch in s) {
            when (ch) {
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '&' -> append("&amp;")
                '"' -> append("&quot;")
                else -> append(ch)
            }
        }
    }

    private fun escapeJson(s: String): String = buildString(s.length) {
        for (ch in s) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> append(ch)
            }
        }
    }

    private fun readU64BE(buf: ByteArray, offset: Int): Long {
        var r = 0L
        for (i in 0 until 8) {
            r = (r shl 8) or (buf[offset + i].toLong() and 0xFFL)
        }
        return r
    }

    private fun readU32BE(buf: ByteArray, offset: Int): Long {
        var r = 0L
        for (i in 0 until 4) {
            r = (r shl 8) or (buf[offset + i].toLong() and 0xFFL)
        }
        return r
    }

    private fun writeU64BE(buf: ByteArray, offset: Int, v: Long) {
        for (i in 0 until 8) {
            buf[offset + i] = ((v ushr ((7 - i) * 8)) and 0xFFL).toByte()
        }
    }

    private fun writeU32BE(buf: ByteArray, offset: Int, v: Long) {
        for (i in 0 until 4) {
            buf[offset + i] = ((v ushr ((3 - i) * 8)) and 0xFFL).toByte()
        }
    }
}
