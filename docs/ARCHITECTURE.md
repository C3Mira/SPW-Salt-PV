# 架构

SALT PV 是一个 Salt Player 的 Workshop 插件（`.spmod`），主体用 Kotlin 编写，少量 Java 用于视频表面、音画时钟与二维码生成。

## 模块

```text
io.saltpv
├─ PvPlugin            # 插件入口，注册 Hook 与生命周期
├─ Screens.kt          # 界面与 Hook 实现（Screen / Layer / Cover / Buttons / Capture / Title）
├─ Player.kt           # Video 对象：当前歌曲的 PV 状态机与播放控制
├─ Online.kt           # Online 搜索 / 清晰度、Downloads 后台下载
├─ YouTube.kt          # yt-dlp + deno 组件管理与调用
├─ Lyrics.kt           # 歌词叠加样式、位置与绘制
├─ Account.kt          # B 站 / 网易云扫码登录，Cookie DPAPI 加密
├─ HostBridge.kt       # 宿主播放控制、歌词扩展、文件选择
├─ NativeBar.kt        # 临时开启宿主“自动隐藏控制栏”，退出时恢复
├─ Core.kt             # Host 反射入口、Library 每首歌的配置存储
├─ Extras.kt           # 错误文案、缩略图缓存、Salt 风格滑块
├─ Log.kt              # Paths 路径与日志
├─ Json.kt             # 轻量 JSON 解析
├─ SaltVideoSurface.java  # 视频解码表面
├─ VideoAudioClock.java   # 音画时钟
└─ QrCode / QrSegment / BitBuffer / DataTooLongException  # Nayuki 二维码库（MIT）
```

## 启动流程

1. `PvPlugin.start()` 读取配置，初始化 `Video`、`NativeBar`、`YouTube` 组件检查
2. 通过 `WorkshopApi.hookRegistrar` 逐个注册 Hook，每处单独 `runCatching`，一处失败不影响其余功能
3. 注册点：
   - `BottomSheetScaffoldKt.BottomSheetScaffold-*` → 菜单层（设置面板、账号登录、管理中心）
   - `ChangeSaltThemeIsDark` → 画面层（PV 画面叠加）
   - `SharedTransitionLayout` → 浮动封面（PV 显示时淡出）
   - 迷你播放条歌名 → 歌名淡出
   - `AppConfig` 胶囊 → 毛玻璃捕获
   - 迷你播放条按钮行 → PV 按钮
4. 任一 Hook 失败会 toast 提示“部分功能未启用”，日志记录失败原因

## 数据与路径

所有文件在 Salt 安装目录的 `SALT PV` 下（不可写时退回 `%LOCALAPPDATA%\SALT PV`）：

```text
SALT PV/
├─ data/        # songs.properties（每首歌的 PV 绑定、偏移、歌词开关）、downloads.properties、*.login
├─ cache/       # 已下载视频（*.mp4）、组件/（yt-dlp.exe、deno.exe）
└─ logs/        # 运行日志
```

旧版 `SaltMV` 的配置与缓存会在首次启动时自动迁移。

## 权限

- `class-transform`：注册方法与 UI Hook，改变宿主界面行为
- `library-read`：读取曲库元数据与封面

两者都在 `build.gradle.kts` 的 `spmod { PluginPermissions = ... }` 中声明，写入 `MANIFEST.MF` 的 `Plugin-Permissions`。运行时可通过 `WorkshopApi.manager.isPermissionGranted(...)` 查询，但当前实现在启动时直接注册 Hook，未授权时由宿主拒绝并记录日志。

## 已知限制

- 部分 Hook 依赖 Salt 1.20.0 的混淆类名与方法签名，宿主升级可能失效
- YouTube 需要额外下载 yt-dlp 与 deno（约 60MB+），仅用户点击后下载并校验 SHA-256
- 网易云 / B 站的高清晰度受账号权限限制，不提供绕过
