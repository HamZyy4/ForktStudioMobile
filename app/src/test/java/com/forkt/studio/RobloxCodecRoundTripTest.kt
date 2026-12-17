package com.forkt.studio

import com.forkt.studio.data.RobloxFileEngine
import com.forkt.studio.data.codec.Lz4BlockCodec
import com.forkt.studio.data.codec.RobloxBinaryCodec
import com.forkt.studio.data.codec.RobloxXmlCodec
import com.forkt.studio.data.model.*
import org.junit.Assert.*
import org.junit.Test

class RobloxCodecRoundTripTest {

    @Test
    fun lz4_compressAndDecompress_roundTrip() {
        val sample = ("RobloxWorkspacePartFolderScriptLocalScriptModuleScript".repeat(12)).toByteArray()
        val compressed = Lz4BlockCodec.compress(sample)
        assertTrue(compressed.size < sample.size)
        val restored = Lz4BlockCodec.decompress(compressed, sample.size)
        assertArrayEquals(sample, restored)
    }

    @Test
    fun xml_roundTrip_preservesUnknownTagsScriptsAndHierarchy() {
        val rawXml = """
            <roblox version="4">
            	<External>null</External>
            	<Meta name="ExplicitAutoJoints">true</Meta>
            	<Item class="Workspace" referent="RBX_WS">
            		<Properties>
            			<string name="Name">Workspace</string>
            			<CustomUnknownTag name="FutureProp" flag="7"><Nested>42</Nested></CustomUnknownTag>
            		</Properties>
            		<Item class="Script" referent="RBX_SCR">
            			<Properties>
            				<string name="Name">BootScript</string>
            				<bool name="Disabled">false</bool>
            				<ProtectedString name="Source"><![CDATA[print("Hello ]]]]><![CDATA[> Forkt!")]]></ProtectedString>
            			</Properties>
            		</Item>
            	</Item>
            </roblox>
        """.trimIndent().toByteArray(Charsets.UTF_8)

        val decoded = RobloxXmlCodec.decode("Place.rbxlx", rawXml, RobloxFormat.RBXLX)
        assertEquals(1, decoded.rootInstances.size)
        val ws = decoded.rootInstances.first()
        assertEquals("Workspace", ws.name)
        assertTrue(ws.properties["FutureProp"] is RobloxPropertyValue.RawXmlVal)

        val script = ws.children.first()
        assertEquals("BootScript", script.name)
        assertEquals("print(\"Hello ]]> Forkt!\")", script.scriptSource)

        val encoded = RobloxXmlCodec.encode(decoded)
        val reDecoded = RobloxXmlCodec.decode("Place.rbxlx", encoded, RobloxFormat.RBXLX)
        val reWs = reDecoded.rootInstances.first()
        val rawProp = reWs.properties["FutureProp"] as RobloxPropertyValue.RawXmlVal
        assertEquals("CustomUnknownTag", rawProp.tagName)
        assertEquals("7", rawProp.attributes["flag"])
        assertEquals("<Nested>42</Nested>", rawProp.rawInnerXml)
        assertEquals("print(\"Hello ]]> Forkt!\")", reWs.children.first().scriptSource)
    }

    @Test
    fun binary_encodeAndDecode_preservesPlaceInstancesPropertiesAndScripts() {
        val baseplate = RobloxTemplates.createBaseplatePlace("TestPlace.rbxl")
        val binaryBytes = RobloxBinaryCodec.encode(baseplate)
        assertTrue(RobloxBinaryCodec.isBinaryRoblox(binaryBytes))

        val restored = RobloxFileEngine.openProject("TestPlace.rbxl", binaryBytes)
        assertEquals(RobloxFormat.RBXL, restored.format)
        baseplate.rootInstances.forEach { o -> assertEquals(o.children.size, restored.rootInstances.first { it.className == o.className }.children.size) }

        val origScripts = baseplate.collectScripts()
        val restoredScripts = restored.collectScripts()
        assertEquals(origScripts.size, restoredScripts.size)
        assertEquals(origScripts.first().scriptSource, restoredScripts.first().scriptSource)

        val origWorkspace = baseplate.rootInstances.first { it.className == "Workspace" }
        val restoredWorkspace = restored.rootInstances.first { it.className == "Workspace" }
        assertTrue(restoredWorkspace.isService)
        val origPart = origWorkspace.children.first { it.name == "ShowcaseCube" }
        val restoredPart = restoredWorkspace.children.first { it.name == "ShowcaseCube" }
        assertEquals(origPart.positionVec3, restoredPart.positionVec3)
        assertEquals(origPart.sizeVec3, restoredPart.sizeVec3)
        assertEquals(origPart.partColorRgb, restoredPart.partColorRgb)
    }

    @Test
    fun editInstanceAndScript_thenConvertXmlToBinary_lossless() {
        val starter = RobloxTemplates.createObbyStarterPlace()
        val ws = starter.rootInstances.first { it.className == "Workspace" }
        val addedPart = RobloxTemplates.createInstance("Part")
            .withProperty("Name", RobloxPropertyValue.StringVal("FinishPad"))
        val edited = starter.addChild(ws.uid, addedPart)

        val binaryBytes = RobloxFileEngine.encodeProject(edited, RobloxFormat.RBXL)
        val reopened = RobloxFileEngine.openProject("ObbyEdited.rbxl", binaryBytes)
        val reopenedWs = reopened.rootInstances.first { it.className == "Workspace" }
        assertNotNull(reopenedWs.children.firstOrNull { it.name == "FinishPad" })
    }
}
