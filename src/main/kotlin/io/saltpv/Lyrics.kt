package io.saltpv

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import com.moriafly.salt.ui.SaltTheme
import com.xuncorp.spw.workshop.api.PlaybackExtensionPoint
import com.xuncorp.spw.workshop.api.WorkshopApi
import kotlinx.coroutines.delay

internal const val MAIN = "原文"
internal const val TRANS = "翻译"
internal const val ROMA = "罗马音"

/** MV 歌词的外观设置，全部歌曲共用。 */
internal object LyricStyle {
    var style by mutableStateOf("卡片")
    var order by mutableStateOf(listOf(ROMA, MAIN, TRANS))
    var shown by mutableStateOf(setOf(MAIN, TRANS))
    var background by mutableStateOf(true)
    var opacity by mutableStateOf(0.45f)
    var motion by mutableStateOf("淡入")
    var locked by mutableStateOf(false)
    var color by mutableStateOf("白")
    var size by mutableStateOf(24)
    var x by mutableStateOf(0.5f)
    var y by mutableStateOf(0.9f)
    val colors = mapOf("白" to Color.White, "黄" to Color(0xffffd54f), "青" to Color(0xff4fc3ff),
        "粉" to Color(0xffff80ab), "绿" to Color(0xff9ccc65))

    fun load() {
        val c = config()
        style = if (c.get("lyricStyle", "卡片") == "弹幕") "弹幕" else "卡片"
        val all = listOf(ROMA, MAIN, TRANS)
        val saved = c.get("lyricOrder", "").split(",").filter { it in all }.distinct()
        order = saved + all.filter { it !in saved }
        shown = c.get("lyricShown", "$MAIN,$TRANS").split(",").filter { it in all }.toSet()
        background = c.get("lyricBackground", style != "弹幕")
        opacity = c.get("lyricOpacity", "0.45").toFloatOrNull() ?: 0.45f
        motion = c.get("lyricMotion", "淡入").takeIf { it == "上浮" || it == "无" } ?: "淡入"
        locked = c.get("lyricLocked", false)
        color = c.get("lyricColor", "白")
        size = c.get("lyricSize", "24").toIntOrNull() ?: 24
        x = c.get("lyricX", "0.5").toFloatOrNull() ?: 0.5f
        y = c.get("lyricY", "0.9").toFloatOrNull() ?: 0.9f
    }

    fun save() {
        val c = config()
        listOf<Pair<String, Any>>("lyricStyle" to style, "lyricOrder" to order.joinToString(","),
            "lyricShown" to shown.joinToString(","), "lyricBackground" to background, "lyricOpacity" to opacity.toString(),
            "lyricMotion" to motion, "lyricColor" to color, "lyricSize" to size.toString(),
            "lyricLocked" to locked, "lyricX" to x.toString(), "lyricY" to y.toString()).forEach { c.set(it.first, it.second) }
        c.save()
    }

    fun choose(name: String) {
        style = name
        background = name != "弹幕"
        x = 0.5f
        y = if (name == "弹幕") 0.97f else 0.88f
        save()
    }

    fun move(name: String, step: Int) {
        val list = order.toMutableList()
        val from = list.indexOf(name)
        list.removeAt(from)
        list.add((from + step).coerceIn(0, list.size), name)
        order = list
        save()
    }
}

/** 只有真正的注音才算：全是拉丁字母，且不是原文本身。 */
internal fun isRoman(text: String, main: String): Boolean {
    // 原文本身就是拉丁字母（如英文歌）时不存在罗马音
    if (main.none { it.isLetter() && Character.UnicodeScript.of(it.code) != Character.UnicodeScript.LATIN }) return false
    val letters = text.filter { it.isLetter() }
    if (letters.isEmpty() || letters.any { Character.UnicodeScript.of(it.code) != Character.UnicodeScript.LATIN }) return false
    return !text.filterNot { it.isWhitespace() }.equals(main.filterNot { it.isWhitespace() }, ignoreCase = true)
}

