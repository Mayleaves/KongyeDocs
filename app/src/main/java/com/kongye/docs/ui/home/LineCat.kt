package com.kongye.docs.ui.home

import android.animation.ValueAnimator
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kongye.docs.R
import com.kongye.docs.ui.theme.Kongye
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** 一天中的时段：“我的”页的问候语、小猫的样子和它说的话都按它来 */
enum class DayPart(val greeting: String) {
    MORNING("早上好"), NOON("中午好"), AFTERNOON("下午好"), EVENING("晚上好"), NIGHT("夜深了");

    companion object {
        fun of(hour: Int) = when (hour) {
            in 5..10 -> MORNING
            in 11..12 -> NOON
            in 13..17 -> AFTERNOON
            in 18..22 -> EVENING
            else -> NIGHT
        }
    }
}

// 小猫直接用设计稿（150 × 150 的 SVG）的坐标来画，只取其中 x 6～142、y 16～146 这一块；
// y = 103 是它坐着的地面（统计块的上沿），尾巴从块的边上垂下来。每个单位画成 0.7dp
private const val X0 = 6f
private const val Y0 = 16f
private const val UNITS_W = 136f
private const val UNITS_H = 130f
private const val GROUND = 103f
private const val DP_PER_UNIT = 0.7f
internal const val CAT_W = UNITS_W * DP_PER_UNIT
internal const val CAT_H = UNITS_H * DP_PER_UNIT
internal const val CAT_GROUND_WIDTH_FRACTION = (GROUND - Y0) / UNITS_W

/** 同一姿态的动画稿和系统关闭动画时使用的静态稿。 */
internal enum class CatPose(val animated: Int, val still: Int) {
    SNORE(R.raw.cat_snore, R.raw.cat_snore_still),
    NOON(R.raw.cat_noon, R.raw.cat_noon_still),
    PET(R.raw.cat_pet, R.raw.cat_pet_still),
    FIERCE(R.raw.cat_fierce, R.raw.cat_fierce_still),
    STRETCH(R.raw.cat_stretch, R.raw.cat_stretch_still),
    CLINGY(R.raw.cat_clingy, R.raw.cat_clingy_still),
    WINK(R.raw.cat_wink, R.raw.cat_wink_still),
    JUMP(R.raw.cat_jump, R.raw.cat_jump_still),
    MEOW(R.raw.cat_meow, R.raw.cat_meow_still),
    WAND(R.raw.cat_wand, R.raw.cat_wand_still),
    MOUSE(R.raw.cat_mouse, R.raw.cat_mouse_still),
}

/** 每个动作只播一轮。尾巴、热气等独立循环由 SVG 自己的时间轴驱动。 */
private enum class CatAct(val seconds: Float, val pose: CatPose? = null) {
    PET(3.8f, CatPose.PET), FIERCE(3f, CatPose.FIERCE),
    STRETCH(3.8f, CatPose.STRETCH), CLINGY(3.6f, CatPose.CLINGY),
    WINK(1.8f, CatPose.WINK), TAIL(1.4f), JUMP(1.6f, CatPose.JUMP),
    MEOW(2.9333333f, CatPose.MEOW), YAWN(2.4f),
    WAND(6.4f, CatPose.WAND), MOUSE(6f, CatPose.MOUSE),
}

private object CatPaths {
    private fun p(d: String): Path = PathParser().parsePathString(d).toPath()

    // ---- 坐着（1.svg 闭眼、2.svg 睁眼共用同一个轮廓）----
    val tail = p("M115 91C123 94 128 100 129 107L133 108L130 114L134 120L130 126C129 134 125 138 119 138L115 140C111 134 110 124 110 110L110 103Z")
    val body = p("M33 39L46 51Q55 46 65 51L78 39L77 61L83 64L80 68C98 68 109 76 113 87L116 88L113 94L116 99L112 103L35 103L32 98L35 93L33 87C32 82 33 77 35 73L30 70L34 65Z")
    val earLines = p("M38 48L44 56M73 48L67 56")
    val whiskers = p("M27 75L35 73M28 80L36 77M75 73L84 75M74 77L83 80")
    val paws = p("M44 103A5 5 0 0 1 54 103M61 103A5 5 0 0 1 71 103")
    val leg = p("M90 103C90 95 94 92 100 92")

