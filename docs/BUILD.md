# 构建指南

## 环境要求

| 组件 | 版本 | 说明 |
| --- | --- | --- |
| JDK | 25 或更高 | `JAVA_HOME` 与 IDE 的 Gradle JDK 都需指向它 |
| Kotlin | 2.4.20 | 由 Gradle 插件自动下载 |
| Gradle | 9.x | 仓库已带 Wrapper，无需单独安装 |
| Salt Player for Windows | 1.20.0 | 仅本地编译宿主 Hook 时需要其类路径 |

## 依赖解析

`settings.gradle.kts` 已配置好 JitPack 与 `useModule(...)` 映射。Workshop Gradle 插件与 API 都来自 JitPack：

- `com.github.Moriafly.spw-workshop-api:spw-workshop-gradle-plugin:0.1.0-dev22`
- `com.github.Moriafly:spw-workshop-api:0.1.0-dev22`

如果出现 `UnknownPluginException`，先确认 `pluginManagement.resolutionStrategy` 中的 `useModule` 映射仍在。

## 构建

```powershell
.\gradlew.bat plugin
```

产物在 `build/libs/plugin-io.saltpv-1.1.0.spmod`。

### 关于宿主类路径

本插件大量使用 Salt 的内部界面与播放实现（`com.moriafly.salt.*`、`com.xuncorp.voxzen.*`、`androidx.compose.*`、`org.jetbrains.skia.*`），这些类**不会**随插件打包，只在编译期以 `compileOnly` 提供。构建前需要把 Salt 安装目录下的宿主 jar 或运行时类路径通过 `-PsaltHostPackage=<path>` 传给 Gradle：

```powershell
.\gradlew.bat plugin -PsaltHostPackage="D:\path\to\salt-host.jar"
```

`build.gradle.kts` 中已保留该属性入口；如果只做纯逻辑改动（`Online.kt`、`Json.kt` 等不依赖宿主的模块），可先单独编译验证。

## 安装到播放器

1. 把生成的 `.spmod` 复制到任意位置
2. Salt Player → 创意工坊 → 安装与管理 Mod → 本地导入
3. 启用插件并授予 `class-transform`、`library-read`

## 版本号

版本号出现在三处，发布前需同步：

- `build.gradle.kts` 的 `PluginVersion`
- `src/main/kotlin/io/saltpv/Screens.kt` 中启动日志里的版本字符串
- `CHANGELOG.md`

## 相关文档

- [Salt Player 开发入门](https://saltplayer.com/workshop/getting-started.html)
- [插件权限](https://saltplayer.com/workshop/permissions.html)
- [直接 Hook API](https://saltplayer.com/workshop/hook.html)
- [发布 Mod](https://saltplayer.com/workshop/publishing.html)
