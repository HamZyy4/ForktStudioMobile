package com.forkt.studio.ui.panels

import com.forkt.studio.data.model.RobloxPropertyValue as V

/** Skema properti umum per class, mengikuti pengelompokan Properties di Roblox Studio. */
object PropertySchema {
    private val basePart = listOf(
        "Anchored" to V.BoolVal(false), "CanCollide" to V.BoolVal(true), "CanTouch" to V.BoolVal(true),
        "CanQuery" to V.BoolVal(true), "CastShadow" to V.BoolVal(true), "Massless" to V.BoolVal(false),
        "Locked" to V.BoolVal(false), "Material" to V.EnumVal(256), "TopSurface" to V.EnumVal(0), "BottomSurface" to V.EnumVal(0), "Transparency" to V.Float32Val(0f), "Reflectance" to V.Float32Val(0f)
    )
    private val gui = listOf(
        "Visible" to V.BoolVal(true), "ZIndex" to V.Int32Val(1), "LayoutOrder" to V.Int32Val(0), "Rotation" to V.Float32Val(0f),
        "ClipsDescendants" to V.BoolVal(false), "BorderSizePixel" to V.Int32Val(0), "BackgroundTransparency" to V.Float32Val(0f),
        "Size" to V.UDim2Val(0f, 100, 0f, 100), "Position" to V.UDim2Val(0f, 0, 0f, 0), "AnchorPoint" to V.Vector2Val(0f, 0f),
        "BackgroundColor3" to V.Color3Val(1f, 1f, 1f)
    )
    private val text = listOf(
        "Text" to V.StringVal(""), "TextSize" to V.Int32Val(14), "TextWrapped" to V.BoolVal(false),
        "TextScaled" to V.BoolVal(false), "Font" to V.EnumVal(3), "TextXAlignment" to V.EnumVal(2), "TextYAlignment" to V.EnumVal(1), "TextTransparency" to V.Float32Val(0f), "TextColor3" to V.Color3Val(0f, 0f, 0f)
    )
    private val byClass: Map<String, List<Pair<String, V>>> = buildMap {
        for (c in listOf("Part", "MeshPart", "WedgePart", "SpawnLocation", "Seat", "VehicleSeat", "TrussPart")) put(c, basePart)
        for (c in listOf("Frame", "ScrollingFrame", "ImageLabel", "ImageButton")) put(c, gui)
        for (c in listOf("TextLabel", "TextButton", "TextBox")) put(c, gui + text)
        put("Humanoid", listOf("Health" to V.Float32Val(100f), "MaxHealth" to V.Float32Val(100f), "WalkSpeed" to V.Float32Val(16f),
            "JumpPower" to V.Float32Val(50f), "JumpHeight" to V.Float32Val(7.2f), "HipHeight" to V.Float32Val(2f),
            "AutoRotate" to V.BoolVal(true), "RigType" to V.EnumVal(1), "DisplayName" to V.StringVal("")))
        put("Sound", listOf("Volume" to V.Float32Val(0.5f), "Looped" to V.BoolVal(false), "Playing" to V.BoolVal(false),
            "PlaybackSpeed" to V.Float32Val(1f), "RollOffMode" to V.EnumVal(0), "SoundId" to V.ContentIdVal("")))
        for (c in listOf("Script", "LocalScript")) put(c, listOf("Disabled" to V.BoolVal(false), "RunContext" to V.EnumVal(0)))
        for (c in listOf("PointLight", "SpotLight", "SurfaceLight")) put(c, listOf("Brightness" to V.Float32Val(1f),
            "Range" to V.Float32Val(8f), "Enabled" to V.BoolVal(true), "Shadows" to V.BoolVal(false), "Color" to V.Color3Val(1f, 1f, 1f)))
        put("Decal", listOf("Texture" to V.ContentIdVal(""), "Transparency" to V.Float32Val(0f), "ZIndex" to V.Int32Val(1), "Color3" to V.Color3Val(1f, 1f, 1f)))
        put("ParticleEmitter", listOf("Rate" to V.Float32Val(20f), "Enabled" to V.BoolVal(true), "Speed" to V.Float32Val(5f), "Texture" to V.ContentIdVal("")))
        put("StringValue", listOf("Value" to V.StringVal("")))
        put("IntValue", listOf("Value" to V.Int32Val(0)))
        put("NumberValue", listOf("Value" to V.Float32Val(0f)))
        put("BoolValue", listOf("Value" to V.BoolVal(false)))
        put("ProximityPrompt", listOf("ActionText" to V.StringVal(""), "ObjectText" to V.StringVal(""), "HoldDuration" to V.Float32Val(0f),
            "MaxActivationDistance" to V.Float32Val(10f), "Enabled" to V.BoolVal(true)))
    }

    fun missing(className: String, existing: Set<String>) = (byClass[className] ?: emptyList()).filter { it.first !in existing }

    val order = listOf("Data", "Transform", "Appearance", "Behavior", "Other")
    fun category(name: String) = when (name) {
        "Name", "ClassName", "Value", "Text", "Source", "SoundId", "MeshId", "Texture", "Image", "DisplayName", "ActionText", "ObjectText" -> "Data"
        "CFrame", "Position", "Size", "Rotation", "AnchorPoint", "Orientation", "LayoutOrder", "ZIndex" -> "Transform"
        "Color", "Color3", "BackgroundColor3", "TextColor3", "Transparency", "BackgroundTransparency", "TextTransparency",
        "Reflectance", "Material", "Font", "TextSize", "Brightness", "BorderSizePixel", "CastShadow" -> "Appearance"
        "TextXAlignment", "TextYAlignment", "TopSurface", "BottomSurface", "RunContext", "RigType", "Anchored", "CanCollide", "CanTouch", "CanQuery", "Massless", "Locked", "Disabled", "Enabled", "Visible", "Active",
        "Looped", "Playing", "Volume", "Health", "MaxHealth", "WalkSpeed", "JumpPower", "Rate", "Speed" -> "Behavior"
        else -> "Other"
    }
}