@Composable
private fun LyricText(text: AnnotatedString, size: Int, color: Color, bold: Boolean) {
    val base = SaltTheme.textStyles.main.copy(color = color, fontSize = size.sp, lineHeight = (size * 1.45f).sp,
        textAlign = TextAlign.Center, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)
    Box(contentAlignment = Alignment.Center) {
        // 弹幕样式先描一圈深色边
        if (LyricStyle.style == "弹幕") BasicText(text.text, style = base.copy(color = Color(0xcc000000),
            drawStyle = Stroke(width = size / 7f * LocalDensity.current.density)), maxLines = 2)
        BasicText(text, style = base, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

private class Place(val xFraction: Float, val yFraction: Float, val reserved: Int) : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection,
        popupContentSize: IntSize): IntOffset {
        val x = ((windowSize.width - popupContentSize.width) * xFraction).toInt()
        val free = (windowSize.height - popupContentSize.height - reserved).coerceAtLeast(0)
        return IntOffset(x, (free * yFraction).toInt())
    }
}

/** 独立的一层：可以用鼠标拖动；控制栏隐藏后自动下沉。 */
@Composable
internal fun MvLyrics(window: IntSize) {
    var line by remember { mutableStateOf<PlaybackExtensionPoint.LyricsLine?>(null) }
    var extra by remember { mutableStateOf("" to "") }
    var now by remember { mutableStateOf(0L) }
    LaunchedEffect(Video.song?.id) {
        line = null
        while (true) {
            now = (Host.position() * 1000).toLong()
            val next = runCatching { WorkshopApi.playback.getLyricsLines().lastOrNull { it.startTime <= now } }.getOrNull()
            if (next?.startTime != line?.startTime) extra = next?.let { HostBridge.extras(it.startTime) } ?: ("" to "")
            line = next
            delay(100)
        }
    }
    val current = line?.takeIf { it.pureMainText.isNotBlank() } ?: return
    val density = LocalDensity.current
    val reserved = with(density) { 120.dp.roundToPx() }
    Popup(popupPositionProvider = Place(LyricStyle.x, LyricStyle.y, reserved)) {
        val shape = RoundedCornerShape(16.dp)
        val alpha = if (LyricStyle.background) LyricStyle.opacity else 0f
        val widest = with(density) { (window.width * .84f).toDp() }
        Box(Modifier.padding(8.dp).clip(shape).background(Color.Black.copy(alpha = alpha))
            .pointerInput(window, LyricStyle.locked) {
                if (LyricStyle.locked) return@pointerInput
                var start = java.awt.Point()
                var from = 0f to 0f
                detectDragGestures(
                    onDragStart = {
                        start = java.awt.MouseInfo.getPointerInfo().location
                        from = LyricStyle.x to LyricStyle.y
                    },
                    onDragEnd = { LyricStyle.save() },
                ) { change, _ ->
                    change.consume()
                    val at = java.awt.MouseInfo.getPointerInfo().location
                    LyricStyle.x = (from.first + (at.x - start.x) * density.density / window.width).coerceIn(0f, 1f)
                    LyricStyle.y = (from.second + (at.y - start.y) * density.density / window.height).coerceIn(0f, 1f)
                }
            }.padding(horizontal = 18.dp, vertical = 8.dp).widthIn(max = widest)) {
            AnimatedContent(current to extra, contentAlignment = Alignment.Center, transitionSpec = {
                val change = when (LyricStyle.motion) {
                    "上浮" -> (slideInVertically(tween(220)) { it / 6 } + fadeIn(tween(220))) togetherWith fadeOut(tween(90))
                    "无" -> EnterTransition.None togetherWith ExitTransition.None
                    else -> fadeIn(tween(200)) togetherWith fadeOut(tween(90))
                }
                change using null
            }) { (shown, more) ->
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    val tone = LyricStyle.colors[LyricStyle.color] ?: Color.White
                    val small = (LyricStyle.size * .66f).toInt()
                    for (part in LyricStyle.order) {
                        if (part !in LyricStyle.shown) continue
                        when (part) {
                            MAIN -> LyricText(AnnotatedString(shown.pureMainText), LyricStyle.size, tone, true)
                            TRANS -> more.first.ifBlank { shown.pureSubText.orEmpty() }
                                .takeIf { it.isNotBlank() && it.trim() != shown.pureMainText.trim() }
                                ?.let { LyricText(AnnotatedString(it), small, Color(0xe6ffffff), false) }
                            ROMA -> more.second.takeIf { isRoman(it, shown.pureMainText) }
                                ?.let { LyricText(AnnotatedString(it), small, Color(0xccffffff), false) }
                        }
                    }
                }
            }
        }
    }
}