    val eyesClosed = p("M42 68L51 70M60 70L69 68")
    val mouth = p("M52 77L55.5 75L59 77")

    val moon = p("M128 28A10 10 0 1 0 136.5 44.5A8 8 0 1 1 128 28Z")
    val star = p("M113 26.5L113 33.5M109.5 30L116.5 30")
}

/** 记住这次打开应用后小猫在哪个时段打过招呼，切换页面回来不会重复说 */
private object CatMemory {
    var greeted: DayPart? = null
}

/**
 * 线条小猫：样子跟着时段走（早上、中午睁着眼，下午、晚上眯着眼，深夜打呼噜），每个时段第一次见面会说一句话；
 * 点一下做个小动作（被摸爽了、凶狠猫猫、伸懒腰、黏人猫猫、眨眼、甩尾巴、跳一下、喵一声、打呵欠、扑逗猫棒、拨小老鼠），闲着时偶尔自己伸个懒腰；
 * 连点几下（每次 5～8 下，随机）会冒出一句悄悄话。
 */
@Composable
fun LineCat(part: DayPart, messages: () -> List<String>, modifier: Modifier = Modifier) {
    val resources = androidx.compose.ui.platform.LocalContext.current.resources
    val yarn = remember(resources) { loadCatYarn(resources) }
    val yawn = remember(resources) { loadYawnSvg(resources) }
    val animate = ValueAnimator.areAnimatorsEnabled()
    val artwork = remember(resources, animate) { ConcurrentHashMap<CatPose, CatArtwork>() }
    fun scene(pose: CatPose) = artwork.getOrPut(pose) {
        loadCatArtwork(resources, if (animate) pose.animated else pose.still)
    }
    // 先显示当前时段，再在后台解析其他动作，避免每次点击时解析路径和关键帧。
    val idle = when (part) {
        DayPart.NOON -> scene(CatPose.NOON)
        DayPart.NIGHT -> scene(CatPose.SNORE)
        else -> null
    }
    LaunchedEffect(resources, animate) {
        withContext(Dispatchers.Default) {
            for (pose in CatPose.entries) scene(pose)
        }
    }
    val haptic = LocalHapticFeedback.current
    // 动画时钟（秒），只在绘制时读取，不会引起重组
    val clock = produceState(0f) {
        val start = withFrameNanos { it }
        while (true) withFrameNanos { value = (it - start) / 1_000_000_000f }
    }
    var act by remember { mutableStateOf<CatAct?>(null) }
    var actStart by remember { mutableFloatStateOf(0f) }
    var actId by remember { mutableIntStateOf(0) }
    var lastTap by remember { mutableFloatStateOf(-100f) }
    var taps by remember { mutableIntStateOf(0) }
    var goal by remember { mutableIntStateOf(Random.nextInt(5, 9)) }
    var bubble by remember { mutableStateOf<String?>(null) }
    var bubbleText by remember { mutableStateOf("") }
    var bubbleId by remember { mutableIntStateOf(0) }
    var lastMessage by remember { mutableStateOf("") }
    val currentMessages by rememberUpdatedState(messages)

    fun say(text: String) {
        lastMessage = text
        bubbleText = text
        bubble = text
        bubbleId++
    }

    fun start(a: CatAct) {
        act = a
        actStart = clock.value
        actId++
    }

    LaunchedEffect(actId) {
        val a = act ?: return@LaunchedEffect
        delay((a.seconds * 1000).toLong())
        act = null
    }
    LaunchedEffect(bubbleId) {
        if (bubble == null) return@LaunchedEffect
        delay(3600)
        bubble = null
    }
    // 每个时段第一次见面，打个招呼
    LaunchedEffect(part) {
        if (CatMemory.greeted == part) return@LaunchedEffect
        CatMemory.greeted = part
        delay(800)
        say(catGreetings(part).random())
    }
    // 闲着的时候偶尔自己动一动（睡着时不动）
    LaunchedEffect(part) {
        if (part == DayPart.NIGHT) return@LaunchedEffect
        while (true) {
            delay(Random.nextLong(15_000, 25_000))
            if (act == null && clock.value - lastTap > 6f) start(listOf(CatAct.STRETCH, CatAct.TAIL, CatAct.WINK, CatAct.YAWN, CatAct.WAND, CatAct.MOUSE).random())
        }
    }

    val ink = Kongye.Ink2
    val bg = Kongye.Surface
    val currentAct = act
    val actionArt = currentAct?.pose?.let(::scene)
    Box(modifier) {
        Canvas(
            Modifier.fillMaxSize()
                .semantics {
                    contentDescription = when(act) {
                        CatAct.YAWN -> "小猫，打呵欠"
                        CatAct.WAND -> "小猫，扑逗猫棒"
                        CatAct.MOUSE -> "小猫，拨小老鼠"
                        else -> if(part==DayPart.NIGHT && act==null) "小猫，打呼噜" else "小猫"
                    }
                    customActions = listOf("打呵欠" to CatAct.YAWN,"扑逗猫棒" to CatAct.WAND,"拨小老鼠" to CatAct.MOUSE).map { (label,action) ->
                        androidx.compose.ui.semantics.CustomAccessibilityAction(label) { lastTap=clock.value; start(action); true }
                    }
                }
                .clickable(remember { MutableInteractionSource() }, indication = null) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    lastTap = clock.value
                    start(CatAct.entries.filter { it != act }.random())
                    taps++
                    if (taps >= goal) {
                        taps = 0
                        goal = Random.nextInt(5, 9)
                        say(currentMessages().filter { it != lastMessage }.random())
                    }
                },
        ) {
            val t = clock.value
            val a = currentAct
            val elapsed = (t - actStart).coerceAtLeast(0f)
            val p = if (a == null) 0f else (elapsed / a.seconds).coerceIn(0f, 1f)
            val k = size.width / UNITS_W
            withTransform({
                scale(k, k, pivot = Offset.Zero)
                translate(-X0, -Y0)
            }) {
                when {
                    a == null && idle != null -> drawCatArtwork(idle, t, ink, bg)
                    (a == CatAct.WAND || a == CatAct.MOUSE) && actionArt != null ->
                        drawCatArtwork(actionArt, elapsed, ink, bg)
                    else -> drawCatWithDayProps(part, t, ink, bg, yarn, idle?.meal) {
                        when {
                            actionArt != null -> drawCatArtwork(actionArt, elapsed, ink, bg)
                            a == CatAct.YAWN -> drawYawnSvg(yawn, p, ink, bg)
                            else -> drawRestingCat(part, a == CatAct.TAIL, p, t, ink, bg)
                        }
                    }
                }
            }
        }
        // 小猫说的话：气泡贴在它脑袋左边，尖角指向它，不占布局
        Box(
            Modifier.layout { measurable, _ ->
                val placeable = measurable.measure(Constraints(maxWidth = 228.dp.roundToPx()))
                val unit = DP_PER_UNIT.dp.toPx()
                val tipX = ((24f - X0) * unit).toInt()
                val tipY = ((70f - Y0) * unit).toInt()
                layout(0, 0) { placeable.place(tipX - placeable.width, tipY - placeable.height / 2) }
            },
        ) {
            AnimatedVisibility(
                bubble != null,
                enter = fadeIn(tween(180)) + scaleIn(tween(220), initialScale = 0.85f, transformOrigin = TransformOrigin(1f, 0.5f)),
                exit = fadeOut(tween(300)) + scaleOut(tween(300), targetScale = 0.9f, transformOrigin = TransformOrigin(1f, 0.5f)),
            ) { CatBubble(bubbleText) }
        }
    }
}

