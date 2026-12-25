package io.saltpv

import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.Executors

/** 所有文件都放在 Salt 安装目录的 SALT PV 文件夹；目录不可写时退回用户目录。 */
internal object Paths {
    val root: File by lazy {
        val app = ProcessHandle.current().info().command().map { File(it).parentFile }.orElse(null)
        val inApp = app?.let { File(it, "SALT PV") }
        val dir = if (inApp != null && (inApp.isDirectory || inApp.mkdirs()) && inApp.canWrite()) inApp
        else File(System.getenv("LOCALAPPDATA") ?: System.getProperty("user.home"), "SALT PV")
        dir.mkdirs()
        migrate(dir, app)
        dir
    }
    val data get() = File(root, "data").apply { mkdirs() }
    val cache get() = File(root, "cache").apply { mkdirs() }
    val logs get() = File(root, "logs").apply { mkdirs() }

    /** 旧版 Salt MV 的设置和缓存移过来，只做一次。 */
    private fun migrate(dir: File, app: File?) {
        fun move(from: File, to: File) {
            if (!from.isDirectory) return
            to.mkdirs()
            from.listFiles().orEmpty().filter { it.isFile }.forEach { file ->
                val target = File(to, file.name)
                if (!target.exists()) file.renameTo(target)
            }
        }
        System.getenv("APPDATA")?.let { move(File(it, "SaltMV"), File(dir, "data")) }
        app?.let { move(File(it, "SaltMV缓存"), File(dir, "cache")) }
    }
}

/** 日志级别：0 关闭，1 基础，2 详细。不记录账号信息和完整网址。 */
internal object Log {
    @Volatile var level = 1
    private val writer = Executors.newSingleThreadExecutor { Thread(it, "salt-pv-log").apply { isDaemon = true } }
    private val time = DateTimeFormatter.ofPattern("HH:mm:ss.SSS")

    fun load() {
        level = config().get("log", "1").toIntOrNull() ?: 1
        writer.execute {
            Paths.logs.listFiles().orEmpty().filter { System.currentTimeMillis() - it.lastModified() > 7 * 86_400_000L }
                .forEach { it.delete() }
        }
    }

    fun basic(text: String) = write(1, text)
    fun detail(text: String) = write(2, text)
    fun error(text: String, cause: Throwable) {
        val real = (cause as? java.lang.reflect.InvocationTargetException)?.targetException ?: cause
        write(1, "错误 $text: $real" + if (level >= 2) "\n" + real.stackTraceToString().take(3000) else "")
    }

    private fun write(need: Int, text: String) {
        if (level < need) return
        val now = LocalDateTime.now()
        writer.execute {
            runCatching {
                val file = File(Paths.logs, "saltpv-${now.toLocalDate()}.log")
                if (file.length() < 5_000_000) file.appendText(now.format(time) + " " + text.replace(Regex("\\?[^\\s\"]{12,}"), "?…") + "\n")
            }
        }
    }

    fun memory() {
        if (level < 2) return
        val r = Runtime.getRuntime()
        detail("内存 堆 ${(r.totalMemory() - r.freeMemory()) / 1048576}MB / ${r.maxMemory() / 1048576}MB，线程 ${Thread.activeCount()}")
    }
}
