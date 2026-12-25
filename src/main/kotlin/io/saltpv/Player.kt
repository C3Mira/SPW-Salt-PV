package io.saltpv

import androidx.compose.runtime.*
import java.io.File
import java.lang.reflect.Method
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import kotlin.coroutines.EmptyCoroutineContext

/** 当前歌曲的 MV 状态与播放。耗时的查找在网络线程。 */
internal object Video {
    var on by mutableStateOf(false)
    var song by mutableStateOf<Host.Song?>(null)
    var player by mutableStateOf<Any?>(null)
    var message by mutableStateOf("")
    var playingName by mutableStateOf("")
    /** 正在等待下载的任务编号。 */
    var waiting by mutableStateOf<String?>(null)
    var offset by mutableStateOf(0.0)
    var results by mutableStateOf<List<Candidate>>(emptyList())
    var searching by mutableStateOf(false)
    var searchError by mutableStateOf("")
    /** 等待用户挑清晰度的视频。 */
    var picking by mutableStateOf<Pair<String, String>?>(null)
    var variants by mutableStateOf<List<Variant>>(emptyList())
    var pickError by mutableStateOf("")
    var info by mutableStateOf("")
    var fill by mutableStateOf(false)

    var blur by mutableStateOf(true)

    @Volatile var expanded = false
    /** 第一帧画出来后才淡入，避免黑屏。 */
    var ready by mutableStateOf(false)
    var limit by mutableStateOf(0)
    var shown by mutableStateOf(false)
    var source by mutableStateOf<androidx.compose.ui.Modifier>(androidx.compose.ui.Modifier)
    var looking by mutableStateOf(false)
    var expecting by mutableStateOf(false)
    /** 切歌时保留上一帧，避免两首 MV 之间闪出封面。 */
    var still by mutableStateOf<org.jetbrains.skia.Image?>(null)
    var last: org.jetbrains.skia.Image? = null
    var ended by mutableStateOf(false)
    var autoHide by mutableStateOf(true)
    var blurPause by mutableStateOf(false)
    var after by mutableStateOf("hold")
    var needChoice by mutableStateOf(false)
    /** 播放出错，提示卡片上给重试按钮。 */
    var failed by mutableStateOf(false)
    private var lastSearch: Triple<String, String, Int>? = null
    var positioned by mutableStateOf(false)
    var fade by mutableStateOf(0f)
    var frames by mutableStateOf(0L)
    var area by mutableStateOf(androidx.compose.ui.geometry.Rect.Zero)
    var lyric by mutableStateOf(false)
    private val known = java.util.concurrent.ConcurrentHashMap<String, Pair<List<Candidate>, String>>()
    private var collapsedAt = 0L
    private var switchedAt = 0L
    private var readyAt = 0L
    private var memoryAt = 0L

    private var id: String? = null
    private var file: File? = null
    @Volatile private var want: Pair<String, String>? = null
    @Volatile private var next: File? = null
    @Volatile private var ticket = 0
    @Volatile private var force = false
    private var started = false
    private var offAt = 0L
    private var rate = "1.0"
    private var worker: ScheduledExecutorService? = null
    private val network = Executors.newFixedThreadPool(3) { Thread(it, "salt-mv-net").apply { isDaemon = true } }

    private var handle: Any? = null
    private lateinit var command: Method
    private lateinit var property: Method
    private lateinit var number: Method
    private lateinit var flag: Method
    private var paused: Boolean? = null
    private var lastSeek = 0L
    private var opened = 0L
    private var clock = VideoAudioClock()
    private var surface: SaltVideoSurface? = null

    fun start() {
        YouTube.check()
        autoHide = config().get("autoHide", true)
        blurPause = config().get("blurPause", false)
        after = if (config().get("after", "hold") == "page") "page" else "hold"
        fill = config().get("fill", false)
        blur = config().get("blur", true)
        LyricStyle.load()
        limit = config().get("limit", "0").toIntOrNull()?.takeIf { it == 0 || it >= 1080 } ?: 0
        worker = Executors.newSingleThreadScheduledExecutor { Thread(it, "salt-mv").apply { isDaemon = true } }.also {
            it.scheduleWithFixedDelay(::tick, 0, 100, TimeUnit.MILLISECONDS)
        }
    }

    fun stop() {
        on = false
        ticket++
        worker?.execute(::release)
        worker?.shutdown()
        worker = null
    }

    fun setting(key: String, value: Any) {
        val c = config()
        c.set(key, value)
        c.save()
    }

    fun toggle() {
        val current = Host.song() ?: return toast("请先播放一首歌")
        val value = !on
        Library.put("on", current, value.toString())
        on = value
    }

