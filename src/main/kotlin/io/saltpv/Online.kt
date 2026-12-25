package io.saltpv

import androidx.compose.runtime.*
import java.io.File
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder
import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/** key 形如 netease:123 或 bili:BVxxxx:1（分 P）。 */
data class Candidate(val key: String, val name: String, val artist: String, val seconds: Int, val cover: String = "") {
    val source get() = if (key.startsWith("bili")) "B站" else if (key.startsWith("yt")) "YouTube" else "网易云"
}

object Online {
    private const val BILI = "https://www.bilibili.com/"
    private const val NETEASE = "https://music.163.com/"
    private val buvid = java.util.UUID.randomUUID().toString().uppercase() + "infoc"

    fun open(url: String, referer: String, from: Long = 0): HttpURLConnection {
        val c = URI.create(url).toURL().openConnection() as HttpURLConnection
        c.connectTimeout = 8000
        c.readTimeout = 20000
        c.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64)")
        c.setRequestProperty("Referer", referer)
        if (from > 0) c.setRequestProperty("Range", "bytes=$from-")
        var cookie = Account.cookieFor(url)
        if (url.startsWith("https://api.bilibili.com/") && "buvid3=" !in cookie)
            cookie = listOf("buvid3=$buvid", cookie).filter { it.isNotEmpty() }.joinToString("; ")
        if (cookie.isNotEmpty()) {
            c.instanceFollowRedirects = false
            c.setRequestProperty("Cookie", cookie)
        }
        check(c.responseCode == 200 || c.responseCode == 206) { "服务器返回 ${c.responseCode}" }
        return c
    }

    private fun json(url: String, referer: String) =
        Json(open(url, referer).inputStream.use { it.readNBytes(4 shl 20).decodeToString() }).value()

    private fun Any?.at(key: String) = (this as? Map<*, *>)?.get(key)
    private fun Any?.list() = this as? List<*> ?: emptyList<Any?>()
    private fun Any?.text() = if (this is Double) toLong().toString() else this?.toString() ?: ""
    private fun Any?.int() = (this as? Double)?.toInt() ?: 0
    private fun time(text: String) = text.split(":").fold(0) { total, part -> total * 60 + (part.toIntOrNull() ?: 0) }

    fun search(source: String, words: String, page: Int): List<Candidate> {
        if (source == "YouTube") return YouTube.search(words, page)
        val q = URLEncoder.encode(words, "UTF-8")
        if (source == "B站") {
            val root = json("https://api.bilibili.com/x/web-interface/search/type?search_type=video&keyword=$q&page=$page", BILI)
            check(root.at("code").int() == 0) { "B站暂时拒绝了搜索，登录后再试" }
            return root.at("data").at("result").list().map {
                Candidate("bili:${it.at("bvid").text()}:1", it.at("title").text().replace(Regex("<[^>]*>"), ""),
                    it.at("author").text(), time(it.at("duration").text()),
                    it.at("pic").text().let { p -> if (p.startsWith("//")) "https:$p" else p.replaceFirst("http://", "https://") })
            }
        }
        val root = json("${NETEASE}api/search/get?type=1004&limit=10&offset=${(page - 1) * 10}&s=$q", NETEASE)
        return root.at("result").at("mvs").list().map {
            Candidate("netease:" + it.at("id").text(), it.at("name").text(), it.at("artistName").text(), it.at("duration").int() / 1000,
                it.at("cover").text().replaceFirst("http://", "https://").let { p -> if (p.isEmpty()) "" else "$p?param=192y108" })
        }
    }

    /** 从 BV 号或视频链接得到 key。 */
    fun parseBv(input: String): String? {
        val id = Regex("BV[0-9A-Za-z]{10}").find(input)?.value ?: return null
        return "bili:$id:" + (Regex("[?&]p=(\\d{1,4})").find(input)?.groupValues?.get(1) ?: "1")
    }

    private fun norm(s: String) = Normalizer.normalize(s, Normalizer.Form.NFKC).lowercase(Locale.ROOT)
        .replace(Regex("[^\\p{L}\\p{M}\\p{N}]"), "")

    fun confident(c: Candidate, title: String, artist: String, seconds: Int): Boolean {
        val wanted = artist.split(Regex("[/;、&,，]")).map(::norm).filter { it.isNotEmpty() }
        val close = seconds <= 0 || c.seconds <= 0 || kotlin.math.abs(c.seconds - seconds) <= 20
        val name = norm(c.name)
        if (c.key.startsWith("bili:") || c.key.startsWith("yt:")) return close && c.seconds > 0 && seconds > 0 && name.contains(norm(title)) &&
            name.contains("mv") && wanted.any { name.contains(it) } && listOf("翻唱", "cover", "reaction").none { name.contains(it) }
        return name == norm(title) && wanted.any { norm(c.artist).contains(it) } && close
    }

    /** 这个视频当前账号能下载的全部清晰度。tag 用来在下载时重新定位同一档。 */
    fun options(key: String): List<Variant> {
        val parts = key.split(":")
        val id = parts[1]
        if (parts[0] == "yt") return YouTube.options(id)
        require(id.matches(Regex("[A-Za-z0-9]{1,40}")))
        if (parts[0] == "netease") {
            val rates = json("${NETEASE}api/mv/detail?type=mp4&id=$id", NETEASE).at("data").at("brs") as? Map<*, *>
                ?: error("没有拿到视频地址，可能需要登录或会员")
            return rates.entries.mapNotNull { (k, v) ->
                val height = (k as String).toIntOrNull() ?: return@mapNotNull null
                Variant("r$height", "${height}P · 帧率未知", height, v as String)
            }.sortedByDescending { it.height }
        }
        val view = json("https://api.bilibili.com/x/web-interface/view?bvid=$id", BILI)
        check(view.at("code").int() == 0) { "找不到这个视频" }
        val page = view.at("data").at("pages").list().getOrNull((parts.getOrNull(2)?.toIntOrNull() ?: 1) - 1)
        val cid = page.at("cid").text()
        check(cid.isNotEmpty()) { "没有这个分 P" }
        val dash = json("https://api.bilibili.com/x/player/playurl?bvid=$id&cid=$cid&fnval=4048&fourk=1&try_look=1", BILI)
            .at("data").at("dash")
        val seconds = dash.at("duration").int()
        // 画面静音播放，只需下载视频轨；同一档优先 AVC 编码，解码最轻
        val sound = dash.at("audio").list().maxByOrNull { it.at("bandwidth").int() }.at("baseUrl") as? String
        return dash.at("video").list().groupBy { it.at("id").int() }.map { (qn, same) ->
            val v = same.minBy { listOf(7, 12, 13).indexOf(it.at("codecid").int()).let { n -> if (n < 0) 9 else n } }
            val width = v.at("width").int()
            val height = v.at("height").int()
            val fps = v.at("frameRate").text().toDoubleOrNull()?.let { Math.round(it).toString() + "帧" } ?: "帧率未知"
            val size = v.at("bandwidth").int().toLong() * seconds / 8 / 1048576
            val name = when (qn) { 127 -> "8K"; 120 -> "4K"; 116 -> "1080P60"; 112 -> "1080P高码率"; 80 -> "1080P"; 74 -> "720P60"
                64 -> "720P"; 32 -> "480P"; 16 -> "360P"; else -> "清晰度$qn" }
            Variant("q$qn", "$name · $width×$height · $fps" + if (size > 0) " · 约${size}MB" else "", qn,
                v.at("baseUrl").text(), sound)
        }.sortedByDescending { it.height }.ifEmpty { error("这个视频拿不到下载地址（可能需要登录或会员）") }
    }
}

