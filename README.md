# Forkt Studio Mobile

Android-native starter project for a mobile Roblox place/model editor.

## Current starter capabilities

- Android Kotlin + Jetpack Compose application.
- Import `.rbxm`, `.rbxl`, `.rbxmx`, and `.rbxlx` through Android's Storage Access Framework.
- Export the imported document without changing its bytes (safe binary/XML round-trip).
- Detects common Roblox binary signatures and XML file types.
- Basic XML hierarchy inspection for readable `.rbxmx` / `.rbxlx` documents.
- GitHub Actions workflow builds a debug APK and uploads it as an artifact.

## Important compatibility boundary

This is a buildable foundation, not a complete Roblox Studio replacement. Binary `.rbxm` and `.rbxl` files are currently preserved as opaque documents. They are **not** structurally decoded or edited. XML hierarchy inspection is read-only in this starter. A production editor needs a tested Roblox binary parser/serializer, complete Instance/property support, asset handling, Luau tooling, and 3D rendering integration.

Do not rename a file to convert formats. Binary-to-XML conversion requires a real decoder and serializer.

## Build on GitHub

1. Create a repository named `ForktStudioMobile` (or any name).
2. Upload the contents of this project to the repository root.
3. Open **Actions** and enable GitHub Actions if prompted.
4. Run **Android Debug APK** using **Run workflow**, or push to `main`.
5. Download the `ForktStudioMobile-debug-apk` artifact from the completed workflow.
6. Extract the artifact and install the APK on an Android device. You may need to allow installation from your browser/file manager.

The workflow uses JDK 17 and Gradle 8.9. No Android Studio or local Android SDK is required for the GitHub build.

## Local build

With Android SDK installed:
```bash
gradle assembleDebug
```
The APK is generated at `app/build/outputs/apk/debug/app-debug.apk`.

## Project structure

```text
ForktStudioMobile/
├── .github/workflows/android.yml
├── app/
│   ├── build.gradle.kts
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── java/com/forkt/studio/
│       │   ├── MainActivity.kt
│       │   ├── data/RobloxDocument.kt
│       │   ├── data/RobloxFileEngine.kt
│       │   └── ui/StudioScreen.kt
│       └── res/values/strings.xml
├── engine-rust/README.md
├── build.gradle.kts
├── gradle.properties
└── settings.gradle.kts
```

## Roadmap

- [ ] Binary RBXM/RBXL decoder and encoder with fixture-based tests.
- [ ] Editable Instance tree and property inspector.
- [ ] 3D viewport with selection and transform gizmos.
- [ ] Luau editor with diagnostics and autocomplete.
- [ ] Undo/redo, clipboard, asset browser, autosave.
- [ ] XML writer and safe structural editing.
- [ ] Import/export compatibility test suite against Roblox-generated files.

## License

Choose a license before publishing the repository.
