# Third-Party Notices

SALT PV 使用或改写了以下第三方作品。本文件列出其来源与许可，原始版权归各自作者所有。

## Salt-Extend-Online

- Repository: https://github.com/YGHFv/Salt-Extend-Online
- License: GPL-3.0
- 视频嵌入与界面挂载部分（`Core.kt` 中的宿主反射、`Screens.kt` 中的画面 Hook、`HostBridge.kt` 的播放控制桥接）移植自该项目，并按 GPL-3.0 的兼容条款与 GPL-3.0 本项目结合发布。

## QR Code generator (Project Nayuki)

- 文件：`src/main/java/io/saltpv/QrCode.java`、`QrSegment.java`、`BitBuffer.java`、`DataTooLongException.java`
- 来源：https://www.nayuki.io/page/qr-code-generator-library
- License: MIT
- Copyright (c) Project Nayuki.

```
Permission is hereby granted, free of charge, to any person obtaining a copy of
this software and associated documentation files (the "Software"), to deal in
the Software without restriction, including without limitation the rights to
use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies of
the Software, and to permit persons to whom the Software is furnished to do so,
subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

The Software is provided "as is", without warranty of any kind, express or
implied, including but not limited to the warranties of merchantability,
fitness for a particular purpose and noninfringement. In no event shall the
authors or copyright holders be liable for any claim, damages or other
liability, whether in an action of contract, tort or otherwise, arising from,
out of or in connection with the Software or the use or other dealings in the
Software.
```

## 外部组件（运行时按需下载）

插件本身不包含以下程序，仅在用户于界面中点击「下载组件」后从官方发布页下载并校验 SHA-256：

| 组件 | 来源 | 许可 |
| --- | --- | --- |
| yt-dlp | https://github.com/yt-dlp/yt-dlp | Unlicense |
| deno | https://github.com/denoland/deno | MIT |

## 平台内容

插件仅调用哔哩哔哩、网易云音乐、YouTube 的公开接口进行搜索与媒体获取，不存储、不分发平台内容。用户需自行遵守各平台的服务条款与当地法律。
