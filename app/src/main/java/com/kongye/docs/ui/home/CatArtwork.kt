package com.kongye.docs.ui.home

import android.content.res.Resources
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.Xml
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.PathParser
import com.kongye.docs.R
import com.kongye.docs.ui.theme.Kongye
import org.xmlpull.v1.XmlPullParser

/** A scene belongs to one LineCat. Paths, paints and animation buffers are reused across frames. */
internal class CatArtwork(
    val root: CatNode,
    val bodyScale: Float = 1f,
    val bodyLeft: Float = 0f,
    val ground: Float = 103f,
    val meal: CatArtwork? = null,
) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
}

internal data class CatNode(
    val path: Path?,
    val role: String,
    val fill: Int,
    val stroke: Int,
    val width: Float,
    val dash: DashPathEffect?,
    val matrix: Matrix?,
    val clip: Path?,
    val opacity: Float,
    val fillOpacity: Float,
    val animations: List<CatKeyframes>,
    val children: List<CatNode>,
)

// Only the vector elements used by the packaged cat resources are supported.
private val transformPattern = Regex("""(rotate|translate|scale)\(([^)]+)\)""")
private val separator = Regex("[ ,]+")
private const val CAT_INK = 0xFF424242.toInt()
private const val WHITE = android.graphics.Color.WHITE
private const val RED = 0xFFF54A45.toInt()

private fun parseColor(value: String): Int = when (value) {
    "none" -> 0
    "#fff", "#ffffff" -> WHITE
    else -> android.graphics.Color.parseColor(value)
}

private fun parseTransform(value: String) = Matrix().apply {
    for (match in transformPattern.findAll(value)) {
        val v = match.groupValues[2].split(separator).map(String::toFloat)
        when (match.groupValues[1]) {
            "translate" -> preTranslate(v[0], v[1])
            "scale" -> preScale(v[0], v.last())
            "rotate" -> preRotate(v[0], v[1], v[2])
        }
    }
}

private class CatReader(private val xml: XmlPullParser) {
    private val clips = mutableMapOf<String, Path>()
    private fun attr(name: String): String? = xml.getAttributeValue(null, name)
    private fun number(name: String) = requireNotNull(attr(name)).toFloat()

    private fun shape(): Path? = when (xml.name) {
        "path" -> PathParser.createPathFromPathData(requireNotNull(attr("d"))).apply {
            if (attr("fill-rule") == "evenodd") fillType = Path.FillType.EVEN_ODD
        }
        "line" -> Path().apply {
            moveTo(number("x1"), number("y1"))
            lineTo(number("x2"), number("y2"))
        }
        "circle" -> Path().apply { addCircle(number("cx"), number("cy"), number("r"), Path.Direction.CW) }
        "ellipse" -> Path().apply {
            val x = number("cx")
            val y = number("cy")
            val rx = number("rx")
            val ry = number("ry")
            addOval(x - rx, y - ry, x + rx, y + ry, Path.Direction.CW)
        }
        else -> null
    }

    // Read one subtree, leaving the parser on its closing tag. Resolve inherited paint once.
    fun node(parentFill: Int = CAT_INK, parentStroke: Int = 0, parentWidth: Float = 1f): CatNode {
        val tag = xml.name
        val id = attr("id")
        val path = shape()
        val role = attr("data-role").orEmpty()
        val fill = attr("fill")?.let(::parseColor) ?: parentFill
        val stroke = attr("stroke")?.let(::parseColor) ?: parentStroke
        val width = attr("stroke-width")?.toFloat() ?: parentWidth
        val dash = attr("stroke-dasharray")?.let {
            DashPathEffect(it.split(separator).map(String::toFloat).toFloatArray(), 0f)
        }
        val transform = attr("transform")?.let(::parseTransform)
        val clip = attr("clip-path")?.let { clips.getValue(it.removePrefix("url(#").removeSuffix(")")) }
        val opacity = attr("opacity")?.toFloat() ?: 1f
        val fillOpacity = attr("fill-opacity")?.toFloat() ?: 1f
        val children = mutableListOf<CatNode>()
        val animations = mutableListOf<CatKeyframes>()
        while (xml.next() != XmlPullParser.END_TAG) {
            if (xml.eventType != XmlPullParser.START_TAG) continue
            when (xml.name) {
                "animate", "animateTransform" -> {
                    animations += CatKeyframes(xml)
                    check(xml.nextTag() == XmlPullParser.END_TAG)
                }
                "title", "defs" -> node()
                else -> children += node(fill, stroke, width)
            }
        }
        if (tag == "clipPath") {
            clips[requireNotNull(id)] = Path().apply {
                for (child in children) {
                    val part = requireNotNull(child.path)
                    child.matrix?.let { part.transform(it) }
                    addPath(part)
                }
            }
        }
        // SVG animateTransform replaces this node's base transform, not its parent's.
        val matrix = transform?.takeUnless {
            animations.any { a -> a.property == "rotate" || a.property == "translate" || a.property == "scale" }
        }
        return CatNode(path, role, fill, stroke, width, dash, matrix, clip, opacity, fillOpacity, animations, children)
    }
}

