package io.saltpv

import androidx.compose.animation.*
import androidx.compose.animation.core.FastOutSlowInEasing
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import kotlinx.coroutines.delay
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import com.moriafly.salt.ui.SaltTheme
import com.moriafly.salt.ui.Switcher
import com.moriafly.salt.ui.Button
import com.moriafly.salt.ui.ButtonAppearance
import com.moriafly.salt.ui.ControlSize
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.*
import com.xuncorp.spw.workshop.api.*
import com.xuncorp.spw.workshop.api.hook.ComposableHook
import com.xuncorp.spw.workshop.api.hook.HookHandle
import com.xuncorp.spw.workshop.api.hook.UiHookCall
import java.io.File

private val Bounce = spring<Float>(dampingRatio = .68f, stiffness = 420f)
private val Bounce2 = spring<IntSize>(dampingRatio = .7f, stiffness = 420f)
private val Accent: Color @Composable get() = SaltTheme.colors.highlight
private var manager by mutableStateOf(false)
private val Card: Color @Composable get() = SaltTheme.colors.background
private val Soft: Color @Composable get() = SaltTheme.colors.text.copy(alpha = .07f)
private val Dim: Color @Composable get() = SaltTheme.colors.subText
private val Main: Color @Composable get() = SaltTheme.colors.text

@Composable
private fun Label(text: String, size: Int = 14, color: Color = Color.Unspecified, modifier: Modifier = Modifier, lines: Int = 3,
    bold: Boolean = false) = BasicText(text, modifier,
    SaltTheme.textStyles.main.copy(color = if (color == Color.Unspecified) Main else color, fontSize = size.sp,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal, lineHeight = (size * 1.4f).sp),
    maxLines = lines, overflow = TextOverflow.Ellipsis)

@Composable
private fun Pill(text: String, selected: Boolean = false, modifier: Modifier = Modifier, click: () -> Unit) =
    Button(onClick = click, text = text, modifier = modifier,
        appearance = if (selected) ButtonAppearance.Filled else ButtonAppearance.Subtle, size = ControlSize.Small)

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Soft).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Label(title, 14, bold = true)
        content()
    }

@Composable
private fun Icon(size: Int = 22, box: Int = 40, click: () -> Unit, draw: DrawScope.() -> Unit) =
    Box(Modifier.size(box.dp).clip(CircleShape).clickable(interactionSource = null, indication = null, onClick = click),
        contentAlignment = Alignment.Center) { Canvas(Modifier.size(size.dp), draw) }

private fun DrawScope.line(x1: Float, y1: Float, x2: Float, y2: Float, color: Color = Color.White) =
    drawLine(color, Offset(x1 * size.width, y1 * size.height), Offset(x2 * size.width, y2 * size.height), 1.8.dp.toPx(), StrokeCap.Round)

private fun DrawScope.triangle(x1: Float, x2: Float) = drawPath(Path().apply {
    moveTo(x1 * size.width, .2f * size.height); lineTo(x2 * size.width, .5f * size.height)
    lineTo(x1 * size.width, .8f * size.height); close()
}, Color.White)

private fun DrawScope.frame(x: Float, y: Float, w: Float, h: Float, color: Color = Color.White) = drawRoundRect(color,
    Offset(x * size.width, y * size.height), Size(w * size.width, h * size.height), CornerRadius(3.dp.toPx()),
    style = Stroke(1.7.dp.toPx()))

@Composable
private fun Field(value: String, hint: String, modifier: Modifier, change: (String) -> Unit) =
    Box(modifier.background(Soft, RoundedCornerShape(10.dp)).border(1.dp, Main.copy(alpha = .12f), RoundedCornerShape(10.dp))
        .padding(horizontal = 12.dp, vertical = 9.dp)) {
        if (value.isEmpty()) Label(hint, 13, Dim, lines = 1)
        BasicTextField(value, change, Modifier.fillMaxWidth(), singleLine = true,
            textStyle = TextStyle(Main, 13.sp), cursorBrush = SolidColor(Accent))
    }

private fun clockText(seconds: Double) = seconds.toInt().coerceAtLeast(0).let { "%02d:%02d".format(it / 60, it % 60) }

private var picking = false

private fun pickFile() {
    val song = Video.song ?: return
    if (picking) return
    picking = true
    Thread {
        val path = HostBridge.chooseVideo()
        picking = false
        if (path != null && Video.song?.path == song.path) Video.choose("file:$path", File(path).name)
    }.apply { isDaemon = true }.start()
}

private class Glow : AutoCloseable {
    private val small = org.jetbrains.skia.Surface.makeRasterN32Premul(48, 27)
    private val soft = org.jetbrains.skia.Paint().apply {
        imageFilter = org.jetbrains.skia.ImageFilter.makeBlur(1.6f, 1.6f, org.jetbrains.skia.FilterTileMode.CLAMP)
    }

    fun of(image: org.jetbrains.skia.Image): org.jetbrains.skia.Image {
        small.canvas.drawImageRect(image, org.jetbrains.skia.Rect.makeWH(image.width.toFloat(), image.height.toFloat()),
            org.jetbrains.skia.Rect.makeXYWH(-3f, -2f, 54f, 31f), org.jetbrains.skia.SamplingMode.LINEAR, soft, true)
        return small.makeImageSnapshot()
    }

    override fun close() = small.close()
}

private fun DrawScope.movie(image: org.jetbrains.skia.Image, glow: Glow) {
    val x = size.width / image.width
    val y = size.height / image.height
    val scale = if (Video.fill) maxOf(x, y) else minOf(x, y)
    if (Video.blur && !Video.fill && kotlin.math.abs(x - y) > 0.01f) glow.of(image).use { tiny ->
        drawContext.canvas.skiaCanvas.drawImageRect(tiny, org.jetbrains.skia.Rect.makeWH(48f, 27f),
            org.jetbrains.skia.Rect.makeWH(size.width, size.height), org.jetbrains.skia.SamplingMode.MITCHELL, null, true)
        drawRect(Color(0x59000000))
    }
    val w = image.width * scale
    val h = image.height * scale
    drawContext.canvas.skiaCanvas.drawImageRect(image,
        org.jetbrains.skia.Rect.makeWH(image.width.toFloat(), image.height.toFloat()),
        org.jetbrains.skia.Rect.makeXYWH((size.width - w) / 2, (size.height - h) / 2, w, h),
        org.jetbrains.skia.SamplingMode.LINEAR, null, true)
}