    fun shift(to: Double) {
        val current = song ?: return
        offset = Math.round(to.coerceIn(-3600.0, 3600.0) * 10) / 10.0
        Library.put("offset", current, offset.toString())
        force = true
    }

    private fun tick() {
        try {
            val current = Host.song()
            if (current == null) {
                on = false
                return
            }
            if (current.id != id) {
                if (on && ready) keepFrame() else dropFrame()
                id = current.id
                song = current
                switchedAt = System.nanoTime()
                reset()
                on = Library.get("on", current) == "true"
                offset = Library.get("offset", current)?.toDoubleOrNull() ?: 0.0
                Library.put("title", current, current.title + " - " + current.artist)
                Library.put("id", current, current.id)
                Library.put("name", current, current.title)
                Library.put("artist", current, current.artist)
                lyric = Library.get("lyric", current) == "true"
                if (!on) dropFrame()
            }
            if (!on) {
                // 暂停画面，等淡出动画结束再释放
                if (offAt == 0L) {
                    offAt = System.nanoTime()
                    if (handle != null) { set("pause", "yes"); paused = true }
                }
                if (started && System.nanoTime() - offAt > 2_000_000_000L) reset()
                return
            }
            offAt = 0L
            if (!started) {
                started = true
                val mine = ticket
                // 本机就能确定的视频直接打开，不排队、不联网
                val ready = onDisk(current)
                if (ready != null) show(ready.first, ready.second)
                else {
                    // 不自动联网：选过的在线版本继续下载，否则等用户自己挑
                    val chosen = Library.get("bind", current)
                    if (chosen != null && !chosen.startsWith("file:")) use(chosen, "你选的版本")
                    else {
                        message = "这首歌还没有选 PV"
                        needChoice = true
                    }
                }
            }
            want?.let { (key, q) ->
                val done = Downloads.ready(key, q)
                if (done != null) {
                    want = null
                    waiting = null
                    next = done
                }
            }
            next?.let {
                next = null
                release()
                file = it
                open(it)
            }
            if (!ready) readyAt = 0L else if (readyAt == 0L) readyAt = System.nanoTime()
            if (System.nanoTime() - memoryAt > 30_000_000_000L) { memoryAt = System.nanoTime(); Log.memory() }
            if (still != null && (ready && System.nanoTime() - readyAt > 500_000_000L || System.nanoTime() - switchedAt > 3_000_000_000L ||
                    (!looking && !expecting && player == null))) dropFrame()
            control()
        } catch (e: Throwable) {
            val cause = (e as? java.lang.reflect.InvocationTargetException)?.targetException ?: e
            Log.error("播放", cause)
            release()
            message = "播放出错：" + friendly(cause)
            failed = true
        }
    }

    private fun reset() {
        ticket++
        started = false
        release()
        want = null
        next = null
        waiting = null
        results = emptyList()
        searchError = ""
        searching = false
        playingName = ""
        picking = null
        variants = emptyList()
        pickError = ""
        info = ""
        looking = false
        expecting = false
        ended = false
        needChoice = false
        failed = false
    }

    private fun onUi(block: () -> Unit) {
        if (javax.swing.SwingUtilities.isEventDispatchThread()) block() else javax.swing.SwingUtilities.invokeAndWait(block)
    }

    private fun keepFrame() = runCatching {
        onUi {
            val image = last?.takeIf { !it.isClosed } ?: return@onUi
            val bitmap = org.jetbrains.skia.Bitmap()
            bitmap.allocPixels(image.imageInfo)
            if (image.readPixels(bitmap)) {
                dropFrame()
                still = org.jetbrains.skia.Image.makeFromBitmap(bitmap)
            }
            bitmap.close()
        }
    }

    private fun dropFrame() {
        val old = still ?: return
        still = null
        javax.swing.SwingUtilities.invokeLater { javax.swing.SwingUtilities.invokeLater { old.close() } }
    }

    private fun onDisk(current: Host.Song): Pair<File, String>? {
        val chosen = Library.get("bind", current) ?: return null
        if (chosen.startsWith("file:")) {
            val video = File(chosen.removePrefix("file:"))
            if (video.isFile) return video to video.name
            Library.remove("bind", current)
            return null
        }
        val tag = Library.get("tag", current)?.takeIf { it.startsWith("$chosen|") }?.substringAfter("|") ?: return null
        return Downloads.ready(chosen, tag)?.let { it to "你选的版本" }
    }

    private fun show(video: File, name: String) {
        needChoice = false
        playingName = name
        want = null
        waiting = null
        expecting = true
        next = video
    }

