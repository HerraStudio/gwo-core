<p align="center">
  <img src="src/main/resources/gwo.png" width="144" alt="GWO">
</p>

<h1 align="center">Guns Workshop Origins</h1>

<p align="center">
  枪械工坊：起源 · 模组本体源码<br>
  Minecraft 1.21.1 · NeoForge 21.1.233 · Java 21
</p>

<p align="center">
  <a href="https://wiki.playgwo.com/">GWO Wiki</a> ·
  <a href="gradle.properties">版本配置</a> ·
  <a href="src/main/java/com/sgr792/gwo/api/GwoApi.java">Java API</a> ·
  <a href="LICENSE">许可证</a>
</p>

GWO 是一个由内容包驱动的 Minecraft 枪械模组。模组本体负责物品注册、配件改装、动画播放、渲染和多人同步。内容作者可以用 JSON、Lua 和 glTF 定义武器、配件及其动作。

本仓库包含本体源码、内置资源和 Gradle 构建文件。**构建本体无需内容包。** 要在游戏里查看和测试具体武器，请另行安装兼容的内容包。

## 从源码构建

安装 JDK 21，在仓库根目录运行下方对应的命令。项目自带 Gradle Wrapper，首次构建需要联网下载依赖。

| 平台 | 构建可安装的 JAR | 启动开发客户端 | 启动开发服务端 |
| --- | --- | --- | --- |
| Windows PowerShell | `.\gradlew.bat shadowJar` | `.\gradlew.bat runClient` | `.\gradlew.bat runServer` |
| Linux / macOS | `./gradlew shadowJar` | `./gradlew runClient` | `./gradlew runServer` |

当前版本的安装文件是 **`build/libs/gwo-1.1.2.jar`**。它已包含所需的 jMonkeyEngine 和 LuaJ 依赖。如果运行完整的 `build` 任务，还会生成 `gwo-1.1.2-thin.jar`，请勿将这个精简包放入 `mods/`。

## 在游戏中验证

1. 将 `gwo-1.1.2.jar` 放入 NeoForge 实例的 `mods/` 目录。使用 `runClient` 时可跳过这一步。
2. 首次启动后退出游戏，在该实例的游戏目录中找到自动生成的 `gwo/` 文件夹。
3. 将内容包文件夹或 ZIP 放入 `gwo/`。使用 ZIP 时，打开压缩包应能直接看到 `pack.mcmeta`，避免多套一层目录。
4. 重新启动游戏，在创造模式物品栏的 GWO 页签中检查内容包提供的物品。

如果找不到 `gwo/`，在该实例的 `logs/latest.log` 中搜索 `gwo content-pack folder`，即可看到实际加载路径。

## 源码导航

| 想了解的功能 | 从这里开始 |
| --- | --- |
| 模组初始化与注册 | [GwoMod.java](src/main/java/com/sgr792/gwo/GwoMod.java) |
| 内容包发现与加载 | [ExternalContentPacks.java](src/main/java/com/sgr792/gwo/content/ExternalContentPacks.java) |
| 第三方模组接入 | [GwoApi.java](src/main/java/com/sgr792/gwo/api/GwoApi.java) · [事件定义](src/main/java/com/sgr792/gwo/api/event) |
| 动画播放与姿态计算 | [GunAnimationHandler.java](src/main/java/com/sgr792/gwo/client/animation/GunAnimationHandler.java) · [RuntimePoseGraph.java](src/main/java/com/sgr792/gwo/client/runtime/RuntimePoseGraph.java) |
| 客户端与服务端通信 | [ModPayloads.java](src/main/java/com/sgr792/gwo/network/ModPayloads.java) |

### 渲染移植

排查第一人称渲染问题时，可以按一帧画面的处理顺序阅读代码。

1. 从 [GltfGunRenderer](src/main/java/com/sgr792/gwo/client/GltfGunRenderer.java) 查看模型、姿态和配件如何进入渲染流程。
2. 在 [FirstPersonRenderCoordinator](src/main/java/com/sgr792/gwo/client/render/context/FirstPersonRenderCoordinator.java) 中查看各绘制阶段的执行顺序，以及[瞄具渲染](src/main/java/com/sgr792/gwo/client/render/scope)的调用位置。
3. 对照 [GwoFirstPersonDirectRenderer](src/main/java/com/sgr792/gwo/client/render/gpu/GwoFirstPersonDirectRenderer.java) 和[内置着色器](src/main/resources/assets/gwo/shaders/core)，检查 GPU 数据提交和着色器输入。

## 许可与资源

源码使用 [GNU GPL v3.0](LICENSE)（`GPL-3.0-only`）。模型、贴图、动画、声音和标识等媒体资源的使用范围见[资源声明](ASSET-NOTICE.md)及各自的授权条款。
