package io.saltpv

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.Box
import com.xuncorp.spw.workshop.api.hook.ComposableHook
import com.xuncorp.spw.workshop.api.hook.UiHookCall

/** 控制栏用 Salt 自带的“自动隐藏播放控件”，播放 PV 时临时打开，之后恢复用户原来的设置。 */
internal object NativeBar {
    private val type by lazy { Host.type("com.xuncorp.voxzen.util.AppConfig") }
    private val instance by lazy { type.getField("INSTANCE").get(null) }

    fun apply(active: Boolean) {
        runCatching {
            val saved = config().get("barBefore", "")
            val read = type.getMethod("getAutoHideMiniPlayerControls")
            val write = type.getMethod("updateAutoHideMiniPlayerControls", java.lang.Boolean.TYPE)
            if (active) {
                if (saved.isEmpty()) Video.setting("barBefore", (read.invoke(instance) as Boolean).toString())
                if (read.invoke(instance) != true) write.invoke(instance, true)
            } else if (saved.isNotEmpty()) {
                write.invoke(instance, saved.toBoolean())
                Video.setting("barBefore", "")
            }
        }.onFailure { Log.error("控制栏自动隐藏", it) }
    }

    /** 鼠标在主窗口里的位置；第二项表示是否停在底部控制栏上。 */
    fun pointer(): Pair<java.awt.Point, Boolean>? {
        val frame = java.awt.Frame.getFrames().filter { it.isShowing && it.width > 500 }.maxByOrNull { it.width * it.height }
            ?: return null
        val at = java.awt.MouseInfo.getPointerInfo()?.location ?: return null
        if (!frame.bounds.contains(at)) return null
        return at to (at.y > frame.y + frame.height - 130)
    }

    /** 原生功能不会淡出歌名，这里单独补上。 */
    val title = Animatable(1f)
}

internal class Title : ComposableHook() {
    private val original by lazy {
        Host.type("com.xuncorp.voxzen.ui.player.mini.\u052d").getMethod("\u037f", Host.type("kotlin.jvm.functions.Function0"),
            Modifier::class.java, Host.type("com.xuncorp.voxzen.ui.player.mini.\u052e"), Composer::class.java,
            Integer.TYPE, Integer.TYPE)
    }

    @Composable
    override fun Content(call: UiHookCall) {
        val click = call.getArgument(0)
        val modifier = call.getArgument(1) as? Modifier
        val state = call.getArgument(2)
        val inside: @Composable (Modifier?) -> Unit = { m ->
            var defaults = 0
            if (m == null) defaults = defaults or 2
            if (state == null) defaults = defaults or 4
            original.invoke(null, click, m, state, currentComposer, 0, defaults)
        }
        // 迷你播放条保持原样
        if (!Host.expanded(Host.sheet.current)) return inside(modifier)
        Box((modifier ?: Modifier).graphicsLayer { alpha = NativeBar.title.value }, propagateMinConstraints = true) {
            inside(Modifier)
        }
    }
}
