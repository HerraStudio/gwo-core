<p align="center">
  <img src="src/main/resources/gwo.png" width="144" alt="GWO">
</p>

<h1 align="center">Guns Workshop Origins</h1>

<p align="center">
  Core mod source code<br>
  Minecraft 1.21.1 · NeoForge 21.1.233 · Java 21
</p>

<p align="center">
  <a href="https://wiki.playgwo.com/">GWO Wiki</a> ·
  <a href="gradle.properties">Version settings</a> ·
  <a href="src/main/java/com/sgr792/gwo/api/GwoApi.java">Java API</a> ·
  <a href="LICENSE">License</a>
</p>

Guns Workshop Origins (GWO) is a Minecraft firearms mod powered by content packs. The core mod handles item registration, attachment customization, animation playback, rendering, and multiplayer synchronization. Pack authors use JSON, Lua, and glTF to define weapons, attachments, and animations.

This repository contains the core source code, built-in resources, and Gradle build files. **You can build GWO without a content pack.** To see and test weapons in the game, install a compatible pack separately.

## Build from source

Install JDK 21 and run the command for your platform from the repository root. The project includes the Gradle Wrapper. The first build requires an internet connection to download dependencies.

| Platform | Build the mod JAR | Run the development client | Run the development server |
| --- | --- | --- | --- |
| Windows PowerShell | `.\gradlew.bat shadowJar` | `.\gradlew.bat runClient` | `.\gradlew.bat runServer` |
| Linux / macOS | `./gradlew shadowJar` | `./gradlew runClient` | `./gradlew runServer` |

Install **`build/libs/gwo-1.1.2.jar`**. It bundles the required jMonkeyEngine and LuaJ dependencies. The full `build` task also produces `gwo-1.1.2-thin.jar`, which omits those dependencies. Keep the thin JAR out of your `mods/` folder.

## Test in Minecraft

1. Copy `gwo-1.1.2.jar` into the `mods/` folder of your NeoForge instance. Skip this step if you use `runClient`.
2. Launch the game once, then quit. GWO creates a `gwo/` folder in the instance's game directory.
3. Place a content pack folder or ZIP file in `gwo/`. If you use a ZIP, make sure `pack.mcmeta` is at the root of the archive, with no extra folder around it.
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

The source code is licensed under the [GNU GPL v3.0](LICENSE) (`GPL-3.0-only`).
