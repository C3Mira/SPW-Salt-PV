package io.saltpv

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.moriafly.salt.ui.SaltTheme
import java.util.concurrent.Executors

/** 把程序错误换成看得懂的话。原始错误写进日志。 */
internal fun friendly(error: Throwable, source: String = ""): String {
    val text = error.message.orEmpty()
    val proxy = if (source == "YouTube") "请确认代理已经开启" else "请检查网络"
    return when {
        error is java.net.UnknownHostException || error is java.net.ConnectException -> "连不上网络，$proxy"
        error is java.net.SocketTimeoutException || "超时" in text || "timed out" in text -> "网络太慢，连接超时了，$proxy"
        error is javax.net.ssl.SSLException -> "安全连接失败，$proxy"
        "412" in text || "403" in text || "429" in text -> "平台暂时拒绝了请求，过一会儿再试，或先登录账号"
        "401" in text -> "登录已失效，请重新登录"
        "404" in text -> "这个视频不存在或已被删除"
        // 本模组自己写的中文提示直接显示
        text.any { it in '\u4e00'..'\u9fff' } -> text
        source == "YouTube" -> "YouTube 访问失败，$proxy"
        else -> "出错了，可以重试；详情见日志"
    }
}

internal fun Modifier.closeOnEscape(close: () -> Unit) = onPreviewKeyEvent {
    if (it.key == Key.Escape && it.type == KeyEventType.KeyDown) { close(); true } else false
}

/** 搜索结果缩略图：缩小后缓存，最多 48 张，避免占内存。 */
private object Thumbs {
    private val cache = object : LinkedHashMap<String, ImageBitmap>(64, .75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?) = size > 48
    }
    private val pool = Executors.newFixedThreadPool(2) { Thread(it, "salt-pv-thumb").apply { isDaemon = true } }

    fun get(url: String) = synchronized(cache) { cache[url] }

    fun load(url: String, done: (ImageBitmap) -> Unit) = pool.execute {
        runCatching {
            val stream = if ("ytimg.com" in url) YouTube.connect(url)
            else Online.open(url, if ("hdslib" in url) "https://www.bilibili.com/" else "https://music.163.com/").inputStream
            val bytes = stream.use { it.readNBytes(4 shl 20) }
            val full = org.jetbrains.skia.Image.makeFromEncoded(bytes)
            val small = org.jetbrains.skia.Surface.makeRasterN32Premul(192, 108)
            val scale = maxOf(192f / full.width, 108f / full.height)
            val w = full.width * scale
            val h = full.height * scale
            small.canvas.drawImageRect(full, org.jetbrains.skia.Rect.makeXYWH((192 - w) / 2, (108 - h) / 2, w, h))
            val image = small.makeImageSnapshot().toComposeImageBitmap()
            synchronized(cache) { cache[url] = image }
            full.close(); small.close()
            done(image)
        }.onFailure { Log.detail("缩略图读取失败 ${it.message}") }
    }
}

@Composable
internal fun Thumbnail(url: String) {
    var image by remember(url) { mutableStateOf(Thumbs.get(url)) }
    LaunchedEffect(url) { if (image == null && url.isNotEmpty()) Thumbs.load(url) { image = it } }
    Box(Modifier.size(96.dp, 54.dp).clip(RoundedCornerShape(8.dp)).background(SaltTheme.colors.text.copy(alpha = .08f))) {
        image?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    }
}

/** 官方滑块不对外开放，这里按同样的配色实现。点按或拖动，松手时生效。 */
@Composable
internal fun SaltStyleSlider(value: Float, range: ClosedFloatingPointRange<Float>, change: (Float) -> Unit, done: (Float) -> Unit) {
    val accent = SaltTheme.colors.highlight
    val track = SaltTheme.colors.text.copy(alpha = .12f)
    val onChange by rememberUpdatedState(change)
    val onDone by rememberUpdatedState(done)
    Canvas(Modifier.fillMaxWidth().height(28.dp).pointerInput(range) {
        awaitPointerEventScope {
            val pad = 9.dp.toPx()
            fun at(x: Float) = range.start + ((x - pad) / (size.width - pad * 2)).coerceIn(0f, 1f) * (range.endInclusive - range.start)
            while (true) {
                var event = awaitPointerEvent()
                if (event.type != PointerEventType.Press) continue
                var latest = at(event.changes.first().position.x)
                onChange(latest)
                while (event.changes.any { it.pressed }) {
                    event.changes.forEach { it.consume() }
                    event = awaitPointerEvent()
                    latest = at(event.changes.first().position.x)
                    onChange(latest)
                }
                onDone(latest)
            }
        }
    }) {
        val pad = 9.dp.toPx()
        val x = pad + (value - range.start) / (range.endInclusive - range.start) * (size.width - pad * 2)
        val y = size.height / 2
        drawLine(track, Offset(pad, y), Offset(size.width - pad, y), 4.dp.toPx(), StrokeCap.Round)
        drawLine(accent, Offset(size.width / 2, y), Offset(x, y), 4.dp.toPx(), StrokeCap.Round)
        drawCircle(accent, 9.dp.toPx(), Offset(x, y))
        drawCircle(Color.White, 4.dp.toPx(), Offset(x, y))
    }
}