@Composable
private fun Picture(renderer: Any) {
    val window = LocalWindow.current
    var revision by remember(renderer) { mutableStateOf(0L) }
    val surface = remember(renderer, window) { Video.surface(renderer, window) { Ui.run { revision++ } } }
    DisposableEffect(surface) { onDispose { Video.dispose(surface) } }
    val glow = remember { Glow() }
    DisposableEffect(glow) { onDispose { Ui.run { glow.close() } } }
    Canvas(Modifier.fillMaxSize()) {
        revision
        val positioned = Video.positioned
        val cap = if (Video.limit > 0 && size.height > Video.limit) Video.limit / size.height else 1f
        val image = surface?.frame((size.width * cap).toInt(), (size.height * cap).toInt()) ?: return@Canvas
        Video.last = image
        if (positioned && !Video.ready) Ui.run { Video.ready = true }
        movie(image, glow)
    }
}

/** 下载进度：切歌或换版本时也能看到。 */
@Composable
private fun DownloadBar() {
    val id = Video.waiting ?: return
    val job = Downloads.jobs[id] ?: return
    var open by remember(id) { mutableStateOf(false) }
    val expanded = open || job.error != null
    Column(Modifier.clip(RoundedCornerShape(24.dp)).background(Card)
        .clickable { open = !open }.padding(horizontal = 16.dp, vertical = 10.dp).width(if (expanded) 290.dp else 150.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Label(if (job.error != null) "下载中断：${job.error}" else "下载中 ${job.percent}%", 13, lines = 2)
        Box(Modifier.fillMaxWidth().height(4.dp).background(Soft, CircleShape)) {
            Box(Modifier.fillMaxWidth(job.percent / 100f).fillMaxHeight().background(Accent, CircleShape))
        }
        if (expanded) {
            Label("%.1f MB".format(job.done / 1048576.0) + "，切歌或退出 PV 后继续下载", 11, Dim)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (job.error != null) Pill("从断点继续", true) { Video.retry() }
                Pill("取消并删除") { Downloads.cancel(id); Video.waiting = null }
            }
        }
    }
}

private fun enabledSources() = listOf("B站" to "bili", "网易云" to "netease").filter { config().get(it.second, true) }.map { it.first } +
    listOfNotNull("YouTube".takeIf { config().get("youtube", false) })

/** 下载列表：可播放、多选删除。 */
@Composable
private fun Library_(manage: Boolean) {
    Downloads.revision
    var picked by remember { mutableStateOf(setOf<File>()) }
    val song = Video.song
    val files = remember(Downloads.revision, song?.id) {
        if (manage) Downloads.files() else song?.let { Downloads.filesFor(it.path, it.title) }.orEmpty()
    }
    val total = files.sumOf { it.first.length() }
    var query by remember { mutableStateOf("") }
    var order by remember { mutableStateOf("最近") }
    var page by remember(query, order) { mutableStateOf(0) }
    Label((if (manage) "全部下载：" else "这首歌：") + "${files.size} 个下载，占用 " + "%.2f GB".format(total / 1073741824.0), 13, bold = true)
    if (!manage && song != null) {
        val outside = remember(song.id, Video.playingName) {
            Library.get("bind", song)?.takeIf { it.startsWith("file:") }?.let { File(it.removePrefix("file:")) }?.takeIf { it.isFile && it.parentFile != Downloads.cache }
        }
        if (outside != null) Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Soft).padding(10.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Label("你从电脑里选的", 11, Accent)
                Label(outside.name, 12, lines = 2)
            }
            Pill("播放") { Video.choose("file:" + outside.path, outside.name) }
        }
    }
    if (files.isEmpty()) {
        Label(if (manage) "还没有下载过视频" else "这首歌还没有下载过视频", 12, Dim)
        return
    }
    if (manage) {
        Field(query, "按名称查找", Modifier.fillMaxWidth()) { query = it }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (name in listOf("最近", "最大", "名称")) Pill(name, order == name) { order = name }
        }
    }
    val matched = files.filter { it.second.contains(query.trim(), true) }.let { list ->
        when (order) { "最大" -> list.sortedByDescending { it.first.length() }; "名称" -> list.sortedBy { it.second }; else -> list }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val all = matched.map { it.first }.toSet()
        Pill(if (picked.containsAll(all)) "取消全选" else "全选") { picked = if (picked.containsAll(all)) picked - all else picked + all }
        if (picked.isNotEmpty()) Pill("删除所选 (${picked.size})", true) { Video.delete(picked); picked = emptySet() }
    }
    val pages = ((matched.size + 7) / 8).coerceAtLeast(1)
    val current = page.coerceAtMost(pages - 1)
    for ((video, name) in matched.drop(current * 8).take(8)) Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
        .background(Soft).clickable { picked = if (video in picked) picked - video else picked + video }.padding(10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(14.dp).clip(RoundedCornerShape(4.dp)).background(if (video in picked) Accent else Main.copy(alpha = .25f)))
        Column(Modifier.weight(1f)) {
            Label(name, 12, lines = 2)
            Label("%.0f MB".format(video.length() / 1048576.0), 11, Dim, lines = 1)
        }
        if (!manage) Pill("播放") { Video.choose("file:" + video.path, name) }
    }
    if (pages > 1) Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        if (current > 0) Pill("上一页") { page = current - 1 }
        Label("${current + 1} / $pages", 12, Dim)
        if (current < pages - 1) Pill("下一页") { page = current + 1 }
    }
}

