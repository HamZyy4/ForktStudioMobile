package com.forkt.studio.data.model

data class RobloxClassSpec(
    val className: String,
    val category: String,
    val summary: String,
    val defaultProperties: () -> LinkedHashMap<String, RobloxPropertyValue>
)

object RobloxTemplates {
    val creatableClasses: List<RobloxClassSpec> get() = (baseClasses + extraClasses).distinctBy { it.className }

    private val extraClasses = listOf(
        plain("Decal", "Visual"),
        plain("Texture", "Visual"),
        plain("SurfaceAppearance", "Visual"),
        plain("ParticleEmitter", "Visual"),
        plain("Beam", "Visual"),
        plain("Trail", "Visual"),
        plain("Highlight", "Visual"),
        plain("PointLight", "Lighting"),
        plain("SpotLight", "Lighting"),
        plain("SurfaceLight", "Lighting"),
        plain("Sky", "Lighting"),
        plain("Atmosphere", "Lighting"),
        plain("Sound", "Audio"),
        plain("SoundGroup", "Audio"),
        plain("ScreenGui", "GUI"),
        plain("Frame", "GUI"),
        plain("TextLabel", "GUI"),
        plain("TextButton", "GUI"),
        plain("TextBox", "GUI"),
        plain("ImageLabel", "GUI"),
        plain("ImageButton", "GUI"),
        plain("ScrollingFrame", "GUI"),
        plain("UICorner", "GUI"),
        plain("UIListLayout", "GUI"),
        plain("UIStroke", "GUI"),
        plain("RemoteEvent", "Gameplay"),
        plain("RemoteFunction", "Gameplay"),
        plain("BindableEvent", "Gameplay"),
        plain("Attachment", "Gameplay"),
        plain("ProximityPrompt", "Gameplay"),
        plain("ClickDetector", "Gameplay"),
        plain("Tool", "Gameplay"),
        plain("StringValue", "Values"),
        plain("IntValue", "Values"),
        plain("NumberValue", "Values"),
        plain("BoolValue", "Values"),
        plain("ObjectValue", "Values"),
    )

    private fun plain(name: String, group: String) = RobloxClassSpec(name, group, name) {
        linkedMapOf<String, RobloxPropertyValue>("Name" to RobloxPropertyValue.StringVal(name)).apply { putAll(defaults(name)) }
    }

    private fun defaults(name: String): Map<String, RobloxPropertyValue> {
        return when {
            name in setOf("Frame", "TextLabel", "TextButton", "TextBox", "ImageLabel", "ImageButton", "ScrollingFrame") -> buildMap {
                put("Size", RobloxPropertyValue.UDim2Val(0f, 200, 0f, 50))
                put("Position", RobloxPropertyValue.UDim2Val(0f, 0, 0f, 0))
                put("AnchorPoint", RobloxPropertyValue.Vector2Val(0f, 0f))
                put("BackgroundColor3", RobloxPropertyValue.Color3Val(1f, 1f, 1f))
                put("BackgroundTransparency", RobloxPropertyValue.Float32Val(0f))
                put("Visible", RobloxPropertyValue.BoolVal(true))
                put("ZIndex", RobloxPropertyValue.Int32Val(1))
                if (name.startsWith("Text")) {
                    put("Text", RobloxPropertyValue.StringVal(name))
                    put("TextColor3", RobloxPropertyValue.Color3Val(0f, 0f, 0f))
                }
                if (name.startsWith("Image")) put("Image", RobloxPropertyValue.ContentIdVal(""))
            }
            name.endsWith("Light") -> mapOf("Brightness" to RobloxPropertyValue.Float32Val(1f), "Color" to RobloxPropertyValue.Color3Val(1f, 1f, 1f),
                "Range" to RobloxPropertyValue.Float32Val(8f), "Enabled" to RobloxPropertyValue.BoolVal(true), "Shadows" to RobloxPropertyValue.BoolVal(false))
            else -> emptyMap()
        }
    }

