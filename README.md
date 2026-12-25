<div align="center">

##<img src="docs/images/banner.png" alt="SALT PV — 让每首歌都有自己的画面" width="100%">

# SALT PV

**在 Salt Player 的歌曲详情页播放 PV**

为歌曲指定本地视频，或从哔哩哔哩、网易云音乐、YouTube 搜索 PV。
画面铺进播放页，歌词、封面与原生控件照常工作。

[![Steam 创意工坊](https://img.shields.io/badge/Steam-创意工坊-1b2838?logo=steam&logoColor=white)](https://steamcommunity.com/app/3009140/workshop/)
[![下载模组](https://img.shields.io/badge/GitHub-下载模组-24292f?logo=github&logoColor=white)](https://github.com/C3Mira/SPW-Salt-PV/releases)
[![Salt Player 插件](https://img.shields.io/badge/topic-salt--player--plugins-0969da?logo=github&logoColor=white)](https://github.com/topics/salt-player-plugins)
[![许可证](https://img.shields.io/badge/license-GPL--3.0-blue)](LICENSE)

**1.1.0** · Windows · Salt Player for Windows（Steam）

</div>

## 界面预览

实机截图，点击查看原图。

<table>
  <tr>
    <td width="50%" align="center">
      <a href="docs/images/pv-playing.png"><img src="docs/images/pv-playing.png" alt="歌曲详情页中播放的 PV 与歌词叠加" width="100%"></a>
      <br><strong>歌曲页 · PV 画面与歌词</strong>
    </td>
    <td width="50%" align="center">
      <a href="docs/images/pv-manager.png"><img src="docs/images/pv-manager.png" alt="PV 管理中心：下载的视频、开启的歌曲与存储设置" width="100%"></a>
      <br><strong>PV 管理中心 · 存储</strong>
    </td>
  </tr>
</table>

## 功能

| 功能 | 说明 |
| --- | --- |
| 歌曲页 PV | 在 Salt Player 歌曲详情页内嵌播放视频，随播放页展开、收起，切歌自动切换 |
| 自选视频 | 从电脑里挑一个本地视频（MP4 / MKV / WebM / MOV / AVI / FLV / WMV / M4V / TS）设为当前歌曲的 PV |
| 哔哩哔哩 | 搜索 B 站视频，粘贴 BV 号或视频链接也能直接使用；按清晰度下载，同一档优先 AVC 编码 |
| 网易云音乐 | 搜索网易云 MV；支持扫码登录，会员清晰度以账号权限为准 |
| YouTube | 搜索并播放 YouTube 视频；首次使用按提示下载 yt-dlp 与 deno，可配置 HTTP / SOCKS 代理 |
| 画质选择 | 下载前列出可用清晰度（B 站 8K / 4K / 1080P60 / 1080P 高码率 / 1080P / 720P / 480P / 360P 等），并估算文件大小 |
| 歌词叠加 | 在 PV 上显示当前歌曲歌词，可选卡片 / 弹幕样式，支持原文、翻译、罗马音，可拖动位置并锁定 |
| 画面对齐 | 每首歌单独记忆画面偏移（±15 秒滑块或直接输入），解决音画不同步 |
| 播放设置 | 自动隐藏控制栏、切到其他软件时暂停画面、PV 比歌短时停在最后或回到歌词页 |
| 画面适配 | 完整显示 / 铺满屏幕、动态模糊背景、渲染上限（原生 / 最高 2K / 最高 1080P） |
| 管理中心 | 已开启 PV 的歌曲、已下载的视频、缓存上限、日志与缓存目录、删除 YouTube 组件 |
| 断点续传 | 后台下载不因切歌或关闭 PV 中断，失败可从断点继续 |
| 账号安全 | 登录 Cookie 用 Windows DPAPI 加密保存在本机，只发送给对应平台 |

## 安装

### Steam 创意工坊

在 [Salt Player 创意工坊](https://steamcommunity.com/app/3009140/workshop/) 找到 **SALT PV** 订阅，按播放器提示启用即可。

### 本地导入

1. 到 [Releases](https://github.com/C3Mira/SPW-Salt-PV/releases) 下载最新的 `SALT-PV-1.1.0.spmod`
2. 打开 Salt Player → 创意工坊 → 安装与管理 Mod → **本地导入**，选择该 `.spmod` 文件
3. 启用插件，在权限弹窗中勾选 `class-transform` 与 `library-read`（说明见下方[权限](#权限)）

> 首次启用会弹出权限确认，新权限默认不勾选，需要你手动勾上。未授权时插件仍可启用，但依赖 Hook 的画面挂载不会生效。

## 使用

1. 播放任意一首歌，打开歌曲详情页
2. 点控制栏最右侧的 **PV** 按钮（播放框图标）开启画面；再点一次关闭
3. 开启后，点右上角的圆形按钮打开设置面板，面板分四页：

| 标签 | 内容 |
| --- | --- |
| **换个版本** | 当前 PV 信息、换清晰度重新下载、选电脑里的视频、粘贴视频链接、搜索在线视频 |
| **调整** | 同步偏移、完整显示 / 铺满屏幕、动态模糊背景、渲染上限、播放行为 |
| **歌词** | 在 PV 上显示歌词、样式（卡片 / 弹幕）、内容顺序、背景与透明度、动效、字号、颜色、位置锁定 |
| **本曲下载** | 本曲已下载的清晰度列表，可删除 |

4. 第一次使用会有引导提示，按 Esc 可随时关闭面板

### 在线来源

- **哔哩哔哩**：搜索结果带封面缩略图与时长，支持分 P；登录后可搜索并获取更高清晰度
- **网易云音乐**：搜索 MV；部分清晰度需要登录或会员
- **YouTube**：先在「插件配置 → 在线来源」里填写代理地址（例如 `127.0.0.1:7890`，留空则使用系统代理），再到面板里下载 yt-dlp 与 deno 组件

下载的视频保存在 `SALT PV/cache`（默认在 Salt 安装目录下，不可写时退回 `%LOCALAPPDATA%\SALT PV`）。缓存超出上限时自动删除最久没看的内容。

## 权限

插件在 `MANIFEST.MF` 中声明了两个权限（详见 [插件权限](https://saltplayer.com/workshop/permissions.html)）：

| 权限 | 标识 | 用途 |
| --- | --- | --- |
| `class-transform` | `CLASS_TRANSFORM` | 通过 Hook 把 PV 画面挂载到歌曲详情页、替换封面与主题、在控制栏加 PV 按钮、叠加歌词。**最高危权限**，仅应授予完全信任的插件 |
| `library-read` | `LIBRARY_READ` | 读取曲库歌曲的元数据与内嵌封面，用于匹配当前歌曲并播放 |

> 本模组运行在 Salt 的 JVM 内，权限声明用于约束 Workshop API 的宿主能力，不构成操作系统沙箱。插件源码全部开源，可自行审阅。

## 配置

插件配置入口在 Salt 的「模组配置 → SALT PV」，包含两个分组：

- **在线来源**：开关哔哩哔哩 / 网易云音乐 / YouTube；「B站下载时带上声音」会把声音另存为同名 m4a；YouTube 代理地址；账号登录（扫码）
- **管理**：PV 管理中心（已开启的歌曲、已下载视频、缓存上限、日志与缓存目录）；打开日志文件夹

## 兼容性

- 运行环境：**Windows 10/11 x64**
- 宿主：**Salt Player for Windows（Steam，app 3009140）**
- 插件使用官方 Workshop API 与部分宿主内部绑定（Salt 1.20.0 混淆名），宿主更新可能导致部分功能失效
- 1.1.0 针对 Salt 1.20.0；其他版本未验证

## 从源码构建

完整构建需要 JDK 25、Kotlin 2.4.20 与 SPW Workshop Gradle 插件 `0.1.0-dev22`，并且编译 Compose UI 需要宿主类路径（`com.moriafly.salt.*`、`androidx.compose.*`、`org.jetbrains.skia.*`）。

```powershell
# 需要先准备 Salt 宿主类路径（Salt 安装目录下的 jar / 运行时）
.\gradlew.bat plugin -PsaltHostPackage="D:\path\to\salt-host.jar"
```

产物位于 `build/libs/plugin-io.saltpv-1.1.0.spmod`。更详细的说明见 [构建指南](docs/BUILD.md)。

## 目录结构

```text
SPW-Salt-PV/
├─ src/main/kotlin/io/saltpv/   # 插件主逻辑（Kotlin）
│  ├─ Screens.kt                # 界面、Hook、弹层与设置面板
│  ├─ Player.kt                 # 当前歌曲 PV 状态与播放控制
│  ├─ Online.kt                 # B站 / 网易云搜索、清晰度与下载
│  ├─ YouTube.kt                # yt-dlp / deno 组件管理
│  ├─ Lyrics.kt                 # 歌词叠加样式与绘制
│  ├─ Account.kt                # 扫码登录与 Cookie 加密
│  ├─ HostBridge.kt             # 宿主播放控制桥接
│  └─ ...
├─ src/main/java/io/saltpv/     # 视频表面、音画时钟、二维码生成（Java）
├─ src/main/resources/          # preference_config.json（插件配置界面）
├─ docs/                        # 架构、构建、更新记录与图片
├─ gradle/                      # Gradle Wrapper
└─ build.gradle.kts             # 插件元数据与依赖
```

## 更新记录

见 [CHANGELOG](CHANGELOG.md) 与 [docs/HISTORY.md](docs/HISTORY.md)。

## 致谢

- 视频嵌入部分移植自 [YGHFv/Salt-Extend-Online](https://github.com/YGHFv/Salt-Extend-Online)（GPL-3.0）
- 二维码生成使用 [Project Nayuki 的 QR Code generator](https://www.nayuki.io/page/qr-code-generator-library)（MIT）
- [Salt Player](https://saltplayer.com/) 与 [SPW Workshop API](https://github.com/Moriafly/spw-workshop-api)

## 许可证

本项目以 **GPL-3.0** 发布，见 [LICENSE](LICENSE)。Salt Player 鼓励 Mod 开源并建议不混淆插件代码。
