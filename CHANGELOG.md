# Changelog

本项目版本号遵循 [语义化版本](https://semver.org/lang/zh-CN/)。

## [1.1.0] - 2026-12-25

首个公开版本，面向 Salt Player for Windows（Steam）与 SPW Workshop API `0.1.0-dev22`。

### 新增

- 歌曲详情页内嵌 PV 播放，随播放页展开 / 收起，切歌自动切换
- 本地视频、哔哩哔哩、网易云音乐、YouTube 四种 PV 来源
- B 站按清晰度下载（8K / 4K / 1080P60 / 1080P 高码率 / 1080P / 720P / 480P / 360P），优先 AVC 编码
- 网易云 MV 搜索与扫码登录；B 站扫码登录
- YouTube 通过 yt-dlp + deno 播放，支持 HTTP / SOCKS 代理
- 歌词叠加：卡片 / 弹幕样式，原文、翻译、罗马音，可拖动与锁定位置
- 每首歌独立的画面同步偏移（±15 秒）
- 画面适配：完整显示 / 铺满屏幕、动态模糊背景、渲染上限
- 播放行为：自动隐藏控制栏、切到其他软件时暂停、PV 比歌短时的行为
- PV 管理中心：已开启的歌曲、已下载视频、缓存上限、日志与缓存目录
- 后台下载与断点续传
- 登录 Cookie 使用 Windows DPAPI 加密保存在本机
- 插件配置界面（`preference_config.json`）

### 权限

- `class-transform`：注册方法与 UI Hook，将 PV 画面挂载到歌曲详情页
- `library-read`：读取曲库歌曲元数据与内嵌封面

[1.1.0]: https://github.com/C3Mira/SPW-Salt-PV/releases/tag/v1.1.0