    private val baseClasses: List<RobloxClassSpec> = listOf(
        RobloxClassSpec("Part", "3D Objects", "Standard 3D brick block") {
            linkedMapOf(
                "Name" to RobloxPropertyValue.StringVal("Part"),
                "Anchored" to RobloxPropertyValue.BoolVal(true),
                "CanCollide" to RobloxPropertyValue.BoolVal(true),
                "CFrame" to RobloxPropertyValue.CFrameVal(0f, 3f, 0f),
                "size" to RobloxPropertyValue.Vector3Val(4f, 1f, 2f),
                "Color3uint8" to RobloxPropertyValue.Color3uint8Val.fromRgb(163, 162, 165),
                "Material" to RobloxPropertyValue.EnumVal(256),
                "Transparency" to RobloxPropertyValue.Float32Val(0f),
                "Reflectance" to RobloxPropertyValue.Float32Val(0f),
                "shape" to RobloxPropertyValue.EnumVal(1)
            )
        },
        RobloxClassSpec("SpawnLocation", "3D Objects", "Player spawn pad") {
            linkedMapOf(
                "Name" to RobloxPropertyValue.StringVal("SpawnLocation"),
                "Anchored" to RobloxPropertyValue.BoolVal(true),
                "CanCollide" to RobloxPropertyValue.BoolVal(true),
                "CFrame" to RobloxPropertyValue.CFrameVal(0f, 0.5f, 0f),
                "size" to RobloxPropertyValue.Vector3Val(6f, 1f, 6f),
                "Color3uint8" to RobloxPropertyValue.Color3uint8Val.fromRgb(75, 151, 75),
                "Duration" to RobloxPropertyValue.Int32Val(0),
                "Enabled" to RobloxPropertyValue.BoolVal(true)
            )
        },
        RobloxClassSpec("Model", "Containers", "Groups 3D objects together") {
            linkedMapOf(
                "Name" to RobloxPropertyValue.StringVal("Model")
            )
        },
        RobloxClassSpec("Folder", "Containers", "Organizes instances cleanly") {
            linkedMapOf(
                "Name" to RobloxPropertyValue.StringVal("Folder")
            )
        },
        RobloxClassSpec("Script", "Scripting", "Server-side Luau script") {
            linkedMapOf(
                "Name" to RobloxPropertyValue.StringVal("Script"),
                "Disabled" to RobloxPropertyValue.BoolVal(false),
                "RunContext" to RobloxPropertyValue.EnumVal(0),
                "Source" to RobloxPropertyValue.ProtectedStringVal(
                    "-- Server Script\nlocal Players = game:GetService(\"Players\")\n\nPlayers.PlayerAdded:Connect(function(player)\n\tprint(\"Welcome to Forkt Studio:\", player.Name)\nend)\n"
                )
            )
        },
        RobloxClassSpec("LocalScript", "Scripting", "Client-side Luau script") {
            linkedMapOf(
                "Name" to RobloxPropertyValue.StringVal("LocalScript"),
                "Disabled" to RobloxPropertyValue.BoolVal(false),
                "Source" to RobloxPropertyValue.ProtectedStringVal(
                    "-- Client LocalScript\nlocal Players = game:GetService(\"Players\")\nlocal localPlayer = Players.LocalPlayer\n\nprint(\"Client initialized for:\", localPlayer and localPlayer.Name or \"Studio\")\n"
                )
            )
        },
        RobloxClassSpec("ModuleScript", "Scripting", "Reusable Luau module table") {
            linkedMapOf(
                "Name" to RobloxPropertyValue.StringVal("ModuleScript"),
                "Source" to RobloxPropertyValue.ProtectedStringVal(
                    "local Module = {}\n\nfunction Module.Greet(name: string): string\n\treturn \"Hello, \" .. name\nend\n\nreturn Module\n"
                )
            )
        },
        RobloxClassSpec("RemoteEvent", "Networking", "Client-Server one-way event") {
            linkedMapOf("Name" to RobloxPropertyValue.StringVal("RemoteEvent"))
        },
        RobloxClassSpec("RemoteFunction", "Networking", "Client-Server request/response") {
            linkedMapOf("Name" to RobloxPropertyValue.StringVal("RemoteFunction"))
        },
        RobloxClassSpec("BindableEvent", "Networking", "Same-side event signal") {
            linkedMapOf("Name" to RobloxPropertyValue.StringVal("BindableEvent"))
        },
        RobloxClassSpec("ScreenGui", "UI", "2D UI overlay container") {
            linkedMapOf(
                "Name" to RobloxPropertyValue.StringVal("ScreenGui"),
                "Enabled" to RobloxPropertyValue.BoolVal(true),
                "ResetOnSpawn" to RobloxPropertyValue.BoolVal(true),
                "ZIndexBehavior" to RobloxPropertyValue.EnumVal(1)
            )
        },
        RobloxClassSpec("Frame", "UI", "2D rectangular UI panel") {
            linkedMapOf(
                "Name" to RobloxPropertyValue.StringVal("Frame"),
                "Visible" to RobloxPropertyValue.BoolVal(true),
                "Position" to RobloxPropertyValue.UDim2Val(0.5f, -100, 0.5f, -60),
                "Size" to RobloxPropertyValue.UDim2Val(0f, 200, 0f, 120),
                "BackgroundColor3" to RobloxPropertyValue.Color3Val(0.11f, 0.14f, 0.2f),
                "BackgroundTransparency" to RobloxPropertyValue.Float32Val(0f)
            )
        },
        RobloxClassSpec("TextLabel", "UI", "2D non-interactive text element") {
            linkedMapOf(
                "Name" to RobloxPropertyValue.StringVal("TextLabel"),
                "Visible" to RobloxPropertyValue.BoolVal(true),
                "Text" to RobloxPropertyValue.StringVal("Forkt Studio UI"),
                "TextScaled" to RobloxPropertyValue.BoolVal(true),
                "Size" to RobloxPropertyValue.UDim2Val(1f, 0, 0f, 44),
                "BackgroundTransparency" to RobloxPropertyValue.Float32Val(1f),
                "TextColor3" to RobloxPropertyValue.Color3Val(1f, 1f, 1f)
            )
        },
        RobloxClassSpec("TextButton", "UI", "2D clickable button") {
            linkedMapOf(
                "Name" to RobloxPropertyValue.StringVal("TextButton"),
                "Visible" to RobloxPropertyValue.BoolVal(true),
                "Text" to RobloxPropertyValue.StringVal("Play"),
                "Size" to RobloxPropertyValue.UDim2Val(0f, 160, 0f, 44),
                "BackgroundColor3" to RobloxPropertyValue.Color3Val(0.23f, 0.51f, 0.96f),
                "TextColor3" to RobloxPropertyValue.Color3Val(1f, 1f, 1f)
            )
        },
        RobloxClassSpec("PointLight", "Lighting", "Omnidirectional point light") {
            linkedMapOf(
                "Name" to RobloxPropertyValue.StringVal("PointLight"),
                "Enabled" to RobloxPropertyValue.BoolVal(true),
                "Brightness" to RobloxPropertyValue.Float32Val(1.5f),
                "Range" to RobloxPropertyValue.Float32Val(16f),
                "Color" to RobloxPropertyValue.Color3Val(1f, 0.95f, 0.85f)
            )
        },
        RobloxClassSpec("Sound", "Audio", "Audio playback instance") {
            linkedMapOf(
                "Name" to RobloxPropertyValue.StringVal("Sound"),
                "SoundId" to RobloxPropertyValue.ContentIdVal("rbxassetid://0"),
                "Volume" to RobloxPropertyValue.Float32Val(0.5f),
                "Looped" to RobloxPropertyValue.BoolVal(false)
            )
        },
        RobloxClassSpec("Configuration", "Values", "Container for config values") {
            linkedMapOf("Name" to RobloxPropertyValue.StringVal("Configuration"))
        },
        RobloxClassSpec("StringValue", "Values", "Stores a string value") {
            linkedMapOf(
                "Name" to RobloxPropertyValue.StringVal("StringValue"),
                "Value" to RobloxPropertyValue.StringVal("")
            )
        },
        RobloxClassSpec("IntValue", "Values", "Stores a 64-bit integer") {
            linkedMapOf(
                "Name" to RobloxPropertyValue.StringVal("IntValue"),
                "Value" to RobloxPropertyValue.Int64Val(0L)
            )
        },
        RobloxClassSpec("NumberValue", "Values", "Stores a double number") {
            linkedMapOf(
                "Name" to RobloxPropertyValue.StringVal("NumberValue"),
                "Value" to RobloxPropertyValue.Float64Val(0.0)
            )
        },
        RobloxClassSpec("BoolValue", "Values", "Stores a boolean flag") {
            linkedMapOf(
                "Name" to RobloxPropertyValue.StringVal("BoolValue"),
                "Value" to RobloxPropertyValue.BoolVal(false)
            )
        }
    )