/** 气泡：圆角矩形和右侧的尖角是同一条轮廓，填充、描边、阴影一次画完，连接处不会多出一条竖线 */
private class BubbleShape(private val corner: Dp, private val tailWidth: Dp, private val tailHeight: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val tw = with(density) { tailWidth.toPx() }
        val w = size.width - tw
        val h = size.height
        val r = min(with(density) { corner.toPx() }, h / 2)
        val th = min(with(density) { tailHeight.toPx() }, h - 2 * r)
        val cy = h / 2
        val path = Path().apply {
            moveTo(r, 0f)
            lineTo(w - r, 0f)
            arcTo(Rect(w - 2 * r, 0f, w, 2 * r), -90f, 90f, false)
            lineTo(w, cy - th / 2)
            lineTo(size.width, cy)
            lineTo(w, cy + th / 2)
            lineTo(w, h - r)
            arcTo(Rect(w - 2 * r, h - 2 * r, w, h), 0f, 90f, false)
            lineTo(r, h)
            arcTo(Rect(0f, h - 2 * r, 2 * r, h), 90f, 90f, false)
            lineTo(0f, r)
            arcTo(Rect(0f, 0f, 2 * r, 2 * r), 180f, 90f, false)
            close()
        }
        return Outline.Generic(path)
    }
}

