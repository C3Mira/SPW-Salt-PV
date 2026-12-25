package io.saltpv

import androidx.compose.runtime.*
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder

/** 账号登录。Cookie 用 Windows DPAPI 加密保存，只发给对应平台。 */
object Account {
    private val names = mapOf("netease" to "网易云音乐", "bili" to "哔哩哔哩")
    private val dir get() = Paths.data
    private val memory = java.util.concurrent.ConcurrentHashMap<String, String>()

    private fun dpapi(encrypt: Boolean, input: String): String? = runCatching {
        val script = if (encrypt)
            "\$s=[Console]::In.ReadLine(); ConvertTo-SecureString \$s -AsPlainText -Force | ConvertFrom-SecureString"
        else "\$s=[Console]::In.ReadLine(); [Net.NetworkCredential]::new('', (ConvertTo-SecureString \$s)).Password"
        val p = ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive", "-Command", script).start()
        p.outputStream.use { it.write((input + "\n").toByteArray()) }
        val out = p.inputStream.readBytes().decodeToString().trim()
        check(p.waitFor() == 0 && out.isNotEmpty())
        out
    }.getOrNull()

    fun cookie(site: String): String = memory.getOrPut(site) {
        val file = File(dir, "$site.login")
        if (file.isFile) dpapi(false, file.readText()) ?: "" else ""
    }

    /** 请求地址对应的登录 Cookie；其他域名一律不带。 */
    fun cookieFor(url: String): String {
        val uri = URI.create(url)
        if (uri.scheme != "https") return ""
        return when (uri.host) {
            "music.163.com" -> cookie("netease")
            "api.bilibili.com" -> cookie("bili")
            else -> ""
        }
    }

    var panel by mutableStateOf(false)
    var scanning by mutableStateOf("")
        private set
    var qr by mutableStateOf<QrCode?>(null)
        private set
    var hint by mutableStateOf("")
        private set
    var revision by mutableStateOf(0)
        private set
    @Volatile private var turn = 0

    private fun save(site: String, cookie: String) {
        memory[site] = cookie
        dir.mkdirs()
        val secret = dpapi(true, cookie)
        if (secret != null) File(dir, "$site.login").writeText(secret)
        revision++
    }

    fun logout(site: String) {
        File(dir, "$site.login").delete()
        memory[site] = ""
        revision++
    }

    fun stopScan() {
        turn++
        scanning = ""
        qr = null
        hint = ""
    }

    private fun get(url: String): Pair<Any?, String> {
        val c = URI.create(url).toURL().openConnection() as HttpURLConnection
        c.connectTimeout = 8000
        c.readTimeout = 10000
        c.instanceFollowRedirects = false
        c.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64)")
        c.setRequestProperty("Referer", if ("bilibili" in url) "https://www.bilibili.com/" else "https://music.163.com/")
        val body = c.inputStream.use { it.readNBytes(1 shl 20).decodeToString() }
        val cookies = c.headerFields.entries.filter { it.key.equals("Set-Cookie", true) }.flatMap { it.value }
            .map { it.substringBefore(";") }.filter { !it.endsWith("=") }.joinToString("; ")
        return Json(body).value() to cookies
    }

    private fun Any?.at(key: String) = (this as? Map<*, *>)?.get(key)

    /** 扫码登录：网易云、B站。 */
    fun scan(site: String) {
        stopScan()
        val mine = turn
        scanning = site
        hint = "正在生成二维码…"
        Thread {
            try {
                val content: String
                val poll: String
                if (site == "bili") {
                    val data = get("https://passport.bilibili.com/x/passport-login/web/qrcode/generate").first.at("data")
                    content = data.at("url") as String
                    poll = "https://passport.bilibili.com/x/passport-login/web/qrcode/poll?qrcode_key=" +
                        URLEncoder.encode(data.at("qrcode_key") as String, "UTF-8")
                } else {
                    val key = get("https://music.163.com/api/login/qrcode/unikey?type=1").first.at("unikey") as String
                    content = "https://music.163.com/login?codekey=" + URLEncoder.encode(key, "UTF-8")
                    poll = "https://music.163.com/api/login/qrcode/client/login?type=1&key=" + URLEncoder.encode(key, "UTF-8")
                }
                if (mine != turn) return@Thread
                qr = QrCode.encodeText(content, QrCode.Ecc.MEDIUM)
                hint = "打开${names[site]}手机版扫一扫"
                repeat(90) {
                    Thread.sleep(2000)
                    if (mine != turn) return@Thread
                    val (body, cookies) = get(poll)
                    when (val code = ((if (site == "bili") body.at("data") else body).at("code") as? Double)?.toInt()) {
                        if (site == "bili") 0 else 803 -> {
                            check(cookies.isNotEmpty()) { "没有返回登录信息" }
                            save(site, cookies)
                            stopScan()
                            return@Thread
                        }
                        if (site == "bili") 86090 else 802 -> hint = "已扫码，请在手机上确认"
                        if (site == "bili") 86101 else 801, null -> {}
                        else -> error("二维码过期或被拒绝（$code）")
                    }
                }
                hint = "二维码已过期，请重新点登录"
            } catch (e: Exception) {
                if (mine == turn) {
                    qr = null
                    hint = "登录失败：${e.message}"
                }
            }
        }.apply { isDaemon = true }.start()
    }
}