    /** 已选过清晰度就直接用（或续传），否则列出清晰度让用户挑。 */
    private fun use(key: String, name: String) {
        playingName = name
        val tag = song?.let { Library.get("tag", it) }?.takeIf { it.startsWith("$key|") }?.substringAfter("|")
        if (tag == null) return ask(key, name)
        message = "正在下载 PV…"
        want = key to tag
        waiting = Downloads.id(key, tag)
        if (Downloads.ready(key, tag) == null) Downloads.start(key, tag)
    }

    fun ask(key: String, name: String) {
        picking = key to name
        variants = emptyList()
        pickError = ""
        message = "请打开右上角菜单选择清晰度"
        needChoice = true
        val mine = ticket
        network.execute {
            val found = runCatching { Online.options(key) }
            if (mine != ticket || picking?.first != key) return@execute
            variants = found.getOrDefault(emptyList())
            pickError = found.exceptionOrNull()?.let { Log.error("读取清晰度", it); friendly(it, if (key.startsWith("yt")) "YouTube" else "") } ?: ""
        }
    }

    fun pick(variant: Variant) {
        val current = song ?: return
        val (key, name) = picking ?: return
        picking = null
        needChoice = false
        Library.put("bind", current, key)
        Library.put("tag", current, "$key|${variant.tag}")
        Downloads.describe(key, variant.tag, "${current.title} · ${variant.label.substringBefore(" · 约")}", current.path)
        ticket++
        looking = false
        use(key, name)
    }

    /** 手动选择：本地视频直接播放，在线视频先选清晰度。 */
    fun choose(key: String, name: String) {
        val current = song ?: return
        if (!key.startsWith("file:")) return ask(key, name)
        picking = null
        ticket++
        looking = false
        Library.put("bind", current, key)
        show(File(key.removePrefix("file:")), name)
    }

    /** 删除前先停止播放，避免文件被占用。 */
    fun delete(files: Collection<File>) {
        worker?.execute {
            if (file in files) { release(); file = null; message = "视频已删除" }
            worker?.schedule({ Downloads.delete(files) }, 600, TimeUnit.MILLISECONDS)
        }
    }

    /** 渲染上限变化后要重建画面。 */
    fun applyLimit(value: Int) {
        limit = value
        setting("limit", value.toString())
        worker?.execute {
            val current = file ?: return@execute
            release()
            worker?.schedule({ if (on && file == current) next = current }, 500, TimeUnit.MILLISECONDS)
        }
    }

    fun automatic() {
        val current = song ?: return
        Library.remove("bind", current)
        known.remove(current.id)
        reset()
    }

    fun toggleLyric() {
        val current = song ?: return
        lyric = !lyric
        Library.put("lyric", current, lyric.toString())
    }

    fun retry() {
        val (key, q) = want ?: return
        Downloads.start(key, q)
    }

    fun search(source: String, words: String, page: Int) {
        val mine = ticket
        lastSearch = Triple(source, words, page)
        searching = true
        searchError = ""
        network.execute {
            val found = runCatching { Online.search(source, words, page) }
            if (mine != ticket) return@execute
            results = found.getOrDefault(emptyList())
            searchError = found.exceptionOrNull()?.let { Log.error("搜索 $source", it); "搜索失败：" + friendly(it, source) }
                ?: if (results.isEmpty()) "没有更多结果了" else ""
            searching = false
        }
    }

    fun retrySearch() { lastSearch?.let { search(it.first, it.second, it.third) } }

    /** 重新打开当前歌曲的视频。 */
    fun reload() {
        worker?.execute { failed = false; reset() }
    }

    private fun set(name: String, value: String) = property.invoke(handle, name, value)

    private fun open(video: File) {
        message = "正在载入…"
        Log.basic("打开视频 ${video.name} ${video.length() / 1048576}MB")
        val mpv = Host.type("org.openani.mediamp.mpv.\u0588")
        val type = Host.type("org.openani.mediamp.mpv.\u052b")
        command = type.getMethod("\u037f", Array<String>::class.java)
        property = type.getMethod("\u0528", String::class.java, String::class.java)
        number = type.getMethod("\u0529", String::class.java)
        flag = type.getMethod("\u0528", String::class.java)
        val created = mpv.getConstructor(Any::class.java, kotlin.coroutines.CoroutineContext::class.java)
            .newInstance(this, EmptyCoroutineContext)
        handle = mpv.getMethod("\u052b").invoke(created)
        for ((key, value) in listOf("vd" to "lavc:*", "aid" to "no", "mute" to "yes", "pause" to "yes", "keep-open" to "yes",
            "hwdec" to "auto-copy"))
            set(key, value)
        positioned = false
        command.invoke(handle, arrayOf("loadfile", video.path) as Any)
        paused = null
        rate = "1.0"
        info = ""
        clock = VideoAudioClock()
        opened = System.nanoTime()
        ready = false
        expecting = true
        ended = false
        if (video.parentFile == Downloads.cache) video.setLastModified(System.currentTimeMillis())
        player = created
    }