    fun createInstance(className: String): RobloxInstance {
        val spec = creatableClasses.firstOrNull { it.className == className }
        val props = spec?.defaultProperties?.invoke() ?: linkedMapOf(
            "Name" to RobloxPropertyValue.StringVal(className)
        )
        return RobloxInstance(
            className = className,
            isService = false,
            properties = props
        )
    }

    fun createBaseplatePlace(name: String = "Baseplate.rbxlx"): RobloxProject {
        val baseplate = RobloxInstance(
            className = "Part",
            properties = linkedMapOf(
                "Name" to RobloxPropertyValue.StringVal("Baseplate"),
                "Anchored" to RobloxPropertyValue.BoolVal(true),
                "CanCollide" to RobloxPropertyValue.BoolVal(true),
                "Locked" to RobloxPropertyValue.BoolVal(true),
                "CFrame" to RobloxPropertyValue.CFrameVal(0f, -8f, 0f),
                "size" to RobloxPropertyValue.Vector3Val(128f, 16f, 128f),
                "Color3uint8" to RobloxPropertyValue.Color3uint8Val.fromRgb(52, 62, 74),
                "Material" to RobloxPropertyValue.EnumVal(256),
                "Transparency" to RobloxPropertyValue.Float32Val(0f)
            )
        )
        val spawn = createInstance("SpawnLocation").copy(
            properties = linkedMapOf(
                "Name" to RobloxPropertyValue.StringVal("SpawnLocation"),
                "Anchored" to RobloxPropertyValue.BoolVal(true),
                "CanCollide" to RobloxPropertyValue.BoolVal(true),
                "CFrame" to RobloxPropertyValue.CFrameVal(0f, 0.5f, 0f),
                "size" to RobloxPropertyValue.Vector3Val(6f, 1f, 6f),
                "Color3uint8" to RobloxPropertyValue.Color3uint8Val.fromRgb(59, 130, 246),
                "Duration" to RobloxPropertyValue.Int32Val(0)
            )
        )
        val showcaseBlock = RobloxInstance(
            className = "Part",
            properties = linkedMapOf(
                "Name" to RobloxPropertyValue.StringVal("ShowcaseCube"),
                "Anchored" to RobloxPropertyValue.BoolVal(true),
                "CanCollide" to RobloxPropertyValue.BoolVal(true),
                "CFrame" to RobloxPropertyValue.CFrameVal(10f, 3f, -8f),
                "size" to RobloxPropertyValue.Vector3Val(4f, 4f, 4f),
                "Color3uint8" to RobloxPropertyValue.Color3uint8Val.fromRgb(34, 211, 238),
                "Transparency" to RobloxPropertyValue.Float32Val(0f)
            )
        )
        val workspace = RobloxInstance(
            className = "Workspace",
            isService = true,
            properties = linkedMapOf(
                "Name" to RobloxPropertyValue.StringVal("Workspace"),
                "Gravity" to RobloxPropertyValue.Float32Val(196.2f)
            ),
            children = listOf(baseplate, spawn, showcaseBlock)
        )
        val players = RobloxInstance(
            className = "Players",
            isService = true,
            properties = linkedMapOf(
                "Name" to RobloxPropertyValue.StringVal("Players"),
                "CharacterAutoLoads" to RobloxPropertyValue.BoolVal(true)
            )
        )
        val lighting = RobloxInstance(
            className = "Lighting",
            isService = true,
            properties = linkedMapOf(
                "Name" to RobloxPropertyValue.StringVal("Lighting"),
                "Brightness" to RobloxPropertyValue.Float32Val(2f),
                "ClockTime" to RobloxPropertyValue.Float32Val(14.5f),
                "Ambient" to RobloxPropertyValue.Color3Val(0.28f, 0.31f, 0.38f)
            )
        )
        val replicatedStorage = RobloxInstance(
            className = "ReplicatedStorage",
            isService = true,
            properties = linkedMapOf("Name" to RobloxPropertyValue.StringVal("ReplicatedStorage")),
            children = listOf(
                createInstance("RemoteEvent").withProperty("Name", RobloxPropertyValue.StringVal("PlayerActionEvent")),
                createInstance("ModuleScript").withProperty("Name", RobloxPropertyValue.StringVal("SharedConfig")).withProperty(
                    "Source",
                    RobloxPropertyValue.ProtectedStringVal(
                        "local SharedConfig = {\n\tGameName = \"Forkt Studio Experience\",\n\tVersion = \"1.0.0\",\n\tMaxPlayers = 24,\n}\n\nreturn SharedConfig\n"
                    )
                )
            )
        )
        val serverScriptService = RobloxInstance(
            className = "ServerScriptService",
            isService = true,
            properties = linkedMapOf("Name" to RobloxPropertyValue.StringVal("ServerScriptService")),
            children = listOf(
                createInstance("Script").withProperty("Name", RobloxPropertyValue.StringVal("GameManager")).withProperty(
                    "Source",
                    RobloxPropertyValue.ProtectedStringVal(
                        "-- Created in Forkt Studio Mobile\nlocal Players = game:GetService(\"Players\")\nlocal ReplicatedStorage = game:GetService(\"ReplicatedStorage\")\n\nlocal Config = require(ReplicatedStorage:WaitForChild(\"SharedConfig\"))\nprint(\"Booting\", Config.GameName, Config.Version)\n\nPlayers.PlayerAdded:Connect(function(player)\n\tlocal leaderstats = Instance.new(\"Folder\")\n\tleaderstats.Name = \"leaderstats\"\n\tleaderstats.Parent = player\n\n\tlocal coins = Instance.new(\"IntValue\")\n\tcoins.Name = \"Coins\"\n\tcoins.Value = 100\n\tcoins.Parent = leaderstats\nend)\n"
                    )
                )
            )
        )
        val starterGui = RobloxInstance(
            className = "StarterGui",
            isService = true,
            properties = linkedMapOf("Name" to RobloxPropertyValue.StringVal("StarterGui")),
            children = listOf(
                createInstance("ScreenGui").withProperty("Name", RobloxPropertyValue.StringVal("MainHUD")).copy(
                    children = listOf(
                        createInstance("TextLabel").withProperty("Name", RobloxPropertyValue.StringVal("TitleBanner"))
                            .withProperty("Text", RobloxPropertyValue.StringVal("Forkt Studio Mobile")),
                        createInstance("LocalScript").withProperty("Name", RobloxPropertyValue.StringVal("HUDController"))
                    )
                )
            )
        )
        return RobloxProject(
            displayName = name,
            format = if (name.endsWith(".rbxl")) RobloxFormat.RBXL else RobloxFormat.RBXLX,
            meta = linkedMapOf("ExplicitAutoJoints" to "true"),
            rootInstances = listOf(
                workspace,
                players,
                lighting,
                replicatedStorage,
                serverScriptService,
                starterGui
            )
        )
    }