@Composable
private fun SongRow(path: String, title: String, close: () -> Unit) {
    val id = remember(path) { Library.value("id", path) ?: path }
    var cover by remember(path) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(path) {
        HostBridge.cover(id) { bytes ->
            if (bytes != null) runCatching { cover = org.jetbrains.skia.Image.makeFromEncoded(bytes).toComposeImageBitmap() }
        }
    }
    val bound = remember(path) { Library.value("bind", path) }
    val kind = when {
        bound == null -> "未选视频"
        bound.startsWith("file:") && File(bound.removePrefix("file:")).parentFile != Downloads.cache -> "本地手动"
        else -> "在线下载"
    }
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Soft).padding(8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)).background(Soft)) {
            cover?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        }
        Column(Modifier.weight(1f)) {
            Label(title, 13, lines = 1)
            Label(kind, 11, if (kind == "本地手动") Accent else Dim, lines = 1)
        }
        Pill("播放", true) {
            manager = false
            HostBridge.play(path, Library.value("name", path) ?: title.substringBeforeLast(" - "),
                Library.value("artist", path) ?: title.substringAfterLast(" - ", ""))
        }
        Pill("关闭") { close() }
    }
}

@Composable
private fun Manager() {
    var version by remember { mutableStateOf(0) }
    var limit by remember { mutableStateOf(Downloads.limitGb()) }
    val songs = remember(version) { Library.enabled() }
    var find by remember { mutableStateOf("") }
    var songPage by remember(find) { mutableStateOf(0) }
    Downloads.revision
    val count = remember(Downloads.revision) { Downloads.files().size }
    var tab by remember { mutableStateOf("下载的视频") }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (name in listOf("下载的视频", "开启的歌曲", "存储")) {
            val extra = when (name) { "下载的视频" -> " $count"; "开启的歌曲" -> " ${songs.size}"; else -> "" }
            Pill(name + extra, tab == name) { tab = name }
        }
    }
    if (tab == "存储") {
        Label("缓存上限（超出后删除最久没看的）", 13, bold = true)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (gb in listOf(2, 5, 10, 20, 0)) Pill(if (gb == 0) "不限" else "${gb}G", limit == gb) {
                limit = gb; Video.setting("maxGb", gb.toString()); Downloads.trim()
            }
        }
        Label("日志", 13, bold = true)
        var level by remember { mutableStateOf(Log.level) }
        Choice(listOf(0 to "关闭", 1 to "基础", 2 to "详细"), level) { level = it; Log.level = it; Video.setting("log", it.toString()) }
        Pill("打开日志文件夹") { PvPlugin.openLogs() }
        Label("缓存位置", 13, bold = true)
        Label(Downloads.cache.path, 12, Dim)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("打开缓存文件夹") { PvPlugin.openCache() }
            if (YouTube.installed) Pill("删除 YouTube 组件") { YouTube.remove() }
        }
    }
    if (tab == "下载的视频")     Library_(true)
    if (tab != "开启的歌曲") return
    Label("开启了 PV 的歌曲：${songs.size} 首", 13, bold = true)
    Field(find, "按歌名查找", Modifier.fillMaxWidth()) { find = it }
    val matched = songs.filter { it.second.contains(find.trim(), true) }
    val pages = ((matched.size + 7) / 8).coerceAtLeast(1)
    val current = songPage.coerceAtMost(pages - 1)
    if (songs.size > 1) Pill("全部关闭") { songs.forEach { Library.disable(it.first) }; Video.on = false; version++ }
    for ((path, title) in matched.drop(current * 8).take(8)) SongRow(path, title) {
        Library.disable(path); if (Video.song?.path == path) Video.on = false; version++
    }
    if (pages > 1) Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        if (current > 0) Pill("上一页") { songPage = current - 1 }
        Label("${current + 1} / $pages", 12, Dim)
        if (current < pages - 1) Pill("下一页") { songPage = current + 1 }
    }
}