    /** 主窗口最小化、收进托盘，或（可选）失去焦点。 */
    private fun background(): Boolean {
        val main = java.awt.Frame.getFrames().filter { it.width > 500 }
        if (main.isEmpty()) return false
        if (main.none { it.isShowing && it.extendedState and java.awt.Frame.ICONIFIED == 0 }) return true
        return blurPause && main.none { it.isFocused }
    }

    private fun control() {
        val port = handle ?: return
        val now = System.nanoTime()
        // 收起播放页 3 秒后才暂停，误触再打开时不会中断
        if (expanded) collapsedAt = 0L else if (collapsedAt == 0L) collapsedAt = now
        val away = background() || (collapsedAt != 0L && now - collapsedAt > 3_000_000_000L)
        val length = number.invoke(port, "duration") as? Double ?: 0.0
        val sample = clock.sample((Host.position() * 1000).toLong(), Host.playing(), 1.0, now)
        var target = sample.seconds() + offset
        val early = target < 0
        target = target.coerceAtLeast(0.0)
        // 不跳到文件最末尾，避免内核报错
        val end = length - 0.3
        val over = length > 1 && target >= end
        if (over) target = end.coerceAtLeast(0.0)
        // 提前一秒开始淡出，画面还在动时过渡到歌词页
        val finished = length > 2 && after == "page" && sample.seconds() + offset >= length - 1.2
        if (ended && !finished) force = true
        ended = finished
        val pause = away || !Host.playing() || early || over
        if (flag.invoke(port, "pause") != pause) set("pause", if (pause) "yes" else "no")
        paused = pause
        if (now - opened < 150_000_000L) return
        if (info.isEmpty()) {
            val w = (number.invoke(port, "width") as? Number)?.toInt() ?: 0
            val h = (number.invoke(port, "height") as? Number)?.toInt() ?: 0
            val fps = (number.invoke(port, "container-fps") as? Number)?.toDouble() ?: 0.0
            if (w > 0) info = "$w×$h" + if (fps > 0) " · ${Math.round(fps)}帧" else ""
        }
        if (!positioned && now - opened > 2_000_000_000L) positioned = true
        if (away) return
        val at = number.invoke(port, "time-pos") as? Double ?: return
        if (length <= 0 || flag.invoke(port, "seeking") == true) return
        val drift = target - at
        val jump = !positioned && kotlin.math.abs(drift) > 0.6 || force ||
            (sample.discontinuity() || kotlin.math.abs(drift) > 0.8) && (!over || kotlin.math.abs(drift) > 0.6)
        if (jump && now - lastSeek > 300_000_000L) {
            force = false
            command.invoke(port, arrayOf("seek", target.toString(), "absolute+exact") as Any)
            lastSeek = now
        } else if (!jump) {
            positioned = true
            val fix = if (!pause && kotlin.math.abs(drift) > 0.1) (drift * 0.1).coerceIn(-0.05, 0.05) else 0.0
            val next = String.format(java.util.Locale.ROOT, "%.3f", 1.0 + fix)
            if (next != rate) { rate = next; set("speed", next) }
        }
    }

    private fun release() {
        ready = false
        val old = player ?: return
        player = null
        handle = null
        val drawn = surface
        surface = null
        drawn?.close()
        if (drawn != null) retired = drawn.released()
        Log.detail("释放播放器")
        val close = Runnable { runCatching { (old as AutoCloseable).close() } }
        if (drawn == null) close.run() else drawn.released().thenRunAsync(close)
    }

    private var retired: java.util.concurrent.CompletableFuture<Void> = java.util.concurrent.CompletableFuture.completedFuture(null)

    fun surface(renderer: Any, window: java.awt.Window?, redraw: () -> Unit): SaltVideoSurface? = runCatching {
        // 等上一个画面彻底释放后再读取，避免两个画面同时占用内核
        SaltVideoSurface(renderer, window, { redraw() }, { error -> message = "画面出错：$error"; Log.error("画面", error) }, retired)
    }.onSuccess { surface = it; Log.detail("画面创建") }.onFailure { Log.error("画面创建", it) }.getOrNull()

    /** 每个创建过的画面都要关闭，否则读帧线程和显存会一直留着。 */
    fun dispose(old: SaltVideoSurface?) {
        if (old == null) return
        if (old === surface) surface = null
        old.close()
        retired = old.released()
        Log.detail("画面关闭")
    }
}

