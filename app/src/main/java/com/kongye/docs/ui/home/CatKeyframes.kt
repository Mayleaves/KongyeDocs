package com.kongye.docs.ui.home

import android.graphics.Path
import androidx.compose.animation.core.CubicBezierEasing
import org.xmlpull.v1.XmlPullParser

/** One looping animation in a bundled line-cat SVG. Reads only the current start tag. */
internal class CatKeyframes(xml: XmlPullParser) {
    val property: String
    private val duration: Float
    private val frames: Array<FloatArray>
    private val times: FloatArray
    private val easing: Array<CubicBezierEasing>?
    private val result: FloatArray
    private val commands: String
    private val outline: Path?

    init {
        fun attr(name: String): String? = xml.getAttributeValue(null, name)
        fun required(name: String) = requireNotNull(attr(name)) { "Missing SVG animation attribute $name" }

        val name = required("attributeName")
        property = if (name == "transform") required("type") else name
        // Every track starts at zero and repeats indefinitely, including independent tail and steam cycles.
        duration = required("dur").removeSuffix("s").toFloat()
        require(duration > 0f)
        val values = required("values").split(';')
        require(values.size >= 2)
        commands = if (property == "d") values.first().filter(Char::isLetter) else ""
        outline = if (property == "d") Path() else null
        frames = Array(values.size) { i ->
            if (property == "d") require(values[i].filter(Char::isLetter) == commands)
            numbers(values[i])
        }
        result = FloatArray(frames.first().size)
        require(frames.all { it.size == result.size })

        times = attr("keyTimes")?.split(';')?.let { keys ->
            FloatArray(keys.size) { keys[it].toFloat() }
        } ?: FloatArray(frames.size) { it.toFloat() / frames.lastIndex }
        require(times.size == frames.size && times.first() == 0f && times.last() == 1f)
        require((1..times.lastIndex).all { times[it] > times[it - 1] })
        easing = when (attr("calcMode")) {
            null, "linear" -> null
            "spline" -> {
                val splines = required("keySplines").split(';')
                require(splines.size == frames.lastIndex)
                Array(splines.size) { i ->
                    val p = numbers(splines[i])
                    CubicBezierEasing(p[0], p[1], p[2], p[3])
                }
            }
            else -> error("Unsupported SVG animation mode")
        }
    }

    /** Borrowed until the next sample. A single scale component applies to both axes. */
    fun sample(seconds: Float): FloatArray {
        val phase = if (seconds <= 0f) 0f else (seconds % duration) / duration
        val hit = times.binarySearch(phase)
        if (hit >= 0) return frames[hit].copyInto(result)
        val i = -hit - 2
        val fraction = (phase - times[i]) / (times[i + 1] - times[i])
        val weight = easing?.get(i)?.transform(fraction) ?: fraction
        val a = frames[i]
        val b = frames[i + 1]
        for (j in result.indices) result[j] = a[j] + (b[j] - a[j]) * weight
        return result
    }

    /** The four morph tracks use explicit absolute commands and identical topology across frames. */
    fun path(seconds: Float): Path {
        val path = checkNotNull(outline)
        val p = sample(seconds)
        path.rewind()
        var i = 0
        for (command in commands) {
            when (command) {
                'M' -> path.moveTo(p[i++], p[i++])
                'L' -> path.lineTo(p[i++], p[i++])
                'Q' -> path.quadTo(p[i++], p[i++], p[i++], p[i++])
                'C' -> path.cubicTo(p[i++], p[i++], p[i++], p[i++], p[i++], p[i++])
                'Z' -> path.close()
                else -> error("Unsupported morph command $command")
            }
        }
        return path
    }

    private companion object {
        val separators = Regex("""[\s,MLCQZ]+""")

        fun numbers(value: String): FloatArray {
            val parts = value.split(separators).filter { it.isNotEmpty() }
            return FloatArray(parts.size) { parts[it].toFloat() }
        }
    }
}