private val bubbleTail = 7.dp

@Composable
private fun CatBubble(text: String) {
    val shape = remember { BubbleShape(12.dp, bubbleTail, 11.dp) }
    Box(
        Modifier.widthIn(max = 220.dp).shadow(3.dp, shape).background(Kongye.Surface, shape)
            .border(0.6.dp, Kongye.Line2, shape)
            .padding(start = 12.dp, end = 12.dp + bubbleTail, top = 8.dp, bottom = 8.dp),
    ) { Text(text, fontSize = 13.sp, lineHeight = 18.sp, color = Kongye.Ink2) }
}

internal class CatYarn(val ball: Path, val strand: Path) {
    val stroke = Stroke(2.1f, cap = StrokeCap.Round, join = StrokeJoin.Round)
}

/** 线头从猫身后穿过，线球和鱼碗在前，均不跟随猫身缩放。 */
internal inline fun DrawScope.drawCatWithDayProps(
    part: DayPart, t: Float, ink: Color, bg: Color, yarn: CatYarn, meal: CatArtwork?,
    drawCat: DrawScope.() -> Unit,
) {
    drawSky(part, t, ink)
    if (part == DayPart.AFTERNOON) drawPath(yarn.strand, ink, style = yarn.stroke)
    drawCat()
    when (part) {
        DayPart.NOON -> drawCatArtwork(requireNotNull(meal), t, ink, bg)
        DayPart.AFTERNOON -> {
            drawCircle(bg, radius = 9f, center = Offset(18f, 94f))
            drawPath(yarn.ball, ink, style = yarn.stroke)
        }
        else -> Unit
    }
}

private fun DrawScope.drawSky(
    part: DayPart, t: Float, ink: Color,
) {
    fun line(w: Float) = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round)
    // 背景小物件：早上一个慢慢转的太阳，晚上和深夜一弯月亮
    when (part) {
        DayPart.MORNING -> {
            drawCircle(ink, 5.5f, Offset(127f, 40f), style = line(2f))
            rotate(t * 18f, pivot = Offset(127f, 40f)) {
                for (i in 0 until 8) rotate(i * 45f, pivot = Offset(127f, 40f)) {
                    drawLine(ink, Offset(127f, 31.5f), Offset(127f, 28.5f), strokeWidth = 2f, cap = StrokeCap.Round)
                }
            }
        }
        DayPart.NOON, DayPart.AFTERNOON -> Unit
        DayPart.EVENING, DayPart.NIGHT -> {
            drawPath(CatPaths.moon, ink, style = line(2f))
            drawPath(CatPaths.star, ink.copy(alpha = 0.35f + 0.45f * (0.5f + 0.5f * sin(t * 2.4f))), style = line(1.6f))
        }
    }
}