    fun createObbyStarterPlace(): RobloxProject {
        val base = createBaseplatePlace("ObbyStarter.rbxlx")
        val stages = (1..5).map { idx ->
            RobloxInstance(
                className = "Part",
                properties = linkedMapOf(
                    "Name" to RobloxPropertyValue.StringVal("Stage$idx"),
                    "Anchored" to RobloxPropertyValue.BoolVal(true),
                    "CanCollide" to RobloxPropertyValue.BoolVal(true),
                    "CFrame" to RobloxPropertyValue.CFrameVal(idx * 10f, (idx * 2f) + 2f, 0f),
                    "size" to RobloxPropertyValue.Vector3Val(6f, 1.5f, 6f),
                    "Color3uint8" to RobloxPropertyValue.Color3uint8Val.fromRgb(
                        (40 + idx * 35).coerceAtMost(255),
                        (200 - idx * 20).coerceAtLeast(60),
                        240
                    )
                )
            )
        }
        val obbyFolder = RobloxInstance(
            className = "Folder",
            properties = linkedMapOf("Name" to RobloxPropertyValue.StringVal("ObbyStages")),
            children = stages
        )
        val workspace = base.rootInstances.first()
        val updatedWorkspace = workspace.copy(children = workspace.children + obbyFolder)
        return base.copy(
            displayName = "ObbyStarter.rbxlx",
            rootInstances = listOf(updatedWorkspace) + base.rootInstances.drop(1)
        )
    }

    fun createEmptyModel(): RobloxProject {
        val model = RobloxInstance(
            className = "Model",
            properties = linkedMapOf("Name" to RobloxPropertyValue.StringVal("ForktModel")),
            children = listOf(createInstance("Part"), createInstance("Script"))
        )
        return RobloxProject(
            displayName = "ForktModel.rbxmx",
            format = RobloxFormat.RBXMX,
            meta = linkedMapOf("ExplicitAutoJoints" to "true"),
            rootInstances = listOf(model)
        )
    }
}