@Composable
private fun Versions() {
    val song = Video.song ?: return
    var words by remember(song.id) { mutableStateOf("${song.title} ${song.artist}") }
    var source by remember { mutableStateOf(enabledSources().firstOrNull() ?: "B站") }
    var page by remember(song.id) { mutableStateOf(1) }
    var bv by remember(song.id) { mutableStateOf("") }
    var warning by remember(song.id) { mutableStateOf("") }
    fun go(to: Int) {
        if (source !in enabledSources()) source = enabledSources().firstOrNull() ?: return
        page = to; Video.search(source, words, to)
    }

    Label("正在用：" + Video.playingName.ifEmpty { "无" }, 12, Dim)
    if (Video.info.isNotEmpty()) Label(Video.info, 12, Accent)
    Video.picking?.let { (key, name) ->
        Column(Modifier.fillMaxWidth().background(Soft, RoundedCornerShape(12.dp)).padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Label("选清晰度后开始下载", 13, bold = true)
            Label(name, 11, Dim, lines = 2)
            for (v in Video.variants) {
                val done = Downloads.ready(key, v.tag) != null
                Pill(v.label + if (done) " · 已下载" else "", done, Modifier.fillMaxWidth()) { Video.pick(v) }
            }
            if (Video.pickError.isNotEmpty()) {
                Label(Video.pickError, 12, SaltTheme.colors.error)
                Pill("重试", true) { Video.ask(key, name) }
            }
            else if (Video.variants.isEmpty()) Label("正在读取可用清晰度…", 12, Dim)
            else Label("更高清晰度需要登录或会员账号", 11, Dim)
            Pill("取消") { Video.picking = null }
        }
    }
    Video.song?.let { current ->
        val bound = Library.get("bind", current)
        if (bound != null && !bound.startsWith("file:") && Video.picking == null)
            Pill("换清晰度重新下载") { Video.ask(bound, Video.playingName) }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Pill("取消选择") { Video.automatic() }
        Pill("选电脑里的视频") { pickFile() }
    }
    Label("粘贴视频链接（B站链接或 BV 号，YouTube 链接）", 13, bold = true)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Field(bv, "BV…", Modifier.weight(1f)) { bv = it; warning = "" }
        Pill("使用", true) {
            val youtube = YouTube.parse(bv)
            val key = youtube ?: Online.parseBv(bv)
            when {
                key == null -> warning = "没认出这个链接"
                youtube != null && !config().get("youtube", false) -> warning = "请先在模组配置里开启 YouTube"
                youtube != null && !YouTube.installed -> { source = "YouTube"; warning = "请先在下面安装 YouTube 组件" }
                else -> Video.choose(key, (if (youtube != null) "YouTube · " else "B站 · ") + key.split(":")[1])
            }
        }
    }
    if (warning.isNotEmpty()) Label(warning, 12, Color(0xffff8a80))
    Label("搜索", 13, bold = true)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (name in enabledSources()) Pill(name, source == name) {
            source = name; page = 1
            if (name != "YouTube" || YouTube.installed) Video.search(name, words, 1)
        }
    }
    if (source == "YouTube") {
        Label("使用 YouTube 前请先开启代理。", 12, Color(0xffffcc80))
        if (!YouTube.installed) {
            Label("首次使用需下载 yt-dlp 和 deno 两个开源组件（来自 GitHub，约 60MB 以上）。", 11, Dim)
            Pill("下载组件", true) { YouTube.install() }
        }
        if (YouTube.installing.isNotEmpty()) Label(YouTube.installing, 12)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Field(words, "歌名 歌手", Modifier.weight(1f)) { words = it }
        Pill("搜索", true) { go(1) }
    }
    if (Video.searching) Label("正在搜索…", 13, Dim)
    else {
        for (c in Video.results.filter { it.source in enabledSources() }) Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .background(Soft).clickable { Video.choose(c.key, c.source + " · " + c.name) }.padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Thumbnail(c.cover)
            Column(Modifier.weight(1f)) {
                Label(c.name, 12, lines = 2)
                Label(c.artist + if (c.seconds > 0) " · " + clockText(c.seconds.toDouble()) else "", 11, Dim, lines = 1)
            }
        }
        if (Video.searchError.isNotEmpty()) Label(Video.searchError, 12, Dim)
        if (Video.searchError.startsWith("搜索失败")) Pill("重试", true) { Video.retrySearch() }
        if (Video.results.isNotEmpty() || page > 1) Row(horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically) {
            if (page > 1) Pill("上一页") { go(page - 1) }
            Label("第 $page 页", 12, Dim)
            if (Video.results.isNotEmpty()) Pill("下一页") { go(page + 1) }
        }
    }
}

/** 读取 Salt 当前歌曲的歌词，叠加在 MV 上。 */
@Composable
private fun Toggle(text: String, on: Boolean, click: () -> Unit) =
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Soft).clickable(onClick = click).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Label(text, 13, modifier = Modifier.weight(1f))
        Switcher(on, { click() }, Modifier)
    }

@Composable
private fun <T> Choice(values: List<Pair<T, String>>, selected: T, pick: (T) -> Unit) =
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for ((value, name) in values) Pill(name, value == selected) { pick(value) }
    }

@Composable
private fun LyricSettings() {
    var available by remember { mutableStateOf(Triple(false, false, false)) }
    LaunchedEffect(Video.song?.id) { while (true) { available = HostBridge.available(); delay(1000) } }
    val (lines, translated, roman) = available
    if (!lines) {
        Label("这首歌没有歌词。", 13, Dim)
        return
    }
    Toggle("在 PV 上显示歌词（本曲）", Video.lyric) { Video.toggleLyric() }
    if (!Video.lyric) {
        Label("开启后可以用鼠标把歌词拖到任意位置。", 11, Dim)
        return
    }
    val style = LyricStyle
    Label("样式", 13, bold = true)
    Choice(listOf("卡片" to "卡片", "弹幕" to "弹幕"), style.style) { style.choose(it) }
    Label("显示内容与顺序", 13, bold = true)
    if (!translated) Label("这首歌没有翻译。", 11, Dim)
    if (!roman) Label("这首歌没有罗马音。", 11, Dim)
    val usable = style.order.filter { it == MAIN || (it == TRANS && translated) || (it == ROMA && roman) }
    for ((index, name) in usable.withIndex()) Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Soft)
        .padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Label(name, 13, modifier = Modifier.weight(1f))
        if (index > 0) Pill("↑") { style.move(name, -1) }
        if (index < usable.size - 1) Pill("↓") { style.move(name, 1) }
        Switcher(name in style.shown, { style.shown = if (name in style.shown) style.shown - name else style.shown + name; style.save() }, Modifier)
    }
    Toggle("背景", style.background) { style.background = !style.background; style.save() }
    if (style.background) Choice(listOf(0.25f to "浅", 0.45f to "中", 0.7f to "深"), style.opacity) { style.opacity = it; style.save() }
    Label("动效", 13, bold = true)
    Choice(listOf("淡入" to "淡入", "上浮" to "上浮", "无" to "无"), style.motion) { style.motion = it; style.save() }
    Label("字号", 13, bold = true)
    Choice(listOf(18 to "小", 24 to "中", 32 to "大", 42 to "特大"), style.size) { style.size = it; style.save() }
    Label("颜色", 13, bold = true)
    Choice(style.colors.keys.map { it to it }, style.color) { style.color = it; style.save() }
    Toggle("锁定位置", style.locked) { style.locked = !style.locked; style.save() }
    Pill("位置复原") { style.choose(style.style) }
    Label(if (style.locked) "位置已锁定。" else "直接用鼠标拖动歌词调整位置，调好后打开锁定。", 11, Dim)
}