// 保留没有替换稿的日常坐姿和甩尾动作。
private fun DrawScope.drawRestingCat(
    part: DayPart, wag: Boolean, p: Float, t: Float, ink: Color, bg: Color,
) {
    fun line(w: Float) = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val swing = if (wag) sin(p * PI.toFloat() * 4f) * 18f * (1f - p * 0.4f) else sin(t * 1.3f) * 3f
    rotate(swing, pivot = Offset(112f, 97f)) {
        drawPath(CatPaths.tail, bg)
        drawPath(CatPaths.tail, ink, style = line(2.4f))
    }
    drawPath(CatPaths.body, bg)
    drawPath(CatPaths.body, ink, style = line(2.4f))
    drawPath(CatPaths.earLines, ink, style = line(1.6f))
    if ((wag || part == DayPart.MORNING) && t % 4.3f >= 0.13f) {
        drawCatEye(45.5f, 8f, ink, bg, ::line)
        drawCatEye(65.5f, -8f, ink, bg, ::line)
    } else {
        drawPath(CatPaths.eyesClosed, ink, style = line(2.2f))
    }
    drawPath(CatPaths.mouth, ink, style = line(1.6f))
    drawPath(CatPaths.whiskers, ink, style = line(1.7f))
    drawPath(CatPaths.paws, ink, style = line(2f))
    drawPath(CatPaths.leg, ink, style = line(2f))
}

private fun DrawScope.drawCatEye(cx: Float, tilt: Float, ink: Color, bg: Color, line: (Float) -> Stroke, pupil: Float = 2.2f) {
    rotate(tilt, pivot = Offset(cx, 68.5f)) {
        drawOval(bg, Offset(cx - 6.2f, 68.5f - 3.8f), Size(12.4f, 7.6f))
        drawOval(ink, Offset(cx - 6.2f, 68.5f - 3.8f), Size(12.4f, 7.6f), style = line(1.6f))
    }
    drawLine(ink, Offset(cx, 65f), Offset(cx, 72f), strokeWidth = pupil, cap = StrokeCap.Round)
}

/** 每个时段第一次见面时说的话 */
fun catGreetings(part: DayPart): List<String> = when (part) {
    DayPart.MORNING -> listOf(
        "早呀，今天打算怎么过？",
        "早上好！先把今天最想做的一件事写下来吧",
        "睡饱了吗？伸个懒腰再出发",
        "早饭吃了吗？别空着肚子出门哦",
    )
    DayPart.NOON -> listOf(
        "中午啦，吃饭了吗？",
        "吃饱了才有力气写字",
        "午饭吃的什么？给我留点小鱼干",
        "吃完饭眯一会儿吧，我帮你看着",
    )
    DayPart.AFTERNOON -> listOf(
        "下午容易犯困，起来走两步吧",
        "喝口水，再接着忙",
        "今天的事做得怎么样啦？",
        "来点下午茶吗？我要猫条",
    )
    DayPart.EVENING -> listOf(
        "晚上好，今天辛苦啦",
        "今天有什么想记下来的吗？",
        "晚饭吃了吗？别饿着自己",
        "把今天的心情写下来吧",
    )
    DayPart.NIGHT -> listOf(
        "夜深了，早点睡觉吧",
        "再熬夜，我就要咬你了",
        "嘘……我先睡了，你也快去睡",
        "明天的事，明天再写也来得及",
    )
}

/** 连点小猫后冒出来的悄悄话：当前时段的话，再加上一些什么时候都能说的 */
fun catMessages(part: DayPart, words: Int, days: Int): List<String> {
    val w = String.format(Locale.US, "%,d", words)
    return catGreetings(part) + listOf(
        "喵～ 被你发现啦",
        if (words > 0) "你已经写下 $w 个字，我都记着呢" else "还一个字都没写呢，我在等你",
        "今天是我们相伴的第 $days 天",
        "别戳啦，毛都要被摸秃了",
        "摸头可以，摸肚子不行！",
        "偷偷告诉你：「关于」里的叶子也能点",
        "愿每一片叶子，都有字可落",
    )
}

internal fun loadCatYarn(resources: android.content.res.Resources): CatYarn {
    val parser = android.util.Xml.newPullParser()
    val paths = mutableMapOf<String, Path>()
    resources.openRawResource(R.raw.cat_yarn).use { input ->
        parser.setInput(input, "UTF-8")
        while (parser.eventType != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
            if (parser.eventType == org.xmlpull.v1.XmlPullParser.START_TAG && parser.name == "path") {
                val id = requireNotNull(parser.getAttributeValue(null, "id"))
                val data = requireNotNull(parser.getAttributeValue(null, "d"))
                paths[id] = PathParser().parsePathString(data).toPath()
            }
            parser.next()
        }
    }
    return CatYarn(ball = paths.getValue("ball"), strand = paths.getValue("strand"))
}
