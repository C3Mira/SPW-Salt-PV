package io.saltpv

import com.xuncorp.spw.workshop.api.WorkshopApi
import kotlinx.coroutines.flow.StateFlow

/** Salt 1.20.0 内部功能：按歌曲播放、读取翻译与罗马音。 */
internal object HostBridge {
    private val controllerType by lazy { Host.type("com.xuncorp.voxzen.service.PlaybackController") }
    private val controller by lazy { controllerType.getField("INSTANCE").get(null) }

    /** 加入播放队列并播放，不清空原队列。歌曲信息以曲库为准。 */
    fun play(path: String, fallbackTitle: String, fallbackArtist: String) {
        fun start(id: String, title: String, artist: String, album: String, albumArtist: String) = runCatching {
            val item = Host.type("com.xuncorp.pisces.PiscesMediaItem")
            val s = String::class.java
            val created = item.getConstructor(s, s, s, s, s, s).newInstance(id, title, artist, album, albumArtist, path)
            controllerType.getMethod("addToPlay", item).invoke(controller, created)
            Log.basic("从管理中心播放")
        }.onFailure { Log.error("播放歌曲", it); toast("无法播放这首歌") }
        runCatching {
            WorkshopApi.library.getAllTracks().whenComplete { list, _ ->
                val found = list?.firstOrNull { it.path == path }
                javax.swing.SwingUtilities.invokeLater {
                    if (found != null) start(found.id, found.title, found.artist, found.album, found.albumArtist)
                    else start(path, fallbackTitle, fallbackArtist, "", fallbackArtist)
                }
            }
        }.onFailure { Log.error("读取曲库", it); start(path, fallbackTitle, fallbackArtist, "", fallbackArtist) }
    }

    /** 当前歌曲（有歌词, 有翻译, 有罗马音）。 */
    fun available(): Triple<Boolean, Boolean, Boolean> {
        val lines = runCatching { WorkshopApi.playback.getLyricsLines() }.getOrDefault(emptyList())
            .filter { it.pureMainText.isNotBlank() }
        var translated = false
        var roman = false
        for (line in lines) {
            val (t, r) = extras(line.startTime)
            val sub = t.ifBlank { line.pureSubText.orEmpty() }
            if (sub.isNotBlank() && sub.trim() != line.pureMainText.trim()) translated = true
            if (isRoman(r, line.pureMainText)) roman = true
            if (translated && roman) break
        }
        return Triple(lines.isNotEmpty(), translated, roman)
    }

    private fun Any.call(name: String) = javaClass.getMethod(name).invoke(this)

    /** 返回（翻译, 罗马音），读不到时为空。 */
    fun extras(start: Long): Pair<String, String> = runCatching {
        val service = controllerType.getMethod("getService\$Voxzen_composeApp").invoke(controller)!!
        val content = (service.call("getLyricsContent\$Voxzen_composeApp") as StateFlow<*>).value!!
        val lines = content.call("getDocument")!!.call("\u0528") as List<*>
        val line = lines.firstOrNull { it!!.call("\u037f") == start }!!
        val roma = (line.call("\u052c") as? List<*>).orEmpty()
            .mapNotNull { ((it as? Pair<*, *>)?.first?.call("\u0529") as? String)?.trim()?.takeIf(String::isNotEmpty) }
        (line.call("\u052a") as? String).orEmpty() to roma.joinToString(" ")
    }.getOrDefault("" to "")

    /** Windows 原生的文件选择框。在后台线程调用。 */
    fun chooseVideo(): String? = runCatching {
        val script = """
            Add-Type -AssemblyName System.Windows.Forms
            [System.Windows.Forms.Application]::EnableVisualStyles()
            [Console]::OutputEncoding = [System.Text.Encoding]::UTF8
            ${'$'}d = New-Object System.Windows.Forms.OpenFileDialog
            ${'$'}d.Title = '选择这首歌的 MV'
            ${'$'}d.Filter = '视频文件|*.mp4;*.mkv;*.webm;*.mov;*.avi;*.flv;*.wmv;*.m4v;*.ts|所有文件|*.*'
            ${'$'}o = New-Object System.Windows.Forms.Form -Property @{TopMost = ${'$'}true}
            if (${'$'}d.ShowDialog(${'$'}o) -eq 'OK') { ${'$'}d.FileName }
        """.trimIndent()
        val encoded = java.util.Base64.getEncoder().encodeToString(script.toByteArray(Charsets.UTF_16LE))
        val p = ProcessBuilder("powershell.exe", "-NoProfile", "-STA", "-EncodedCommand", encoded).start()
        p.outputStream.close()
        val out = p.inputStream.readBytes().decodeToString().trim().removePrefix("\uFEFF")
        p.waitFor()
        out.takeIf { it.isNotEmpty() }
    }.getOrElse { toast("无法打开文件选择框：${it.message}"); null }

    fun cover(id: String, done: (ByteArray?) -> Unit) {
        runCatching { WorkshopApi.library.getCoverById(id).whenComplete { bytes, _ -> done(bytes) } }.onFailure { done(null) }
    }
}