/** height 仅用于排序。 */
data class Variant(val tag: String, val label: String, val height: Int, val url: String, val audio: String? = null)

data class Job(val percent: Int = 0, val done: Long = 0, val error: String? = null)

/** 后台下载：切歌、关闭 MV 都不中断；中断后从断点继续。 */
object Downloads {
    var jobs by mutableStateOf<Map<String, Job>>(emptyMap())
        private set
    private val pool = Executors.newFixedThreadPool(2) { Thread(it, "salt-mv-get").apply { isDaemon = true } }
    private val running = ConcurrentHashMap.newKeySet<String>()
    private val cancelled = ConcurrentHashMap.newKeySet<String>()

    val cache: File by lazy {
        Paths.cache.also { dir ->
            // 超过 7 天没续传的半截文件自动删除
            dir.listFiles().orEmpty().filter { it.name.endsWith(".part") && System.currentTimeMillis() - it.lastModified() > 7 * 86_400_000L }
                .forEach { it.delete() }
        }
    }

    fun id(key: String, tag: String) = key.replace(':', '-') + "-" + tag

    fun ready(key: String, tag: String) = File(cache, id(key, tag) + ".mp4").takeIf { it.isFile }

    @Synchronized
    private fun set(id: String, job: Job?) {
        jobs = if (job == null) jobs - id else jobs + (id to job)
    }