internal fun loadCatArtwork(resources: Resources, id: Int): CatArtwork {
    val root = resources.openRawResource(id).use { stream ->
        val xml = Xml.newPullParser()
        xml.setInput(stream, "UTF-8")
        xml.nextTag()
        check(xml.name == "svg")
        CatReader(xml).node()
    }
    val group = root.children.single()
    if (id == R.raw.cat_noon || id == R.raw.cat_noon_still) {
        // Both noon SVGs start with four bowl/fish paths and three steam groups. Reuse
        // the same foreground for other poses. WHITE maps to the current theme surface.
        val props = group.children.take(7).toMutableList()
        props[0] = props[0].copy(fill = WHITE)
        val meal = CatArtwork(group.copy(children = props))
        val cat = group.copy(children = group.children.drop(props.size))
        return CatArtwork(root.copy(children = listOf(cat, meal.root)), meal = meal)
    }
    // The three larger drawings mark their body. Fit it alone, leaving the toys free to move
    // past the edge. The other poses already use the app's 150-unit coordinate system.
    val body = group.children.firstOrNull { it.role == "body" }?.path
        ?: return CatArtwork(root)
    val bounds = RectF().also { body.computeBounds(it, true) }
    val scale = 64f / bounds.height()
    return CatArtwork(root, scale, 30f - bounds.left * scale, bounds.bottom)
}

private fun drawNode(
    canvas: Canvas, node: CatNode, paint: Paint, seconds: Float,
    ink: Int, background: Int, danger: Int,
) {
    var path = node.path
    var opacity = node.opacity
    var fillOpacity = node.fillOpacity
    val save = canvas.save()
    node.matrix?.let { canvas.concat(it) }
    for (i in node.animations.indices) {
        val track = node.animations[i]
        when (track.property) {
            "d" -> path = track.path(seconds)
            "opacity" -> opacity = track.sample(seconds)[0]
            "fill-opacity" -> fillOpacity = track.sample(seconds)[0]
            "translate" -> track.sample(seconds).let { canvas.translate(it[0], it[1]) }
            "rotate" -> track.sample(seconds).let { canvas.rotate(it[0], it[1], it[2]) }
            "scale" -> track.sample(seconds).let { canvas.scale(it[0], it.last()) }
        }
    }
    if (opacity > 0f) {
        node.clip?.let { canvas.clipPath(it) }
        // Group opacity applies to the composited result, particularly during blinks.
        if (opacity < 1f) canvas.saveLayerAlpha(null, (opacity * 255f + .5f).toInt())
        fun themed(color: Int) = when (color) {
            CAT_INK -> ink
            WHITE -> background
            RED -> danger
            else -> color
        }
        if (path != null) {
            if (node.fill != 0 && fillOpacity > 0f) {
                paint.style = Paint.Style.FILL
                paint.pathEffect = null
                paint.color = themed(node.fill)
                paint.alpha = (fillOpacity * 255f + .5f).toInt()
                canvas.drawPath(path, paint)
            }
            if (node.stroke != 0) {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = node.width
                paint.pathEffect = node.dash
                paint.color = themed(node.stroke)
                canvas.drawPath(path, paint)
            }
        }
        for (i in node.children.indices) {
            drawNode(canvas, node.children[i], paint, seconds, ink, background, danger)
        }
    }
    canvas.restoreToCount(save)
}

internal fun DrawScope.drawCatArtwork(art: CatArtwork, seconds: Float, ink: Color, background: Color) {
    drawIntoCanvas {
        val canvas = it.nativeCanvas
        val save = canvas.save()
        canvas.translate(art.bodyLeft, 103f - art.ground * art.bodyScale)
        canvas.scale(art.bodyScale, art.bodyScale)
        drawNode(canvas, art.root, art.paint, seconds, ink.toArgb(), background.toArgb(), Kongye.Danger.toArgb())
        canvas.restoreToCount(save)
    }
}
