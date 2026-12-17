# Guns Workshop Origins 26.4 port

HerraStudio · Started 2026-12-14 · Source preview 1 · 2026-12-17 · Unofficial, under development

This branch is based on [Sgr792/gwo-core at fd241e1](https://github.com/Sgr792/gwo-core/commit/fd241e1da2753e62f22c4e3033844667d7493fda). The original authors retain their credits. See [LICENSE](LICENSE) and [ASSET-NOTICE.md](ASSET-NOTICE.md). The source changes below are by HerraStudio. No release JAR is available from this checkpoint.

## P0 · Reference build

The unchanged source built on Java 21 with Minecraft 1.21.1 and NeoForge 21.1.233 using the wrapper and `clean test build`. Gradle reported `test NO-SOURCE`. The locally built 1.1.2 reference had SHA-256 `edd430add21af810276c6a6b2e7debd16ce2c478487b954373755eca40d47c28`. It is separate from any published binary.

## P1 · Toolchain and metadata

- Reference [26.4 ModDevGradle MDK](https://github.com/NeoForgeMDKs/MDK-26.4-ModDevGradle/tree/0efa79c793599059dbbfc1cd4a77501337296a1e). The wrapper uses Gradle 9.2.1. The port uses JDK 25, ModDevGradle 2.0.150 and [NeoForge 26.4.0.31-beta](https://maven.neoforged.net/releases/net/neoforged/neoforge/26.4.0.31-beta/). This is a beta loader. No stable loader has been qualified.
- `gradle.properties`, `build.gradle`, `neoforge.mods.toml` and the Mixin config pin 26.4 and use the named game API without the old Parchment overlay. The unofficial artifact version is `1.1.2-mc26.4`. The mod ID, display name and Java namespace stay unchanged.
- The build keeps LuaJ 3.0.1 and jMonkeyEngine core/plugins 3.9.0-stable and their relocation rules. Minecraft artifact creation, NeoForge patching and resource processing run successfully. Shadow uses ASM 9.10.1 for Java 25 class files. The shaded JAR was discovered in both client and dedicated server test instances.

## P2 · Source changes

- Registration, events, payloads, data components, block entities and content reload use the new registry, identifier and serialization APIs. Workbench persistence uses ValueInput and ValueOutput. The server explosion hook follows the server implementation. The client input migration uses the new input events and camera state.
- Custom item rendering now starts in `GwoItemModel` and the item definitions in `assets/gwo/items`. This replaces the old ItemRenderer Mixin hook. `AmmoIconModels` emits item definitions for external pack thresholds. The configuration, Lua and glTF content remain upstream inputs.
- `GwoGeometryBatch` captures vertex streams for later submission, including overlays, light and normals. Text in model space is submitted to the node collector. HUD colors and transforms travel with the GUI commands. `GwoImageTexture` retains ownership of generated textures registered with Minecraft.
- The original gun, magazine, firing and reload systems remain in GWO. NeoForge now receives updated commands, mouse input, model registration and render events. Sleeves inherit the player model’s arm transforms.
- In the M4A1 test pack, holding ADS changed FOV without raising the weapon. Its custom pose graph omitted the aim transition. Routing the channel alone let the gun rise briefly and fade back to idle. The parser now supplies that route for a specific legacy continuous ADS schema with marker alignment disabled, paired idle and hold states, and no existing transition binding. It holds the raised endpoint until release. Explicit bindings and disabled layers take precedence. This changes the in-memory animation settings only.

## P3 · Graphics

The targets are the two built-in [Minecraft 26.4](https://www.minecraft.net/en-us/article/minecraft-java-edition-26-4) RenderPearl backends. The checks below use a GeForce RTX 5060 on Windows 11 with NVIDIA driver 621.24. Third-party Vulkan renderers are outside these results.

- The item model and geometry batch submit GWO meshes through the game renderer. BonePipeline, BoneDraw, BoneMeshUpload and BoneUniforms handle geometry, palette uploads, skinning and material variants. The first-person renderer uses the hand depth view.
- EffectPass and the new shader variants specify GPU state explicitly. The original shader sources remain available. The scope path uses separate coverage channels for overlapping optical masks. Render targets, HUD previews, thermal masks and post-processing use the new rendering interfaces. Coverage tests alone do not qualify a real optic or shader pack.

## P4 · Reproduction

Use JDK 25. Run the client and server separately in isolated instances. GPU tasks require a graphical session and compatible drivers. The Gradle tasks below run without an external pack. In-game weapon tests require a compatible pack on both sides.

```powershell
.\gradlew.bat --console=plain --max-workers=3 --no-parallel clean test build shaderChecks vulkanChecks openGLChecks
.\gradlew.bat runClient
.\gradlew.bat runServer
```

### Preview verification

Shaded artifact `gwo-1.1.2-mc26.4.jar`

| Artifact | SHA-256 |
| --- | --- |
| Current preview, `gwo-1.1.2-mc26.4.jar` | `1b2a04f4fa79d7ac69d11857630113ee2cb92ab35135be8e18f2ff64e01ac044` |
| Earlier preview, fresh clone of [88a5f78](https://github.com/HerraStudio/gwo-core/commit/88a5f7824bef97db59805effdebce24d4544991b) and local rebuild with LF | `a3a07ae0422d9f8c90acaa4f694aa33f78806fbd59ba1bee2ff57b026125f108` |
| Earlier preview, local gameplay test build before LF normalization | `e534b888b97f93fed9ce29535dccff01433d0a98d037894dbd0f2b0937217a1b` |

The current preview keeps the Minecraft version in the filename and mod metadata. Compared with the LF-normalized earlier preview, only `META-INF/neoforge.mods.toml` changed inside the JAR. The clean build passed 56 assertions and 46 shader stage checks. Gameplay was tested on the earlier preview.

The clean clone built with `--offline --no-build-cache clean test build` using cached dependencies. All 56 assertions passed. The only differences between the JAR entries were CRLF versus LF in 12 item JSON files. Every class file matched byte for byte. Gameplay observations below refer to the original local test build.

| Check | Observed result |
| --- | --- |
| Gradle | Clean build succeeded with a populated offline cache. Upstream test task reported NO-SOURCE. The check task runs portChecks and shaderChecks. |
| Java | 56 assertions passed, including ADS routing, explicit overrides, item definitions, geometry, skinning and input transitions. |
| Shader stages | 46 stage compilations passed. |
| Vulkan 1.4.357 and OpenGL 4.6 | Each built 93 pipelines and passed four rigid, weighted and alpha readbacks plus a 64-pixel overlap check. |
| Single-player | Loaded the shaded JAR under the NeoForge development launcher with an external GLB M4A1 pack. Both backends showed iron sights raised while held and lowered on release. Client and integrated server ammunition went from 8 to 4 to 30. Reserve went from 64 to 38. Both clients saved and exited. See OpenGL issue below. |
| Dedicated server | The shaded JAR started, reloaded two content definitions, saved and stopped. Class logs contained common data types in client.runtime but no GWO rendering classes, Minecraft renderer classes or RenderPearl backend classes. |

The local gameplay fixture used a separate test mod to set up inventory, drive key bindings and capture screenshots. Neither the fixture nor the content pack ships here. The gameplay checks used the development launcher with the mod loaded from the mods directory. A production launcher install remains unverified.

### Known limitations and next checks

1. The preview M4A1 pack lacks authored third-person arm offsets. The weapon is largely occluded. A separate pose control made it visible with incorrect orientation. Confirm third-person alignment against a complete reference pack.
2. OpenGL emitted eight high-severity GL_INVALID_OPERATION diagnostics around reload and shutdown in the latest run. The client exited normally. Attribution and correction are pending.
3. A previous two-client run recorded four dedicated-server shots and consistent final magazine counts. The observer sampled only three distinct effect IDs. Repeat with per-event logging on this preview before claiming synchronization.
4. Verify magnified optics, thermal scopes, transparent materials, attachment changes, Iris rendering, Lua-driven content and external API users. Iron-sight ADS only establishes the tested weapon's aiming pose.
5. The test installation lacks some sounds and the armor plate texture. The protected default pack failed validation with the public source runtime. No protected media or alternate decoder is included. Use a compatible pack with appropriate permissions.