    /** 这个视频已经下载过的任意一档。 */
    fun any(key: String) = cache.listFiles().orEmpty()
        .filter { it.extension == "mp4" && it.name.startsWith(key.replace(':', '-') + "-") }.maxByOrNull { it.lastModified() }

    fun start(key: String, tag: String) {
        val id = id(key, tag)
        cancelled.remove(id)
        if (!running.add(id)) return
        set(id, Job())
        Log.basic("开始下载 $id")
        pool.execute {
            try {
                run(key, tag, id)
                set(id, null)
                revision++
                Log.basic("下载完成 $id")
            } catch (e: Exception) {
                Log.error("下载 $id", e)
                if (id in cancelled) {
                    discard(id)
                    set(id, null)
                } else set(id, (jobs[id] ?: Job()).copy(error = friendly(e, if (key.startsWith("yt")) "YouTube" else "")))
            } finally {
                running.remove(id)
            }
        }
    }

    private val index get() = File(Paths.data, "downloads.properties")
    private var memory: java.util.Properties? = null
    var revision by mutableStateOf(0)
        private set

    @Synchronized
    private fun names() = memory ?: java.util.Properties().apply { if (index.isFile) index.reader().use { load(it) } }.also { memory = it }

    @Synchronized
    fun describe(key: String, tag: String, name: String, song: String) {
        val all = names()
        all.setProperty(id(key, tag), name)
        all.setProperty("song." + id(key, tag), song)
        index.parentFile.mkdirs()
        index.writer().use { all.store(it, "Salt MV") }
    }

    /** 已下载的视频，最近播放的在前。 */
    fun files(): List<Pair<File, String>> {
        val all = names()
        return cache.listFiles().orEmpty().filter { it.extension == "mp4" }.sortedByDescending { it.lastModified() }
            .map { it to (all.getProperty(it.nameWithoutExtension) ?: it.nameWithoutExtension) }
    }

    /** 只属于这首歌的下载；旧记录按歌名识别。 */
    fun filesFor(path: String, title: String): List<Pair<File, String>> {
        val all = names()
        return files().filter { (file, name) ->
            val owner = all.getProperty("song." + file.nameWithoutExtension)
            if (owner != null) owner == path else title.isNotEmpty() && name.startsWith("$title · ")
        }
    }

    fun limitGb() = config().get("maxGb", "10").toIntOrNull() ?: 10

    /** 超过上限时删除最久没播放的；0 表示不限。 */
    fun trim(keep: File? = null) {
        val limit = limitGb().toLong() shl 30
        if (limit <= 0) return
        var size = 0L
        cache.listFiles().orEmpty().filter { it.extension == "mp4" }.sortedByDescending { it.lastModified() }.forEach {
            size += it.length()
            if (size > limit && it != keep && it.delete()) File(cache, it.nameWithoutExtension + ".m4a").delete()
        }
        revision++
    }

    fun delete(files: Collection<File>) {
        val failed = files.count { it.exists() && !it.delete() }
        files.filterNot { it.exists() }.forEach { File(cache, it.nameWithoutExtension + ".m4a").delete() }
        if (failed > 0) toast("$failed 个视频正在使用，稍后再删")
        revision++
    }