@Composable
private fun Playback() {
    Toggle("自动隐藏控制栏", Video.autoHide) { Video.autoHide = !Video.autoHide; Video.setting("autoHide", Video.autoHide) }
    if (Video.autoHide) {
        Label("打开歌曲页 3 秒后，按钮在鼠标移开时自动淡出（Salt 原生效果）。", 11, Dim)
    }
    Toggle("切到其他软件时暂停画面", Video.blurPause) { Video.blurPause = !Video.blurPause; Video.setting("blurPause", Video.blurPause) }
    Label("最小化、收起播放页时总会自动暂停。", 11, Dim)
    Label("PV 比歌短时", 13, bold = true)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for ((value, name) in listOf("hold" to "停在最后", "page" to "回到歌词页"))
            Pill(name, Video.after == value) { Video.after = value; Video.setting("after", value) }
    }
}

@Composable
private fun Adjust() {
    var text by remember(Video.offset) { mutableStateOf(Video.offset.toString()) }
    var drag by remember(Video.offset) { mutableStateOf(Video.offset.toFloat()) }
    Section("同步（只对这首歌）") {
        Label("画面比歌慢就往右拖，快就往左拖。当前 " + "%+.1f 秒".format(drag), 12, Dim)
        SaltStyleSlider(drag.coerceIn(-15f, 15f), -15f..15f, { drag = Math.round(it * 10) / 10f }) { Video.shift((Math.round(it * 10) / 10.0)) }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Pill("-0.1") { Video.shift(Video.offset - 0.1) }
            Pill("+0.1") { Video.shift(Video.offset + 0.1) }
            Pill("归零") { Video.shift(0.0) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Field(text, "超过 15 秒在这里填", Modifier.weight(1f)) { text = it }
            Pill("应用", true) { text.trim().toDoubleOrNull()?.let { Video.shift(it) } }
        }
    }
    Section("画面") {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Pill("完整显示", !Video.fill) { Video.fill = false; Video.setting("fill", false) }
            Pill("铺满屏幕", Video.fill) { Video.fill = true; Video.setting("fill", true) }
        }
        Toggle("动态模糊背景", Video.blur) { Video.blur = !Video.blur; Video.setting("blur", Video.blur) }
        Label("渲染上限（电脑吃力时调低）", 12, Dim)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for ((value, name) in listOf(0 to "原生", 1440 to "最高2K", 1080 to "最高1080P"))
                Pill(name, Video.limit == value) { Video.applyLimit(value) }
        }
    }
    Section("播放") { Playback() }
}

@Composable
private fun Accounts() {
    Account.revision
    for ((site, name) in listOf("bili" to "哔哩哔哩", "netease" to "网易云音乐")) {
        val logged = Account.cookie(site).isNotEmpty()
        Row(Modifier.fillMaxWidth().background(Soft, RoundedCornerShape(12.dp)).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Label(name, 14, bold = true)
                Label(if (logged) "已登录" else "未登录", 11, if (logged) Accent else Dim)
            }
            Pill(if (logged) "退出" else "扫码登录", !logged) { if (logged) Account.logout(site) else Account.scan(site) }
        }
    }
    val code = Account.qr
    if (code != null) Box(Modifier.size(200.dp).background(Color.White, RoundedCornerShape(12.dp)).padding(14.dp)) {
        Canvas(Modifier.fillMaxSize()) {
            val cell = size.width / code.size
            for (y in 0 until code.size) for (x in 0 until code.size)
                if (code.getModule(x, y)) drawRect(Color.Black, Offset(x * cell, y * cell), Size(cell + .5f, cell + .5f))
        }
    }
    if (Account.hint.isNotEmpty()) Label(Account.hint, 12)
    Label("不登录也能用。登录信息加密保存在本机。", 11, Dim)
}

@Composable
private fun Drawer(modifier: Modifier, close: () -> Unit) {
    var tab by remember { mutableStateOf("换个版本") }
    Column(modifier.width(400.dp).background(Card, RoundedCornerShape(18.dp))
        .clickable(interactionSource = null, indication = null) {}.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (name in listOf("换个版本", "调整", "歌词", "本曲下载")) Pill(name, tab == name) { tab = name }
            Spacer(Modifier.weight(1f))
            val ink = Main
            Icon(14, 28, close) { line(.1f, .1f, .9f, .9f, ink); line(.9f, .1f, .1f, .9f, ink) }
        }
        DownloadBar()
        key(tab) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when (tab) {
                    "换个版本" -> Versions()
                    "调整" -> Adjust()
                    "歌词" -> LyricSettings()
                    else -> Library_(false)
                }
            }
        }
    }
}

/** 宿主原始组件。 */
private object Original {
    private val theme by lazy {
        Host.type("com.moriafly.salt.ui.SaltThemeKt").getMethod("ChangeSaltThemeIsDark", java.lang.Boolean.TYPE,
            Host.type("kotlin.jvm.functions.Function2"), Composer::class.java, Integer.TYPE)
    }
    private val shared by lazy {
        Host.type("androidx.compose.animation.SharedTransitionScopeKt").getMethod("SharedTransitionLayout",
            Modifier::class.java, Host.type("kotlin.jvm.functions.Function3"), Composer::class.java, Integer.TYPE, Integer.TYPE)
    }
    fun theme(call: UiHookCall, composer: Composer) {
        theme.invoke(null, call.getArgument(0), call.getArgument(1), composer, 0)
    }
    fun cover(modifier: Modifier, call: UiHookCall, composer: Composer) {
        shared.invoke(null, modifier, call.getArgument(1), composer, 0, 0)
    }
}

