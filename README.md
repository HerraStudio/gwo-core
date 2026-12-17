> [!IMPORTANT]
> **Unofficial Minecraft 26.4 NeoForge port**
>
> [HerraStudio](https://github.com/HerraStudio/gwo-core) maintains this community port independently. It has no official affiliation with or endorsement from Sgr792 or the upstream project.
>
> **Original work** · [Guns Workshop Origins](https://github.com/Sgr792/gwo-core) ([1.1.2 source](https://github.com/Sgr792/gwo-core/tree/fd241e1da2753e62f22c4e3033844667d7493fda)) by [Sgr792 and the original contributors](https://github.com/Sgr792/gwo-core/graphs/contributors). Thank you for making GWO available to the community.
>
> **Modified by HerraStudio** · Port started 2026-12-14 · Preview updated 2026-12-17. Changes cover the build toolchain, Minecraft and NeoForge APIs, resource loading and rendering.
>
> **Source license** · [GNU GPL version 3 only](LICENSE) (`GPL-3.0-only`). [Separate media terms](ASSET-NOTICE.md) apply to models, textures, animations, audio and other assets.

> [!WARNING]
> **Source preview 1 · incomplete · 2026-12-17.** This branch builds and has run on Minecraft 26.4 with the built-in Vulkan and OpenGL backends. One external M4A1 test pack exercised iron-sight ADS, firing and reload. Third-person alignment, OpenGL errors during resource reload, protected packs and optical sights remain open. Read the [test results and known limitations](PORTING.md) before using this branch. No official or stable release is implied.

<p align="center">
  <img src="src/main/resources/gwo.png" width="144" alt="GWO">
</p>

<h1 align="center">Guns Workshop Origins</h1>

<p align="center">
  Core mod source code<br>
  Minecraft 26.4 · NeoForge 26.4.0.31-beta · Java 25 · 1.1.2-mc26.4-herra.1
</p>

<p align="center">
  <a href="https://wiki.playgwo.com/">GWO Wiki</a> ·
  <a href="gradle.properties">Version settings</a> ·
  <a href="src/main/java/com/sgr792/gwo/api/GwoApi.java">Java API</a> ·
  <a href="LICENSE">Source license</a> ·
  <a href="ASSET-NOTICE.md">Asset notice</a> ·
  <a href="PORTING.md">Port status</a>
</p>

Guns Workshop Origins (GWO) is a Minecraft firearms mod powered by content packs. The core mod handles item registration, attachment customization, animation playback, rendering, and multiplayer synchronization. Pack authors use JSON, Lua, and glTF to define weapons, attachments, and animations.

This repository contains the core source code, built-in resources, and Gradle build files. **The build requires no content pack.** To see and test weapons in the game, install a compatible pack separately.

## Build from source

Install JDK 25 and run the command for your platform from the repository root. The project includes the Gradle Wrapper. The first build requires an internet connection to download dependencies.

| Platform | Build the mod JAR | Run the development client | Run the development server |
| --- | --- | --- | --- |
| Windows PowerShell | `.\gradlew.bat shadowJar` | `.\gradlew.bat runClient` | `.\gradlew.bat runServer` |
| Linux / macOS | `./gradlew shadowJar` | `./gradlew runClient` | `./gradlew runServer` |

Run `./gradlew clean test build` for the full build. To run just the independent port checks, use `./gradlew portChecks shaderChecks`. On machines with compatible graphics drivers, test the Minecraft backends with `./gradlew vulkanChecks openGLChecks`. On Windows use `.\gradlew.bat` in place of `./gradlew`.

After a successful build, install **`build/libs/gwo-1.1.2-mc26.4-herra.1.jar`**. It bundles the required jMonkeyEngine and LuaJ dependencies. The full `build` task also produces `gwo-1.1.2-mc26.4-herra.1-thin.jar`, which omits those dependencies. Keep the thin JAR out of your `mods/` folder.

## Test in an isolated Minecraft instance

1. Copy `gwo-1.1.2-mc26.4-herra.1.jar` into the `mods/` folder of your NeoForge instance. Skip this step if you use `runClient`.
2. Launch the game once, then quit. GWO creates a `gwo/` folder in the instance's game directory.
3. Place a compatible, unprotected content pack folder or ZIP file in `gwo/`. If you use a ZIP, make sure `pack.mcmeta` is at the root of the archive, with no extra folder around it.
4. Restart the game, enter a world in Creative mode, and check the GWO tab in the creative inventory for items from the pack.

If you can't find `gwo/`, search the instance's `logs/latest.log` for `gwo content-pack folder` to see the exact path GWO uses.

## Source code guide

| Feature | Where to start |
| --- | --- |
| Mod initialization and registration | [GwoMod.java](src/main/java/com/sgr792/gwo/GwoMod.java) |
| Content pack discovery and loading | [ExternalContentPacks.java](src/main/java/com/sgr792/gwo/content/ExternalContentPacks.java) |
| Third-party mod integration | [GwoApi.java](src/main/java/com/sgr792/gwo/api/GwoApi.java) · [Event definitions](src/main/java/com/sgr792/gwo/api/event) |
| Animation playback and pose evaluation | [GunAnimationHandler.java](src/main/java/com/sgr792/gwo/client/animation/GunAnimationHandler.java) · [RuntimePoseGraph.java](src/main/java/com/sgr792/gwo/client/runtime/RuntimePoseGraph.java) |
| Client and server communication | [ModPayloads.java](src/main/java/com/sgr792/gwo/network/ModPayloads.java) |

### Porting the renderer

To debug first-person rendering during a port, follow a single frame through the rendering pipeline.

1. Start with [GltfGunRenderer](src/main/java/com/sgr792/gwo/client/GltfGunRenderer.java) to see how models, poses, and attachments enter the pipeline.
2. Follow [FirstPersonRenderCoordinator](src/main/java/com/sgr792/gwo/client/render/context/FirstPersonRenderCoordinator.java) to trace the order of render passes and find where it calls the [scope rendering code](src/main/java/com/sgr792/gwo/client/render/scope).
3. Compare the data that [GwoFirstPersonDirectRenderer](src/main/java/com/sgr792/gwo/client/render/gpu/GwoFirstPersonDirectRenderer.java) sends to the GPU with the inputs expected by the [built-in shaders](src/main/resources/assets/gwo/shaders/core).

## License

The original GWO source and HerraStudio’s changes in this fork are licensed under the [GNU General Public License, version 3 only](LICENSE) (`GPL-3.0-only`). The original copyright notices and license text remain unchanged. The dates above refer to this port and its documentation.

Models, animations, textures, logos, sounds and other media remain subject to their owners’ terms. The source license grants no additional permission to extract or redistribute encrypted media from official GWO releases. See [ASSET-NOTICE.md](ASSET-NOTICE.md) and the applicable third-party notices.
