package com.forkt.studio.ui.panels

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Nama enum Roblox (token) per properti, supaya tampil sebagai dropdown seperti di Studio. */
object EnumRegistry {
    private fun e(vararg p: Pair<String, Int>) = p.toList()

    private val material = e("Plastic" to 256, "SmoothPlastic" to 272, "Neon" to 288, "Wood" to 512, "WoodPlanks" to 528,
        "Marble" to 784, "Basalt" to 788, "Slate" to 800, "CrackedLava" to 804, "Concrete" to 816, "Limestone" to 820,
        "Granite" to 832, "Pavement" to 836, "Brick" to 848, "Pebble" to 864, "Cobblestone" to 880, "Rock" to 896,
        "Sandstone" to 912, "CorrodedMetal" to 1040, "DiamondPlate" to 1056, "Foil" to 1072, "Metal" to 1088, "Grass" to 1280,
        "LeafyGrass" to 1284, "Sand" to 1296, "Fabric" to 1312, "Snow" to 1328, "Mud" to 1344, "Ground" to 1360,
        "Asphalt" to 1376, "Salt" to 1392, "Ice" to 1536, "Glacier" to 1552, "Glass" to 1568, "ForceField" to 1584,
        "Air" to 1792, "Water" to 2048)
    private val font = e("Legacy" to 0, "Arial" to 1, "ArialBold" to 2, "SourceSans" to 3, "SourceSansBold" to 4,
        "SourceSansLight" to 5, "SourceSansItalic" to 6, "Bodoni" to 7, "Garamond" to 8, "Cartoon" to 9, "Code" to 10,
        "Highway" to 11, "SciFi" to 12, "Arcade" to 13, "Fantasy" to 14, "Antique" to 15, "SourceSansSemibold" to 16,
        "Gotham" to 17, "GothamMedium" to 18, "GothamBold" to 19, "GothamBlack" to 20, "AmaticSC" to 21, "Bangers" to 22,
        "Creepster" to 23, "DenkOne" to 24, "Fondamento" to 25, "FredokaOne" to 26, "GrenzeGotisch" to 27,
        "IndieFlower" to 28, "JosefinSans" to 29, "Jura" to 30, "Kalam" to 31, "LuckiestGuy" to 32, "Merriweather" to 33,
        "Michroma" to 34, "Nunito" to 35, "Oswald" to 36, "PatrickHand" to 37, "PermanentMarker" to 38, "Roboto" to 39,
        "RobotoCondensed" to 40, "RobotoMono" to 41, "Sarpanch" to 42, "SpecialElite" to 43, "TitilliumWeb" to 44, "Ubuntu" to 45)
    private val surface = e("Smooth" to 0, "Glue" to 1, "Weld" to 2, "Studs" to 3, "Inlet" to 4, "Universal" to 5,
        "Hinge" to 6, "Motor" to 7, "SteppingMotor" to 8, "Unjoinable" to 9, "SmoothNoOutlines" to 10)

    private val byProp: Map<String, List<Pair<String, Int>>> = mapOf(
        "Material" to material, "Font" to font,
        "TopSurface" to surface, "BottomSurface" to surface, "LeftSurface" to surface,
        "RightSurface" to surface, "FrontSurface" to surface, "BackSurface" to surface,
        "TextXAlignment" to e("Left" to 0, "Right" to 1, "Center" to 2),
        "TextYAlignment" to e("Top" to 0, "Center" to 1, "Bottom" to 2),
        "RunContext" to e("Legacy" to 0, "Server" to 1, "Client" to 2, "Plugin" to 3),
        "RigType" to e("R6" to 0, "R15" to 1),
        "SizeConstraint" to e("RelativeXY" to 0, "RelativeXX" to 1, "RelativeYY" to 2),
        "ScaleType" to e("Stretch" to 0, "Slice" to 1, "Tile" to 2, "Fit" to 3, "Crop" to 4),
        "SortOrder" to e("Name" to 0, "Custom" to 1, "LayoutOrder" to 2),
        "FillDirection" to e("Horizontal" to 0, "Vertical" to 1),
        "HorizontalAlignment" to e("Center" to 0, "Left" to 1, "Right" to 2),
        "VerticalAlignment" to e("Center" to 0, "Top" to 1, "Bottom" to 2),
        "RollOffMode" to e("Inverse" to 0, "Linear" to 1, "LinearSquare" to 2, "InverseTapered" to 3),
        "CollisionFidelity" to e("Default" to 0, "Hull" to 1, "Box" to 2, "PreciseConvexDecomposition" to 3),
        "Face" to e("Right" to 0, "Top" to 1, "Back" to 2, "Left" to 3, "Bottom" to 4, "Front" to 5)
    )

    fun options(className: String, prop: String): List<Pair<String, Int>>? = when {
        prop == "shape" || (prop == "Shape" && className.endsWith("Part")) -> e("Ball" to 0, "Block" to 1, "Cylinder" to 2)
        prop == "MeshType" -> e("Head" to 0, "Torso" to 1, "Wedge" to 2, "Sphere" to 3, "Cylinder" to 4, "FileMesh" to 5,
            "Brick" to 6, "Prism" to 7, "Pyramid" to 8, "ParallelRamp" to 9, "RightAngleRamp" to 10, "CornerWedge" to 11)
        else -> byProp[prop]
    }
}

@Composable
fun EnumDropdown(label: String, options: List<Pair<String, Int>>, current: Int, onPick: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val name = options.firstOrNull { it.second == current }?.first ?: "Token $current"
    Box(Modifier.fillMaxWidth()) {
        OutlinedButton(onClick = { open = true }, Modifier.fillMaxWidth()) { Text("$label: $name", fontSize = 13.sp) }
        DropdownMenu(open, onDismissRequest = { open = false }, Modifier.heightIn(max = 320.dp)) {
            options.forEach { (n, v) -> DropdownMenuItem(text = { Text(n) }, onClick = { onPick(v); open = false }) }
        }
    }
}