/** 播放页：首帧就绪后 MV 淡入；收起页面时立即淡出。 */
private class Screen : ComposableHook() {
    @Composable
    override fun Content(call: UiHookCall) {
        val still = Video.still
        val visible = Video.on && !Video.ended && (Video.ready || (Video.expecting && still != null)) &&
            Host.expanded(Host.sheet.current)
        val alpha by animateFloatAsState(if (visible) 1f else 0f, tween(if (visible) 350 else if (Video.ended) 1100 else 180))
        SideEffect { Video.fade = alpha; Video.shown = alpha > 0f }
        Box(Modifier.fillMaxSize(), propagateMinConstraints = true) {
            // PV 盖满后不再绘制歌词页
            Box(Modifier.graphicsLayer { this.alpha = if (Video.fade >= 1f) 0f else 1f }, propagateMinConstraints = true) {
                Original.theme(call, currentComposer)
            }
            val renderer = Video.player
            if ((renderer != null || still != null) && (Video.on || alpha > 0f)) Box((if (Host.expanded(Host.sheet.current)) Video.source else Modifier).then(Modifier.fillMaxSize())
                .graphicsLayer { this.alpha = maxOf(alpha, 0.004f) }.clipToBounds().background(Color.Black)
                ) {
                val area = LocalWindowInfo.current.containerSize
                // 窗口明显变大后按新尺寸重新取帧
                var grown by remember { mutableStateOf(area) }
                LaunchedEffect(area) {
                    delay(800)
                    if (area.width > grown.width * 1.25f || area.height > grown.height * 1.25f) grown = area
                }
                if (renderer != null) key(renderer, grown, Video.fill) { Picture(renderer) }
                val cover by animateFloatAsState(if (Video.ready) 0f else 1f, tween(420))
                if (still != null && cover > 0f) Canvas(Modifier.fillMaxSize().graphicsLayer { this.alpha = cover }) {
                    if (still.isClosed) return@Canvas
                    val x = size.width / still.width
                    val y = size.height / still.height
                    val scale = if (Video.fill) maxOf(x, y) else minOf(x, y)
                    val w = still.width * scale
                    val h = still.height * scale
                    drawRect(Color.Black)
                    drawContext.canvas.skiaCanvas.drawImageRect(still,
                        org.jetbrains.skia.Rect.makeXYWH((size.width - w) / 2, (size.height - h) / 2, w, h))
                }
                Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().height(84.dp)
                    .background(Brush.verticalGradient(listOf(Color(0xb8000000), Color.Transparent))))
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(130.dp)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xa6000000)))))
            }
        }
    }
}

/** 胶囊播放条的毛玻璃能取到 PV 画面。 */
private class Capture : ComposableHook() {
    @Composable
    override fun Content(call: UiHookCall) {
        val value = call.getArgument(3) as? Modifier ?: return
        SideEffect { if (Video.source !== value) Video.source = value }
    }
}

private object MvPainter : Painter() {
    override val intrinsicSize = Size(48f, 48f)
    override fun DrawScope.onDraw() {
        frame(.06f, .17f, .88f, .66f, Color.White)
        drawPath(Path().apply {
            moveTo(size.width * .4f, size.height * .35f); lineTo(size.width * .65f, size.height * .5f)
            lineTo(size.width * .4f, size.height * .65f); close()
        }, Color.White)
    }
}

/** 在 Salt 的整排按钮末尾加 MV，用 Salt 自己的按钮组件，悬停动效一致。 */
private class Buttons : ComposableHook() {
    private val row by lazy {
        Host.type("com.xuncorp.voxzen.ui.player.mini.\u052c")
            .getMethod("\u037f", Modifier::class.java, Composer::class.java, Integer.TYPE, Integer.TYPE)
    }
    private val button by lazy {
        Host.type("com.xuncorp.voxzen.ui.component.\u0528").declaredMethods
            .first { it.name == "\u037f" && it.parameterCount == 15 }.apply { isAccessible = true }
    }

    @Composable
    override fun Content(call: UiHookCall) {
        val original = call.getArgument(0) as? Modifier
        val expanded = Host.expanded(Host.sheet.current)
        // 迷你播放条上完全按原样
        if (!expanded) {
            row.invoke(null, original, currentComposer, 0, if (original == null) 1 else 0)
            return
        }
        val modifier = original ?: Modifier
        Row(modifier, verticalAlignment = Alignment.CenterVertically) {
            // 左侧留同样的空位，播放键保持居中
            if (expanded) Spacer(Modifier.width(48.dp))
            row.invoke(null, Modifier, currentComposer, 0, 0)
            val appear by animateFloatAsState(if (expanded) 1f else 0f, tween(260))
            if (expanded) {
              Box(Modifier.width(48.dp).graphicsLayer { alpha = appear; scaleX = .7f + .3f * appear; scaleY = .7f + .3f * appear },
                  contentAlignment = Alignment.Center) {
                val click: () -> Unit = { Video.toggle() }
                val tint = if (Video.on) Accent else Color.White
                // 掩码：除点击、图标、说明、颜色外，其余用按钮默认值
                val defaults = (3..9).sumOf { 1 shl it }
                button.invoke(null, click, MvPainter, "PV", null, null, false, false, null, null, 0f, tint.value.toLong(),
                    currentComposer, 0, 0, defaults)
              }
            }
        }
    }
}

/** MV 出现时让浮动封面跟着淡出；不移除组件，避免反复开关时封面弹跳。 */
private class Cover : ComposableHook() {
    @Composable
    override fun Content(call: UiHookCall) {
        if (Video.on && !Video.ended && (Video.ready || Video.still != null) && Host.expanded(Host.sheet.current)) return
        Original.cover(call.getArgument(0) as? Modifier ?: Modifier, call, currentComposer)
    }
}

/** 弹出层统一的淡入上移动画。 */
@Composable
private fun Appear(content: @Composable () -> Unit) {
    val state = remember { MutableTransitionState(false) }.apply { targetState = true }
    AnimatedVisibility(state, enter = fadeIn(tween(200)) + scaleIn(tween(220), .92f)) { content() }
}

private class At(val x: (IntSize) -> Int, val y: (IntSize) -> Int) : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection,
        popupContentSize: IntSize) = IntOffset(x(windowSize), y(windowSize))
}