    /** yt-dlp 自带断点续传，半截文件保留到下次。 */
    private fun youtube(key: String, tag: String, id: String, out: File) {
        val temp = File(cache, "$id.ytpart")
        val error = File(cache, "$id.log")
        val p = YouTube.process("-f", tag.removePrefix("y"), "--no-playlist", "--newline", "--progress",
            "--progress-template", "download:SMV %(progress.downloaded_bytes)s %(progress.total_bytes)s %(progress.total_bytes_estimate)s",
            "-o", temp.path, "--", YouTube.url(key.substringAfter(":"))).redirectError(error).start()
        try {
            p.inputStream.bufferedReader().forEachLine { line ->
                if (id in cancelled) p.destroyForcibly()
                val v = line.trim().split(" ")
                if (v.size == 4 && v[0] == "SMV") {
                    val done = v[1].toDoubleOrNull() ?: 0.0
                    val total = v[2].toDoubleOrNull() ?: v[3].toDoubleOrNull() ?: 0.0
                    set(id, Job(if (total > 0) (done * 100 / total).toInt().coerceAtMost(100) else 0, done.toLong()))
                }
            }
            val code = p.waitFor()
            check(id !in cancelled) { "已取消" }
            check(code == 0 && temp.isFile) { error.readText().trim().lines().last().take(120).ifEmpty { "下载失败，请检查代理" } }
            check(temp.renameTo(out)) { "无法保存文件" }
            trim(out)
        } finally {
            p.destroy()
            error.delete()
        }
    }

    private fun discard(id: String) {
        File(cache, "$id.part").delete()
        File(cache, "$id.ytpart.part").delete()
    }

    fun cancel(id: String) {
        cancelled.add(id)
        if (id !in running) {
            discard(id)
            set(id, null)
        }
    }

    private fun run(key: String, tag: String, id: String) {
        val out = File(cache, "$id.mp4")
        if (out.isFile) return
        val part = File(cache, "$id.part")
        if (key.startsWith("yt:")) return youtube(key, tag, id, out)
        val chosen = Online.options(key).firstOrNull { it.tag == tag } ?: error("这一档清晰度已不可用，请重新选择")
        val url = chosen.url.replaceFirst("http://", "https://")
        val referer = if (key.startsWith("bili")) "https://www.bilibili.com/" else "https://music.163.com/"
        val have = if (part.isFile) part.length() else 0
        val c = Online.open(url, referer, have)
        val resumed = c.responseCode == 206
        val total = c.contentLengthLong.let { if (it < 0) -1 else if (resumed) it + have else it }
        var done = if (resumed) have else 0
        var last = 0L
        RandomAccessFile(part, "rw").use { file ->
            file.setLength(done)
            file.seek(done)
            c.inputStream.use { input ->
                val buffer = ByteArray(1 shl 16)
                while (true) {
                    check(id !in cancelled) { "已取消" }
                    val n = input.read(buffer)
                    if (n < 0) break
                    file.write(buffer, 0, n)
                    done += n
                    check(done <= (2L shl 30)) { "文件过大" }
                    if (System.currentTimeMillis() - last > 250) {
                        last = System.currentTimeMillis()
                        set(id, Job(if (total > 0) (done * 100 / total).toInt() else 0, done))
                    }
                }
            }
        }
        check(total < 0 || done == total) { "下载不完整" }
        check(part.renameTo(out)) { "无法保存文件" }
        if (key.startsWith("bili") && config().get("biliAudio", false) && chosen.audio != null) sound(chosen.audio, id, referer)
        trim(out)
    }

    /** B站画面和声音是分开的两个文件，声音另存为同名 m4a。 */
    private fun sound(url: String, id: String, referer: String) {
        val temp = File(cache, "$id.m4a.part")
        runCatching {
            Online.open(url.replaceFirst("http://", "https://"), referer).inputStream.use { input ->
                temp.outputStream().use { input.copyTo(it) }
            }
            check(temp.renameTo(File(cache, "$id.m4a")))
        }.onFailure { temp.delete(); Log.error("下载声音", it); toast("画面已下载，声音下载失败") }
    }
}
