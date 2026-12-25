// 视频嵌入部分移植自 YGHFv/Salt-Extend-Online（GPL-3.0），本模组同样以 GPL-3.0 发布。
package io.saltpv

import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.xuncorp.spw.workshop.api.WorkshopApi
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.text.Normalizer
import java.util.Locale
import java.util.Properties

internal const val UI = "androidx.compose.ui."
private val helper by lazy { WorkshopApi.manager.createConfigManager().getConfig() }
@Volatile private var loadedAt = 0L

/** 界面绘制时会频繁读取设置，一秒内不重复读盘。 */
internal fun config() = helper.also {
    val now = System.currentTimeMillis()
    if (now - loadedAt > 1000) { loadedAt = now; it.reload() }
}
internal fun toast(text: String) = WorkshopApi.ui.toast(text, WorkshopApi.Ui.ToastType.Warning)

/** Salt 1.20.0 宿主接口（混淆名只对该版本有效）。 */
internal object Host {
    val loader: ClassLoader = Composer::class.java.classLoader
    fun type(name: String) = Class.forName(name, false, loader)
    private val monitor by lazy { type("com.xuncorp.pisces.\u0795") }
    private fun flow(name: String) = monitor.getMethod(name).invoke(null) as StateFlow<*>
    private val current by lazy { flow("\u0528") }
    private val progress by lazy { flow("\u052a") }
    private val playingFlow by lazy { flow("\u0529") }

    @Suppress("UNCHECKED_CAST")
    val sheet by lazy { type("androidx.compose.ui.\u0149").getMethod("\u037f").invoke(null) as CompositionLocal<Any> }
    /** 按目标状态判断：开始收起的瞬间就返回 false。 */
    fun expanded(state: Any): Boolean {
        val sheetState = state.javaClass.getMethod("\u037f").invoke(state)
        val target = sheetState.javaClass.getMethod("getTargetValue").invoke(sheetState)
        val name = (target as? Enum<*>)?.name ?: target.toString()
        return if (name.contains("xpand", true) || name.contains("ollaps", true) || name.contains("idden", true))
            name.contains("xpand", true) else state.javaClass.getMethod("\u0528").invoke(state) as Boolean
    }

    data class Song(val id: String, val title: String, val artist: String, val path: String)

    fun song(): Song? {
        val item = current.value ?: return null
        fun s(name: String) = item.javaClass.getMethod(name).invoke(item) as? String ?: ""
        return Song(s("\u037f"), s("\u0528"), s("\u0529"), s("\u052c"))
    }

    fun position() = progress.value?.let { (it.javaClass.getMethod("\u037f").invoke(it) as Long) / 1000.0 } ?: 0.0
    fun playing() = playingFlow.value == true
    /** 歌曲时长（秒）。 */
    fun duration() = progress.value?.let { ((it.javaClass.getMethod("\u0528").invoke(it) as Long) / 1000).toInt() } ?: 0
}

/** 每首歌单独记录：是否看 MV、绑定的 MV、画面偏移。 */
internal object Library {
    private val store get() = File(Paths.data, "songs.properties")
    private var memory: Properties? = null
    /** 开启了 MV 的歌曲：路径到歌名。 */
    fun enabled(): List<Pair<String, String>> = load().let { all ->
        all.stringPropertyNames().filter { it.startsWith("on:") && all.getProperty(it) == "true" }
            .map { it.removePrefix("on:") }.map { it to (all.getProperty("title:$it") ?: File(it).nameWithoutExtension) }
            .sortedBy { it.second }
    }

    @Synchronized
    fun disable(path: String) {
        val all = load()
        all.remove("on:$path")
        store.writer().use { all.store(it, "SALT PV") }
    }

    @Synchronized
    private fun load() = memory ?: Properties().apply { if (store.isFile) store.reader().use { load(it) } }.also { memory = it }

    @Synchronized
    fun put(kind: String, song: Host.Song, value: String) {
        val all = load()
        all.setProperty("$kind:${song.path}", value)
        store.parentFile.mkdirs()
        store.writer().use { all.store(it, "SALT PV") }
    }

    fun get(kind: String, song: Host.Song): String? = load().getProperty("$kind:${song.path}")

    fun value(kind: String, path: String): String? = load().getProperty("$kind:$path")
    fun remove(kind: String, song: Host.Song) {
        val all = load()
        all.remove("$kind:${song.path}")
        store.parentFile.mkdirs()
        store.writer().use { all.store(it, "SALT PV") }
    }
}