private class Layer : ComposableHook() {
    @Composable
    override fun Content(call: UiHookCall) {
        val density = LocalDensity.current
        val window = LocalWindowInfo.current.containerSize
        fun px(value: Int) = with(density) { value.dp.roundToPx() }
        val expanded = Host.expanded(Host.sheet.current)
        SideEffect { Video.expanded = expanded }

        // 从模组配置页打开的账号卡片
        if (Account.panel) Popup(popupPositionProvider = At({ (it.width - px(360)) / 2 }, { px(80) }),
            properties = PopupProperties(focusable = true), onDismissRequest = { Account.panel = false; Account.stopScan() }) {
            Column(Modifier.width(360.dp).background(Card, RoundedCornerShape(24.dp)).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Label("账号登录", 18, bold = true)
                Accounts()
                Pill("完成", true, Modifier.fillMaxWidth()) { Account.panel = false; Account.stopScan() }
            }
        }
        if (manager) Popup(popupPositionProvider = At({ 0 }, { 0 }),
            properties = PopupProperties(focusable = true), onDismissRequest = { manager = false }) {
            Box(Modifier.size(with(density) { window.width.toDp() }, with(density) { window.height.toDp() })
                .background(Color(0x99000000)).clickable(interactionSource = null, indication = null) { manager = false }
                .closeOnEscape { manager = false },
                contentAlignment = Alignment.Center) {
            val height = with(density) { (window.height - px(160)).coerceAtLeast(0).toDp() }
            Column(Modifier.width(460.dp).heightIn(max = height).clip(RoundedCornerShape(24.dp)).background(Card)
                .clickable(interactionSource = null, indication = null) {}.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Label("PV 管理中心", 18, bold = true)
                Column(Modifier.weight(1f, false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) { Manager() }
                Pill("完成", true, Modifier.fillMaxWidth()) { manager = false }
            }
            }
        }
        var menu by remember { mutableStateOf(false) }
        val song = Video.song
        LaunchedEffect(song?.id, Video.on, expanded) { menu = false }
        var over by remember { mutableStateOf(false) }
        var awake by remember { mutableStateOf(true) }
        var onBar by remember { mutableStateOf(false) }
        var moves by remember { mutableStateOf(0) }
        LaunchedEffect(expanded) {
            var last: java.awt.Point? = null
            moves++
            while (expanded) {
                val at = NativeBar.pointer()
                onBar = at?.second == true
                if (at != null && at.first != last) { last = at.first; moves++ }
                delay(120)
            }
        }
        LaunchedEffect(Unit) { snapshotFlow { moves }.collectLatest { awake = true; delay(2500); awake = false } }
        // 两首 PV 之间短暂的空档不让控制栏跳出来
        val showing = expanded && Video.on && !Video.ended && (Video.ready || Video.still != null)
        var held by remember { mutableStateOf(false) }
        LaunchedEffect(showing) { if (showing) held = true else { delay(1500); held = false } }
        // 打开歌曲页后先完整显示几秒，再交给原生自动隐藏
        val wanted = expanded && Video.on && held && Video.autoHide && !menu
        var armed by remember { mutableStateOf(false) }
        LaunchedEffect(wanted) {
            armed = false
            if (wanted) { delay(3000); armed = true }
            NativeBar.apply(armed)
        }
        LaunchedEffect(armed) { if (armed) NativeBar.apply(true) }
        LaunchedEffect(armed, onBar) { NativeBar.title.animateTo(if (armed && !onBar) 0f else 1f, tween(if (onBar) 150 else 450)) }
        val active = expanded && Video.on && held && !awake && !menu && !over

        if (showing && Video.lyric) MvLyrics(window)
        val shown by animateFloatAsState(if (expanded && Video.on && !active) 1f else 0f, tween(220))
        if (shown > 0f) Popup(popupPositionProvider = At({ it.width - px(52) }, { px(56) })) {
            val source = remember { MutableInteractionSource() }
            val hover by source.collectIsHoveredAsState()
            SideEffect { over = hover }
            Box(Modifier.size(34.dp).graphicsLayer { alpha = shown * if (hover) 1f else .7f; scaleX = .6f + .4f * shown; scaleY = .6f + .4f * shown }
                .clip(CircleShape).background(Color(if (hover) 0x99000000 else 0x40000000))
                .clickable(interactionSource = source, indication = null) { menu = !menu },
                contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(15.dp)) {
                    for ((y, x) in listOf(.2f to .68f, .5f to .32f, .8f to .58f)) {
                        line(0f, y, 1f, y)
                        drawCircle(Color.White, 2.3.dp.toPx(), Offset(x * size.width, y * size.height))
                    }
                }
            }
        }
        var hasLyrics by remember { mutableStateOf(false) }
        LaunchedEffect(song?.id) {
            while (true) {
                hasLyrics = runCatching { WorkshopApi.playback.getLyricsLines().isNotEmpty() }.getOrDefault(false)
                delay(1000)
            }
        }
        if (shown > 0f && hasLyrics) Popup(popupPositionProvider = At({ it.width - px(52) }, { px(98) })) {
            val source = remember { MutableInteractionSource() }
            val hover by source.collectIsHoveredAsState()
            Box(Modifier.size(34.dp).graphicsLayer { alpha = shown * if (hover) 1f else .7f; scaleX = .6f + .4f * shown; scaleY = .6f + .4f * shown }
                .clip(CircleShape).background(Color(if (hover) 0x99000000 else 0x40000000))
                .clickable(interactionSource = source, indication = null) { Video.toggleLyric() },
                contentAlignment = Alignment.Center) {
                BasicText("词", style = SaltTheme.textStyles.main.copy(color = if (Video.lyric) SaltTheme.colors.highlight else Color.White,
                    fontSize = 14.sp, fontWeight = FontWeight.Bold))
            }
        }
        var guided by remember { mutableStateOf(config().get("guided", false)) }
        if (expanded && !guided && !menu) Popup(popupPositionProvider = At({ (it.width - px(340)) / 2 }, { it.height - px(230) })) {
            Appear {
                Column(Modifier.width(340.dp).clip(RoundedCornerShape(16.dp)).background(Card).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Label("点控制栏里的播放框图标开启 PV；开启后用右上角的圆按钮选视频、调同步。按 Esc 关闭菜单。", 13, lines = 4)
                    Pill("知道了", true) { guided = true; Video.setting("guided", true) }
                }
            }
        }
        if (!expanded || !Video.on) return
        if (!menu && Video.waiting != null) Popup(popupPositionProvider = At({ (it.width - px(320)) / 2 }, { px(56) })) {
            Appear { DownloadBar() }
        }
        val open by animateFloatAsState(if (menu) 1f else 0f, tween(if (menu) 240 else 160, easing = FastOutSlowInEasing))
        if (menu || open > 0f) Popup(popupPositionProvider = At({ 0 }, { 0 }),
            properties = PopupProperties(focusable = true), onDismissRequest = { menu = false; Account.stopScan() }) {
            val height = with(density) { (window.height - px(180)).coerceAtLeast(px(200)).toDp() }
            Box(Modifier.size(with(density) { window.width.toDp() }, with(density) { window.height.toDp() })
                .clickable(interactionSource = null, indication = null) { menu = false; Account.stopScan() }
                .closeOnEscape { menu = false; Account.stopScan() },
                contentAlignment = Alignment.CenterEnd) {
                Box(Modifier.padding(end = 16.dp).graphicsLayer { alpha = open; translationX = (1f - open) * 72.dp.toPx() }) {
                    Drawer(Modifier.height(height)) { menu = false; Account.stopScan() }
                }
            }
        }
        // 没有可播放的视频时提示一次，几秒后自动收起
        val card = remember { MutableTransitionState(false) }
        LaunchedEffect(song?.id, Video.needChoice, Video.failed, menu) {
            card.targetState = false
            if (Video.failed && !menu) card.targetState = true
            else if (Video.needChoice && !menu) { card.targetState = true; delay(5000); card.targetState = false }
        }
        if (card.currentState || card.targetState) Popup(popupPositionProvider = At({ (it.width - px(360)) / 2 }, { it.height - px(210) })) {
            AnimatedVisibility(card, enter = fadeIn(tween(200)) + scaleIn(tween(220), .92f), exit = fadeOut(tween(160)) + scaleOut(tween(160), .92f)) {
                Column(Modifier.width(360.dp).background(Card, RoundedCornerShape(16.dp)).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Label(Video.message, 13)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (Video.failed) Pill("重试", true) { Video.reload() }
                        Pill("选择 PV", !Video.failed) { menu = true }
                    }
                }
            }
        }
    }
}

