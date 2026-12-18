# Guns Workshop Origins 26.4 port

HerraStudio · Started 2026-12-14 · Source preview 2 · 2026-12-18 · Unofficial, under development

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
- For a legacy Blender firearm rig with camera transforms, an enabled third-person pose and only the third-person anchor, `GunDisplayDefinitionParser` supplies a grip transform in memory. An explicit arm or gun pose takes precedence. This fallback keeps the test rifle visible in the third-person hand. It has only been visually checked on one rig.

## P3 · Graphics

The targets are the two built-in [Minecraft 26.4](https://www.minecraft.net/en-us/article/minecraft-java-edition-26-4) RenderPearl backends. The checks below use a GeForce RTX 5060 on Windows 11 with NVIDIA driver 621.24. Third-party Vulkan renderers are outside these results.

- The item model and geometry batch submit GWO meshes through the game renderer. BonePipeline, BoneDraw, BoneMeshUpload and BoneUniforms handle geometry, palette uploads, skinning and material variants. The first-person renderer uses the hand depth view.
- EffectPass and the new shader variants specify GPU state explicitly. The original shader sources remain available. The scope path uses separate coverage channels for overlapping optical masks. Render targets, HUD previews, thermal masks and post-processing use the new rendering interfaces. Coverage tests alone do not qualify a real optic or shader pack.

### Preview 2 rendering fixes

- A sight with separated draw spans triggered an unsupported multi-draw operation on Vulkan. `VertexBufferLayout` checks the device feature and submits the same ordered spans individually when needed. The tests read back both opaque and transparent rigid and skinned draws, including a gap between spans.
- `ThermalSightRenderer` registers the heat flag after NeoForge clears per-entity render data. It clears the heat mask with zero alpha. The HUD silhouette and the Iris effect layers also start transparent.
- Iris replaces world shaders. Injecting the old GWO palette declaration into ordinary entity shaders left those draws without a bound `GwoBoneUBO`. The 1.21.1 shader and sampler injections are no longer registered. GWO binds its own palette and textures. `BoneMeshUpload` temporarily selects the original entity stride for private meshes, restoring the Iris thread-local flag even if construction fails.
- With a shader pack active, `ClientRenderEvents` keeps one hand submission per frame. `GameRendererMixin` drains it in the Minecraft hand pass after world composition, before feature preparation. This keeps the weapon, arms and lens together and avoids duplicate animation advancement across Iris passes.
- In the world, Iris skipped custom bone pipelines without a shader mapping. `BufferedGltfModelRenderer` submits visible rigid segments using the existing bone transforms, light, normals and diffuse material. `WeightedGltfMeshRenderer` uses the existing CPU skinning path with entity materials. First-person, GUI and stock renderer paths retain GWO's own pipelines. The world fallback costs CPU time and does not reproduce all custom PBR channels.

## P4 · Reproduction

Use JDK 25. Run the client and server separately in isolated instances. GPU tasks require a graphical session and compatible drivers. The Gradle tasks below run without an external pack. In-game weapon tests require a compatible pack on both sides.

```powershell
.\gradlew.bat --console=plain --max-workers=3 --no-parallel clean test build shaderChecks vulkanChecks openGLChecks
.\gradlew.bat runClient
.\gradlew.bat runServer
```

### Preview verification

**Unofficial source preview 2 · 2026-12-18.** The installable local file is `build/libs/gwo-1.1.2-mc26.4.jar`. Its SHA-256 is `044d7ddf5bc6aea1d83526eaa9c9b3d0708e47472402614d1c8a822e2a629a7f`. This preview publishes source only. The earlier [source preview 1](https://github.com/HerraStudio/gwo-core/commit/1e636fd70d08bd445867bedfc6332c9fb649cf86) used the same filename with SHA-256 `1b2a04f4fa79d7ac69d11857630113ee2cb92ab35135be8e18f2ff64e01ac044`.

The following results use that preview 2 JAR on Windows 11 x64, Java 25.0.3 and NeoForge 26.4.0.31-beta. Installed clients used the NeoForge installer profile, isolated game directories and an offline test identity. A separate local test mod drove key bindings, sent real refit requests, recorded server events and captured frames. The private test pack used one M4A1 GLB, training ammunition, Lua hooks and a purpose-built optic. Neither test mod, third-party binaries, shader pack nor pack assets are included in the port.

| Check | Result and scope |
| --- | --- |
| Clean Gradle build | Offline build with cached dependencies and `--no-build-cache` succeeded. Upstream `test` reports `NO-SOURCE`. The port's `portChecks` ran 100 assertions, including Lua callbacks, grip overrides, ADS reversals, handoff and 3× zoom at 40°, 70° and 100° base FOV. |
| Backend checks | 46 shader stage compilations. Vulkan 1.4.357 and OpenGL 4.6 each built 93 pipelines, passed four rigid and weighted pixel readbacks with a gap between draws, a 64-pixel lens coverage check, and five thermal cases. |
| Pack and API | External folder and ZIP packs loaded. A consumer compiled against the shaded JAR used API v1 for weapon creation, independent identities, ammunition, state snapshots and ballistics. A separate test created the detachable optic by module ID and shared ID. |
| Single-player | ADS input raised and lowered the weapon. With a 70° world FOV and 58° hand FOV the Vulkan projection Y scale went from 1.428148 to 4.2844443, giving 3.0000× at 26.275562°. Hand FOV stayed 58°. Re-aim after reattachment reproduced the same magnification. The optic changes the world FOV. The fixture uses a single world render. |
| Attachments | The server accepted install, removal and reinstallation of one non-default optic in survival on Vulkan and OpenGL with Complementary. The gun's module count changed 1 → 2 → 1 → 2. The loose attachment count alternated between one and zero. Screenshots confirmed that the model disappeared and returned. Reload preserved the installed module. Default modules auto-repair, so a separate default-sight test only counts as a sight-selection check. |
| Lua and ammunition | On the folder fixture, four fire plans and one reload plan were observed on stock Vulkan and both Iris backends. Client and integrated server magazine counts were 8 → 4 → 30, with 38 of 64 reserve rounds left. Other holds produced three shots and 39 reserve rounds. Input duration does not guarantee a fixed count. |
| Thermal | In two live runs a stone wall reduced the central visible heat samples from 6,558 to 0 on Vulkan with Complementary and from 5,834 to 0 on stock OpenGL. Screenshots corroborated the mask and depth samples. |
| Dedicated server | The NeoForge development launcher loaded the shaded JAR as a mod without the test plugin. A ZIP pack reloaded two definitions on both first boot and restart. Both runs saved and stopped normally. Class logs showed no GWO render classes, Minecraft client renderer or RenderPearl backend. |
| Multiplayer | A loopback dedicated server with a Vulkan shooter and an OpenGL observer recorded four aimed shots, IDs 1–4. The observer received the same four event and effect IDs once each for the same weapon. The server recorded one reload from 4 to 30. Both clients showed a final magazine count of 30. All three processes exited with code 0. |

### Optional shader pack matrix

The tested combination is [Iris 1.12.5 for NeoForge](https://modrinth.com/mod/iris/version/dTgx1HLS), [Sodium 0.9.4](https://modrinth.com/mod/sodium/version/dlZOrj9H) and [Complementary Reimagined r5.10.1](https://modrinth.com/shader/complementary-reimagined/version/fokAwHpM). The Iris file carries a `+mc26.4.1` suffix. The actual game in these runs was 26.4. All three components are optional.

- **Vulkan** showed the gun, arms, scope, reticle and third-person rifle. Resource reload and exit completed. The original missing UBO, invalid stride and skipped GWO world draw failures did not recur.
- **OpenGL** showed the gun and optic and completed the gameplay sequence. Repeated high-severity GL errors remain. In two instrumented runs the 2,230 errors with GWO and 3,107 without GWO all passed through `GlWorldCommands.java:187` in Iris during texture deletion. Run durations differ, so the counts cannot be compared as rates. The control loaded no GWO classes. This combination is not a clean pass.
- **Stock OpenGL** also emitted a smaller number of `GL_INVALID_OPERATION` messages on reload or shutdown. An earlier trace reached Minecraft's `Uniform$Utb.close`. A no-GWO control reproduced eight diagnostics. Neither diagnostic was suppressed.

### Remaining limitations

- Iris world materials use entity-compatible diffuse, light and transparency inputs. Full custom PBR, shadow quality, emissive details, flashlight and laser parity, additional shader packs and other GPU vendors remain unverified. Sodium also reports a terrain shader override from NeoForge and falls back from its optimized vertex writer for GWO batches.
- The test setup lacks some sound events, so warmup reports degraded residency even when geometry is ready. The armor plate texture is missing in this setup. Offline clients also report Realms authentication errors.
- The unchanged upstream public media runtime cannot open the protected pack tried in this environment. Protected native drawables, more weapon rigs, the full workbench UI, and larger multiplayer sessions are outside the verified coverage. Use compatible unprotected content with the appropriate permissions.
