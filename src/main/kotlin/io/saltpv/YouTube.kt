package io.saltpv

import androidx.compose.runtime.*
import java.io.File
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URI
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

/** YouTube 通过开源工具 yt-dlp 访问（需要 deno 运行其脚本）。组件仅在用户点击安装后下载。 */
object YouTube {
    var installing by mutableStateOf("")
        private set
    private val dir get() = File(Downloads.cache, "组件")
    private val tool get() = File(dir, "yt-dlp.exe")
    private val deno get() = File(dir, "deno.exe")
    var installed by mutableStateOf(false)
        private set

    fun check() { installed = tool.isFile && deno.isFile }

    private fun proxyText() = config().get("proxy", "").trim()

    fun connect(url: String): java.io.InputStream {
        val text = proxyText()
        val proxy = if (text.isEmpty()) null else URI.create(if ("://" in text) text else "http://$text").let {
            Proxy(if (it.scheme.startsWith("socks")) Proxy.Type.SOCKS else Proxy.Type.HTTP, InetSocketAddress(it.host, it.port))
        }
        val link = URI.create(url).toURL()
        val c = if (proxy == null) link.openConnection() else link.openConnection(proxy)
        c.connectTimeout = 10000
        c.readTimeout = 30000
        return c.getInputStream()
    }

    private fun fetch(url: String, out: File, name: String) {
        connect(url).use { input ->
            out.outputStream().use { output ->
                val buffer = ByteArray(1 shl 16)
                var done = 0L
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    output.write(buffer, 0, n)
                    done += n
                    installing = "正在下载 $name… ${done / 1048576} MB"
                }
            }
        }
    }

    /** 与发布页的校验值比对，防止下载到损坏或被替换的程序。 */
    private fun verify(file: File, sums: String, name: String) {
        val hash = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(1 shl 16)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                hash.update(buffer, 0, n)
            }
        }
        val actual = hash.digest().joinToString("") { "%02x".format(it) }
        val text = connect(sums).use { it.readBytes().decodeToString() }.lowercase()
        val line = text.lines().firstOrNull { it.trim().endsWith(name) } ?: text
        check(actual in line) { "$name 校验失败" }
    }

    fun install() {
        if (installing.startsWith("正在")) return
        installing = "正在连接 GitHub…"
        Thread {
            try {
                dir.mkdirs()
                val base = "https://github.com/yt-dlp/yt-dlp/releases/latest/download/"
                val first = File(dir, "yt-dlp.tmp")
                fetch(base + "yt-dlp.exe", first, "yt-dlp")
                verify(first, base + "SHA2-256SUMS", "yt-dlp.exe")
                tool.delete()
                check(first.renameTo(tool)) { "无法保存 yt-dlp" }
                val url = "https://github.com/denoland/deno/releases/latest/download/deno-x86_64-pc-windows-msvc.zip"
                val zip = File(dir, "deno.zip")
                fetch(url, zip, "deno")
                verify(zip, "$url.sha256sum", "deno-x86_64-pc-windows-msvc.zip")
                ZipInputStream(zip.inputStream()).use { z ->
                    generateSequence { z.nextEntry }.first { it.name == "deno.exe" }
                    deno.outputStream().use { z.copyTo(it) }
                }
                zip.delete()
                check()
                installing = "组件安装完成"
            } catch (e: Exception) {
                installing = "安装失败：${e.message}。请确认代理已开启"
            }
        }.apply { isDaemon = true }.start()
    }

    fun remove() {
        tool.delete(); deno.delete(); check()
        installing = ""
    }

    fun process(vararg args: String): ProcessBuilder {
        check()
        check(installed) { "请先在菜单里安装 YouTube 组件" }
        val command = mutableListOf(tool.path, "--ignore-config", "--no-warnings", "--encoding", "utf-8",
            "--js-runtimes", "deno:" + deno.path)
        proxyText().takeIf { it.isNotEmpty() }?.let { command += listOf("--proxy", it) }
        command += args
        return ProcessBuilder(command)
    }

    private fun json(vararg args: String): Any? {
        val out = File.createTempFile("saltmv", ".json")
        val error = File.createTempFile("saltmv", ".log")
        try {
            val p = process(*args).redirectOutput(out).redirectError(error).start()
            if (!p.waitFor(90, TimeUnit.SECONDS)) {
                p.destroyForcibly()
                kotlin.error("YouTube 超时，请检查代理")
            }
            check(p.exitValue() == 0) { error.readText().trim().lines().last().take(120).ifEmpty { "访问失败，请检查代理" } }
            return Json(out.readText()).value()
        } finally {
            out.delete(); error.delete()
        }
    }

    private fun Any?.at(key: String) = (this as? Map<*, *>)?.get(key)
    private fun Any?.list() = this as? List<*> ?: emptyList<Any?>()
    private fun Any?.num() = (this as? Double) ?: 0.0
    private fun Any?.str() = this as? String ?: ""

    fun url(id: String) = "https://www.youtube.com/watch?v=$id"

    fun parse(input: String): String? =
        Regex("(?:youtu\\.be/|youtube\\.com/(?:watch\\?(?:.*&)?v=|shorts/))([A-Za-z0-9_-]{11})").find(input)
            ?.let { "yt:" + it.groupValues[1] }

    fun search(words: String, page: Int): List<Candidate> =
        json("--flat-playlist", "-J", "--", "ytsearch${page * 8}:$words").at("entries").list().drop((page - 1) * 8).map {
            Candidate("yt:" + it.at("id").str(), it.at("title").str(), it.at("channel").str().ifEmpty { it.at("uploader").str() },
                it.at("duration").num().toInt(), "https://i.ytimg.com/vi/${it.at("id").str()}/mqdefault.jpg")
        }

    fun options(id: String): List<Variant> {
        require(id.matches(Regex("[A-Za-z0-9_-]{11}")))
        val formats = json("-J", "--no-playlist", "--", url(id)).at("formats").list()
            .filter { it.at("vcodec").str().let { v -> v.isNotEmpty() && v != "none" } && it.at("height").num() > 0 }
        return formats.groupBy { it.at("height").num().toInt() to Math.round(it.at("fps").num()).toInt() }.map { (size, same) ->
            val (height, fps) = size
            // 同一档优先 AVC，其次 VP9，解码更轻
            val v = same.minBy { f -> f.at("vcodec").str().let { if (it.startsWith("avc")) 0 else if (it.startsWith("vp")) 1 else 2 } }
            val bytes = v.at("filesize").num().takeIf { it > 0 } ?: v.at("filesize_approx").num()
            val label = "${height}P · ${v.at("width").num().toInt()}×$height · " + (if (fps > 0) "${fps}帧" else "帧率未知") +
                if (bytes > 0) " · 约${(bytes / 1048576).toInt()}MB" else ""
            Variant("y" + v.at("format_id").str(), label, height * 1000 + fps, url(id))
        }.sortedByDescending { it.height }.ifEmpty { error("没有可下载的清晰度") }
    }
}