class PvPlugin(context: PluginContext) : SpwPlugin(context) {
    private val extra = mutableListOf<HookHandle>()

    override fun start() {
        try {
            val f = "kotlin.jvm.functions."
            val registrar = WorkshopApi.hookRegistrar
            val theme = "com.moriafly.salt.ui.SaltThemeKt"
            val mini = "com.xuncorp.voxzen.ui.player.mini."
            val failed = mutableListOf<String>()
            // 每个挂载点单独注册，一处失败不影响其他功能
            fun add(name: String, register: () -> HookHandle) {
                runCatching(register).onSuccess { extra += it; Log.basic("挂载成功 $name") }
                    .onFailure { failed += "$name（${it.message}）"; Log.error("挂载 $name", it) }
            }
            add("菜单层") {
                registrar.afterComposable("com.moriafly.salt.ui.BottomSheetScaffoldKt", "BottomSheetScaffold-GHTll3U", UI + "\u044f",
                    listOf(f + "Function3", UI + "Modifier", "com.moriafly.salt.ui.BottomSheetState", "boolean", "float",
                        UI + "input.nestedscroll.NestedScrollConnection", "boolean", f + "Function3"), 50, Layer())
            }
            // 优先级低于 Salt Extend Online，两者同时启用时以它为准
            add("画面") {
                registrar.replaceComposable(theme, "ChangeSaltThemeIsDark", UI + "\u0248",
                    listOf("boolean", f + "Function2"), 40, Screen())
            }
            add("浮动封面") {
                registrar.replaceComposable("androidx.compose.animation.SharedTransitionScopeKt", "SharedTransitionLayout",
                    UI + "\u0aa7", listOf(UI + "Modifier", f + "Function3"), 40, Cover())
            }
            add("歌名淡出") {
                registrar.replaceComposable(mini + "\u052d", "\u037f", mini + "\u052b",
                    listOf(f + "Function0", UI + "Modifier", mini + "\u052e"), 40, Title())
            }
            add("胶囊毛玻璃") {
                registrar.afterComposable(UI + "\u0248", "\u037f", UI + "\u044f",
                    listOf(f + "Function0", "boolean", UI + "\u05d4", UI + "Modifier"), 50, Capture())
            }
            add("PV 按钮") {
                registrar.replaceComposable(mini + "\u052c", "\u037f", mini + "\u052b", listOf(UI + "Modifier"), 40, Buttons())
            }
            if (failed.isNotEmpty()) toast("SALT PV 部分功能未启用：" + failed.joinToString("；"))
            Log.load()
            Log.basic("SALT PV 1.1.0 启动，Java ${Runtime.version()}，系统 ${System.getProperty("os.name")}")
            NativeBar.apply(false)
            Video.start()
        } catch (e: Throwable) {
            stop()
            toast("SALT PV 启动失败：${e.message}")
        }
    }

    override fun stop() {
        NativeBar.apply(false)
        extra.forEach { it.close() }
        extra.clear()
        manager = false
        Account.panel = false
        Video.stop()
    }

    companion object {
        @JvmStatic
        fun accounts() { Account.panel = true }

        @JvmStatic
        fun manage() { manager = true }

        @JvmStatic
        fun openLogs() = Ui.run { java.awt.Desktop.getDesktop().open(Paths.logs) }

        @JvmStatic
        fun openCache() = Ui.run { java.awt.Desktop.getDesktop().open(Downloads.cache) }
    }
}
