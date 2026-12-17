# Forkt Studio Mobile

Full-featured Android Roblox Studio Mobile application built with Kotlin and Jetpack Compose.

- **Developer:** `@sukitovone`
- **Pengembang By:** `@forkt`

## Capabilities

- **Lossless Roblox Project Engine (`.rbxm`, `.rbxl`, `.rbxmx`, `.rbxlx`)**
  - Full Roblox XML v4 parser and encoder (`RobloxXmlCodec`) preserving `<Meta>`, `<External>`, `<SharedStrings>`, referents, CDATA script sources, and unknown property tags via `RawXmlVal`.
  - Full Roblox Binary v0 parser and encoder (`RobloxBinaryCodec`) supporting LZ4 & ZSTD chunk decompression, `META`, `SSTR`, `INST`, `PROP`, `PRNT` (depth-first post-order), `END`, interleaved primitives, Roblox rotated floats, CFrame orientation matrices, `OptionalCoordinateFrame`, `UniqueId`, `Font`, `Content`, and `AssetContentMap`.
  - Cross-format export between Binary (`.rbxl` / `.rbxm`) and XML (`.rbxlx` / `.rbxmx`), plus built-in starter templates (`Baseplate`, `Obby Starter`, `Empty Model`).
- **Interactive Explorer & Property Inspector**
  - Searchable Instance hierarchy, class-coded icons, add/duplicate/reparent/delete instances, Undo/Redo history.
  - Live property editing for `String`, `Bool`, `Int`, `Int64`, `Float`, `Double`, `Vector2`, `Vector3`, `CFrame`, `UDim2`, `Color3`, `Color3uint8`, `BrickColor`, `Enum`, and `Content`/`ContentId`.
- **Interactive 3D Viewport**
  - Real-time 3D projection of `Part` / `SpawnLocation` / `MeshPart` objects with orbit camera drag, zoom, wireframe toggle, tap-to-select, and XYZ position nudge controls.
- **Luau Script Editor**
  - Syntax-highlighted Luau editor using bundled **JetBrains Mono** font, line numbers, find & replace, mobile quick-symbol bar, `Disabled`/Enabled toggle, and remote execution via Roblox Cloud.
- **Roblox Account & Open Cloud Integration + Built-in API Docs**
  - **OAuth 2.0 (Authorization Code + PKCE)** via Chrome Custom Tabs (`forktstudio://oauth/callback`) and **Open Cloud API Key** authentication.
  - User profile & avatar headshot lookup, created Experiences listing, **Place Publishing (`apis.roblox.com/universes/v1`)**, **DataStores v2** browser/editor, **MessagingService** broadcast, and **Luau Execution v2**.
  - Built-in searchable **Roblox API & Open Cloud Docs** with 1-tap snippet insertion into the active script.
- **Modern UI & Typography**
  - Responsive phone & tablet layout (`NavigationBar` / `NavigationRail`) with **Plus Jakarta Sans** UI typography and **JetBrains Mono** code typography.

## Build & Test

```bash
gradle testDebugUnitTest assembleDebug
```

The debug APK is generated at `app/build/outputs/apk/debug/app-debug.apk`.
