package com.forkt.studio.data.roblox

data class RobloxDocEntry(
    val id: String,
    val title: String,
    val category: String, // "Open Cloud API", "Engine Services", "Luau Globals", "Classes & Events"
    val summary: String,
    val endpointOrSignature: String,
    val codeSnippet: String,
    val docsUrl: String
)

object RobloxApiDocsRepository {

    val categories = listOf("All", "Open Cloud API", "Engine Services", "Luau Globals", "Classes & Events")

    val entries: List<RobloxDocEntry> = listOf(
        RobloxDocEntry(
            id = "oauth2-pkce",
            title = "OAuth 2.0 (Authorization Code + PKCE)",
            category = "Open Cloud API",
            summary = "Autentikasi aman untuk aplikasi mobile/desktop tanpa menyimpan client secret. Menggunakan S256 code_challenge dan redirect_uri.",
            endpointOrSignature = "GET https://apis.roblox.com/oauth/v1/authorize\nPOST https://apis.roblox.com/oauth/v1/token\nGET https://apis.roblox.com/oauth/v1/userinfo",
            codeSnippet = """-- Scopes umum Roblox OAuth 2.0:
-- openid profile universe:write universe-places:write
-- universe-datastores.objects:read universe-datastores.objects:write
-- Redirect URI di Forkt Studio Mobile:
-- forktstudio://oauth/callback""",
            docsUrl = "https://create.roblox.com/docs/cloud/open-cloud/oauth2-overview"
        ),
        RobloxDocEntry(
            id = "place-publish",
            title = "Open Cloud Place Publishing API",
            category = "Open Cloud API",
            summary = "Upload dan publish file .rbxl atau .rbxlx langsung ke Place di dalam Universe menggunakan API Key atau OAuth Token.",
            endpointOrSignature = "POST https://apis.roblox.com/universes/v1/{universeId}/places/{placeId}/versions?versionType=Published",
            codeSnippet = """curl -X POST "https://apis.roblox.com/universes/v1/UNIVERSE_ID/places/PLACE_ID/versions?versionType=Published" \
  -H "x-api-key: YOUR_API_KEY" \
  -H "Content-Type: application/octet-stream" \
  --data-binary "@Game.rbxl" """,
            docsUrl = "https://create.roblox.com/docs/cloud/open-cloud/usage-place-publishing"
        ),
        RobloxDocEntry(
            id = "datastore-v2",
            title = "Open Cloud DataStores API v2",
            category = "Open Cloud API",
            summary = "Baca, tulis, dan daftar entri DataStore dari luar Roblox tanpa menjalankan server game.",
            endpointOrSignature = "GET /cloud/v2/universes/{universeId}/data-stores\nGET /cloud/v2/universes/{universeId}/data-stores/{id}/entries\nPATCH /cloud/v2/universes/{universeId}/data-stores/{id}/entries/{entryId}?allowMissing=true",
            codeSnippet = """-- Header: x-api-key: <API_KEY>
-- Body PATCH JSON:
-- { "value": { "Coins": 500, "Level": 12 } }""",
            docsUrl = "https://create.roblox.com/docs/cloud/open-cloud/data-store-api"
        ),
        RobloxDocEntry(
            id = "luau-execution",
            title = "Open Cloud Luau Execution API v2",
            category = "Open Cloud API",
            summary = "Jalankan script Luau secara headless di server Roblox Cloud (maks. 5 menit) dan ambil log print/error-nya.",
            endpointOrSignature = "POST https://apis.roblox.com/cloud/v2/universes/{universeId}/places/{placeId}/luau-execution-session-tasks",
            codeSnippet = """-- Script dikirim ke Roblox Cloud:
print("Halo dari Forkt Studio Mobile!")
local Workspace = game:GetService("Workspace")
return #Workspace:GetChildren()""",
            docsUrl = "https://create.roblox.com/docs/cloud/open-cloud/luau-execution"
        ),
        RobloxDocEntry(
            id = "messaging-service",
            title = "Open Cloud Messaging Service API",
            category = "Open Cloud API",
            summary = "Kirim broadcast pesan real-time ke semua server aktif pada sebuah Experience (Universe).",
            endpointOrSignature = "POST https://apis.roblox.com/cloud/v2/universes/{universeId}:publishMessage",
            codeSnippet = """-- Server Script listener di Roblox Studio:
local MessagingService = game:GetService("MessagingService")
MessagingService:SubscribeAsync("GlobalAlert", function(msg)
\tprint("Pesan Cloud:", msg.Data)
end)""",
            docsUrl = "https://create.roblox.com/docs/cloud/open-cloud/usage-messaging"
        ),
        RobloxDocEntry(
            id = "players-service",
            title = "Players Service",
            category = "Engine Services",
            summary = "Mengelola player yang bergabung, keluar, leaderstats, dan LocalPlayer di client.",
            endpointOrSignature = "game:GetService(\"Players\")",
            codeSnippet = """local Players = game:GetService("Players")

Players.PlayerAdded:Connect(function(player)
\tprint(player.Name, "bergabung!")
\tplayer.CharacterAdded:Connect(function(character)
\t\tlocal humanoid = character:WaitForChild("Humanoid")
\t\thumanoid.WalkSpeed = 20
\tend)
end)""",
            docsUrl = "https://create.roblox.com/docs/reference/engine/classes/Players"
        ),
        RobloxDocEntry(
            id = "datastore-service",
            title = "DataStoreService",
            category = "Engine Services",
            summary = "Menyimpan data player secara persisten antar sesi di server Roblox.",
            endpointOrSignature = "game:GetService(\"DataStoreService\"):GetDataStore(name)",
            codeSnippet = """local DataStoreService = game:GetService("DataStoreService")
local PlayerData = DataStoreService:GetDataStore("PlayerData_v1")

local function saveCoins(userId: number, coins: number)
\tlocal ok, err = pcall(function()
\t\tPlayerData:SetAsync("player_" .. userId, { Coins = coins })
\tend)
\tif not ok then
\t\twarn("Gagal simpan DataStore:", err)
\tend
end""",
            docsUrl = "https://create.roblox.com/docs/reference/engine/classes/DataStoreService"
        ),
        RobloxDocEntry(
            id = "tween-service",
            title = "TweenService",
            category = "Engine Services",
            summary = "Animasi halus properti Instance (Position, Size, Color, Transparency, UI) dengan easing style.",
            endpointOrSignature = "TweenService:Create(instance, tweenInfo, propertyTable):Play()",
            codeSnippet = """local TweenService = game:GetService("TweenService")
local part = script.Parent

local info = TweenInfo.new(1.5, Enum.EasingStyle.Quad, Enum.EasingDirection.Out, -1, true)
local tween = TweenService:Create(part, info, {
\tPosition = part.Position + Vector3.new(0, 5, 0),
\tColor = Color3.fromRGB(34, 211, 238),
})
tween:Play()""",
            docsUrl = "https://create.roblox.com/docs/reference/engine/classes/TweenService"
        ),
        RobloxDocEntry(
            id = "run-service",
            title = "RunService",
            category = "Engine Services",
            summary = "Loop frame-by-frame (Heartbeat, RenderStepped, Stepped) dan pengecekan IsServer() / IsClient().",
            endpointOrSignature = "game:GetService(\"RunService\").Heartbeat:Connect(fn)",
            codeSnippet = """local RunService = game:GetService("RunService")

RunService.Heartbeat:Connect(function(deltaTime: number)
\t-- Dijalankan setiap frame fisika
end)""",
            docsUrl = "https://create.roblox.com/docs/reference/engine/classes/RunService"
        ),
        RobloxDocEntry(
            id = "user-input-service",
            title = "UserInputService",
            category = "Engine Services",
            summary = "Menangkap input Keyboard, Touch (Mobile), Mouse, dan Gamepad di LocalScript.",
            endpointOrSignature = "game:GetService(\"UserInputService\").InputBegan:Connect(fn)",
            codeSnippet = """local UserInputService = game:GetService("UserInputService")

UserInputService.InputBegan:Connect(function(input, gameProcessed)
\tif gameProcessed then return end
\tif input.UserInputType == Enum.UserInputType.Touch or input.KeyCode == Enum.KeyCode.E then
\t\tprint("Interaksi dipicu!")
\tend
end)""",
            docsUrl = "https://create.roblox.com/docs/reference/engine/classes/UserInputService"
        ),
        RobloxDocEntry(
            id = "remote-event",
            title = "RemoteEvent (Client ↔ Server)",
            category = "Classes & Events",
            summary = "Komunikasi asinkron antara Client (LocalScript) dan Server (Script) melalui ReplicatedStorage.",
            endpointOrSignature = "RemoteEvent:FireServer(...)\nRemoteEvent.OnServerEvent:Connect(function(player, ...))",
            codeSnippet = """-- Di Server Script:
local ReplicatedStorage = game:GetService("ReplicatedStorage")
local remote = ReplicatedStorage:WaitForChild("PlayerActionEvent")

remote.OnServerEvent:Connect(function(player, actionName: string)
\tprint(player.Name, "mengirim aksi:", actionName)
end)""",
            docsUrl = "https://create.roblox.com/docs/reference/engine/classes/RemoteEvent"
        ),
        RobloxDocEntry(
            id = "task-library",
            title = "task Library (wait, spawn, defer, delay)",
            category = "Luau Globals",
            summary = "Scheduler modern Luau pengganti wait()/spawn() lama dengan akurasi frame penuh.",
            endpointOrSignature = "task.wait(seconds)\ntask.spawn(fn, ...)\ntask.delay(seconds, fn)",
            codeSnippet = """task.spawn(function()
\twhile true do
\t\tprint("Tick setiap 1 detik")
\t\ttask.wait(1)
\tend
end)""",
            docsUrl = "https://create.roblox.com/docs/reference/engine/libraries/task"
        ),
        RobloxDocEntry(
            id = "instance-new",
            title = "Instance.new & Vector3 / CFrame / Color3",
            category = "Luau Globals",
            summary = "Membuat objek 3D baru via script serta mengatur posisi, rotasi, ukuran, dan warna.",
            endpointOrSignature = "Instance.new(className, parent?)",
            codeSnippet = """local part = Instance.new("Part")
part.Name = "SpawnedBlock"
part.Size = Vector3.new(4, 2, 4)
part.CFrame = CFrame.new(0, 10, 0) * CFrame.Angles(0, math.rad(45), 0)
part.Color = Color3.fromRGB(59, 130, 246)
part.Anchored = true
part.Parent = workspace""",
            docsUrl = "https://create.roblox.com/docs/reference/engine/classes/Instance"
        )
    )
}
