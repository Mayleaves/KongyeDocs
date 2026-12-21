package com.kongye.docs

import android.content.Context
import android.graphics.Bitmap
import android.graphics.RectF
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.kongye.docs.ui.home.*
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

internal object CatMotionRegression {
    // Include the toys to the left of the regular 150-unit viewport.
    private const val SCALE = 4
    private const val WIDTH = 190 * SCALE
    private const val HEIGHT = 160 * SCALE
    private fun x(value: Float) = ((value + 20) * SCALE).roundToInt()
    private fun y(value: Float) = ((value + 5) * SCALE).roundToInt()

    fun run(context: Context, pass: (String) -> Unit) {
        val folder = File(context.getExternalFilesDir(null), "cat-motion-v17")
        check(folder.isDirectory || folder.mkdirs())
        // Sample the actual SVG timelines without waiting for wall-clock playback.
        val poses = listOf(
            R.raw.cat_snore to listOf(0, 430, 1300),
            R.raw.cat_wand to listOf(0, 800, 2400),
            R.raw.cat_mouse to listOf(0, 1500, 2260, 3100),
            R.raw.cat_noon to listOf(0, 2632, 6150),
            R.raw.cat_pet to listOf(0, 950, 1900),
            R.raw.cat_fierce to listOf(0, 750, 1500),
            R.raw.cat_stretch to listOf(0, 950, 1900),
            R.raw.cat_clingy to listOf(0, 900, 1800),
            R.raw.cat_wink to listOf(0, 324, 900),
            R.raw.cat_jump to listOf(0, 400, 800),
            R.raw.cat_meow to listOf(0, 733, 1467)
        )
        check(poses.map { it.first }.toSet() == CatPose.entries.map { it.animated }.toSet())
        for ((id, times) in poses) {
            val name = context.resources.getResourceEntryName(id).removePrefix("cat_")
            val art = loadCatArtwork(context.resources, id)
            checkTree(id, art)
            for (dark in listOf(false, true)) {
                val ink = if (dark) Color(0xffc9c9c9) else Color(0xff424242)
                val bg = if (dark) Color(0xff1c1d1f) else Color.White
                val frames = mutableListOf<Bitmap>()
                try {
                    for (ms in times) {
                        val frame = render(art, ms / 1000f, ink, bg)
                        frames += frame
                        val file = File(folder, "$name-$ms" + (if (dark) "-dark" else "") + ".png")
                        file.outputStream().use { check(frame.compress(Bitmap.CompressFormat.PNG, 100, it)) }
                        // Jump and clingy deliberately move away from the seated baseline.
                        if (ms == 0 || (id != R.raw.cat_jump && id != R.raw.cat_clingy)) {
                            check((73..82).all { frame.getPixel(x(it.toFloat()), y(103f)) == ink.toArgb() }) {
                                "${file.name}: expected a seated baseline at y=103 in the requested ink"
                            }
                        }
                        check(frame.getPixel(x(76f), y(88f)) == bg.toArgb()) { "${file.name}: wrong body fill" }
                    }
                    check(frames.zipWithNext().all { (a, b) -> !a.sameAs(b) }) { "$name animation stalled" }
                    checkRegions(id, name, art, frames)
                } finally {
                    frames.forEach { it.recycle() }
                }
            }
            pass("v17-$name-animated-in-light-and-dark")
        }
        for (pose in CatPose.entries) {
            val still = loadCatArtwork(context.resources, pose.still)
            val a = render(still, 0f, Color(0xff424242), Color.White)
            val b = render(still, 1.5f, Color(0xff424242), Color.White)
            try {
                check(a.sameAs(b)) { "$pose should stay still when animation is disabled" }
                val pixels = IntArray(WIDTH * HEIGHT)
                a.getPixels(pixels, 0, WIDTH, 0, 0, WIDTH, HEIGHT)
                check(pixels.count { it == 0xff424242.toInt() } > 4000) { "$pose missing its outline" }
            } finally {
                a.recycle()
                b.recycle()
            }
        }
        pass("all-eleven-static-poses-use-approved-ink-and-stay-still")
        checkForeground(context, folder)
        pass("stretch-behind-bowl-and-yarn-ball-in-front-of-loose-strand-in-both-themes")
    }

    private fun checkForeground(context: Context, folder: File) {
        val res = context.resources
        val yarn = loadCatYarn(res)
        for (still in listOf(false, true)) {
            val meal = requireNotNull(loadCatArtwork(res, if (still) R.raw.cat_noon_still else R.raw.cat_noon).meal)
            val stretch = loadCatArtwork(res, if (still) R.raw.cat_stretch_still else R.raw.cat_stretch)
            for (dark in listOf(false, true)) {
                val ink = if (dark) Color(0xffc9c9c9) else Color(0xff424242)
                val bg = if (dark) Color(0xff1c1d1f) else Color.White
                for (part in listOf(DayPart.NOON, DayPart.AFTERNOON)) {
                    fun frame(withCat: Boolean, seconds: Float = 1.9f) = renderScene(bg) {
                        drawCatWithDayProps(part, seconds, ink, bg, yarn, meal) {
                            if (withCat) drawCatArtwork(stretch, seconds, ink, bg)
                        }
                    }
                    val prop = frame(false)
                    val combined = frame(true)
                    try {
                        // At maximum stretch the left contour passes through both solid props.
                        val top = if (part == DayPart.NOON) 93f else 90f
                        for (px in x(18f)..x(22f)) for (py in y(top)..y(99f)) {
                            check(combined.getPixel(px,py) == prop.getPixel(px,py)) {
                                "Cat visible inside $part prop at $px,$py (still=$still, dark=$dark)"
                            }
                        }
                        check(!combined.sameAs(prop))
                        if (part == DayPart.AFTERNOON) {
                            // The loose end crosses the filled body only when the cat stretches.
                            val dx = x(31.75f)
                            val dy = y(100.5f)
                            check(prop.getPixel(dx,dy) == ink.toArgb())
                            check(combined.getPixel(dx,dy) == bg.toArgb()) { "Strand drawn over stretched cat" }
                            if (!still) {
                                val seated = frame(true, 0f)
                                try {
                                    check(seated.getPixel(dx,dy) == ink.toArgb()) { "Visible strand missing" }
                                    val file = File(folder, "seated-yarn-" + (if (dark) "dark" else "light") + ".png")
                                    file.outputStream().use { check(seated.compress(Bitmap.CompressFormat.PNG, 100, it)) }
                                } finally {
                                    seated.recycle()
                                }
                            }
                        }
                        if (!still) {
                            val file = File(folder, "stretch-$part-" + (if (dark) "dark" else "light") + ".png")
                            file.outputStream().use { check(combined.compress(Bitmap.CompressFormat.PNG, 100, it)) }
                        }
                    } finally {
                        prop.recycle()
                        combined.recycle()
                    }
                }
            }
        }
    }

    private fun render(art: CatArtwork, seconds: Float, ink: Color, bg: Color) =
        renderScene(bg) { drawCatArtwork(art, seconds, ink, bg) }

    private fun renderScene(bg: Color, scene: DrawScope.() -> Unit): Bitmap {
        val bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        CanvasDrawScope().draw(
            Density(1f), LayoutDirection.Ltr, Canvas(bitmap.asImageBitmap()), Size(WIDTH.toFloat(), HEIGHT.toFloat())
        ) {
            drawRect(bg)
            withTransform({
                scale(SCALE.toFloat(), SCALE.toFloat(), pivot = Offset.Zero)
                translate(20f, 5f)
            }) { scene() }
        }
        return bitmap
    }

    private fun checkTree(id: Int, art: CatArtwork) {
        val nodes = mutableListOf<CatNode>()
        fun visit(node: CatNode) {
            nodes += node
            node.children.forEach(::visit)
        }
        visit(art.root)
        val tracks = nodes.flatMap { it.animations }
        check(tracks.isNotEmpty())
        if (id == R.raw.cat_snore || id == R.raw.cat_wand || id == R.raw.cat_mouse) {
            val body = nodes.single { it.role == "body" }
            val bounds = RectF().also { requireNotNull(body.path).computeBounds(it, true) }
            check(body.animations.isEmpty())
            check(abs(bounds.height() * art.bodyScale - 64f) < .001f)
            check(abs(bounds.left * art.bodyScale + art.bodyLeft - 30f) < .001f)
            check(abs(bounds.bottom - art.ground) < .001f)
        }
        if (id == R.raw.cat_wand || id == R.raw.cat_mouse) {
            val eyes = nodes.filter { it.clip != null }
            check(eyes.size == 2)
            val gazes = eyes.map { eye -> eye.children.flatMap { it.animations }.single { it.property == "translate" } }
            val time = if (id == R.raw.cat_wand) .8f else 3.1f
            check(gazes[0].sample(time).contentEquals(gazes[1].sample(time)))
            check(abs(gazes[0].sample(0f)[0] - gazes[0].sample(time)[0]) > 1f)
        }
        if (id == R.raw.cat_wand) {
            // The dashed cord rotates about the rod tip, inside the rod's rotating group.
            val lure = nodes.single { node -> node.children.any { it.dash != null } }
            val rod = nodes.single { node -> node.children.any { it === lure } }
            val pivot = lure.animations.single { it.property == "rotate" }.sample(.8f)
            check(pivot[1] == 53f && pivot[2] == 28f)
            check(rod.animations.any { it.property == "rotate" && it.sample(.8f)[0] > 3f })
        }
        if (id == R.raw.cat_snore) {
            // The three Zs have staggered phases and repeat every 34/15 seconds.
            val zs = nodes.filter { node -> node.animations.any { it.property == "opacity" } }
            check(zs.size == 3)
            for (z in zs) {
                val scale = z.animations.single { it.property == "scale" }
                val opacity = z.animations.single { it.property == "opacity" }
                val samples = (0..227).map { opacity.sample(it / 100f)[0] }
                check(samples.min() < .02f && samples.max() > .99f)
                check((0..227).maxOf { scale.sample(it / 100f)[0] } > 1.25f)
                check(abs(opacity.sample(.5f)[0] - opacity.sample(.5f + 34f / 15f)[0]) < .001f)
            }
        }
    }

    private fun checkRegions(id: Int, name: String, art: CatArtwork, frames: List<Bitmap>) {
        // Regions use each source's coordinates, so pose normalization is tested as drawn.
        fun pixels(frame: Bitmap, left: Int, top: Int, right: Int, bottom: Int): IntArray {
            val start = x(art.bodyLeft + left * art.bodyScale)
            val upper = y(103f + (top - art.ground) * art.bodyScale)
            val w = x(art.bodyLeft + right * art.bodyScale) - start
            val h = y(103f + (bottom - art.ground) * art.bodyScale) - upper
            return IntArray(w * h).also { frame.getPixels(it, 0, w, start, upper, w, h) }
        }
        fun region(label: String, left: Int, top: Int, right: Int, bottom: Int, moving: Boolean = true) {
            val first = pixels(frames.first(), left, top, right, bottom)
            if (!moving) check(first.any { it != first[0] }) { "$name $label region is blank" }
            val changes = frames.drop(1).maxOf { frame ->
                val other = pixels(frame, left, top, right, bottom)
                first.indices.count { first[it] != other[it] }
            }
            check(if (moving) changes > 20 else changes == 0) { "$name $label: $changes changed pixels" }
        }
        if (id == R.raw.cat_snore || id == R.raw.cat_mouse || id == R.raw.cat_wand) {
            region("back", 134, 73, 158, 99, moving = false)
            region("ears", 68, 42, 124, 65, moving = false)
        }
        when (id) {
            R.raw.cat_snore -> {
                region("mouth", 86, 79, 107, 94, moving = false)
                region("Z1", 132, 48, 147, 64)
                region("Z2", 148, 36, 162, 49)
                region("Z3", 161, 17, 181, 37)
                region("tail", 155, 130, 205, 170)
            }
            R.raw.cat_wand, R.raw.cat_mouse -> {
                val wand = id == R.raw.cat_wand
                val eyeY = if (wand) 76 else 83
                region("left gaze", 76, eyeY - 5, 91, eyeY + 6)
                region("right gaze", 101, eyeY - 5, 116, eyeY + 6)
                if (wand) {
                    region("paw", 50, 84, 75, 112)
                    region("fish", 27, 40, 65, 74)
                    region("tail", 152, 130, 210, 171)
                } else {
                    region("raised paw", 61, 94, 85, 111)
                    region("mouse", 16, 102, 45, 127)
                    region("tail", 174, 53, 212, 104)
                }
            }
            R.raw.cat_noon -> {
                region("steam", 5, 53, 24, 79)
                region("blink", 37, 62, 74, 74)
                region("bowl", 4, 91, 27, 104, moving = false)
            }
            R.raw.cat_pet -> region("floating heart", 32, 30, 47, 55)
            R.raw.cat_fierce -> region("anger mark", 81, 39, 95, 53)
            R.raw.cat_stretch -> region("stretch", 17, 37, 43, 61)
            R.raw.cat_clingy -> region("tilt", 24, 35, 48, 60)
            R.raw.cat_wink -> {
                region("left eye", 37, 62, 54, 74, moving = false)
                region("right eye", 57, 62, 74, 74)
            }
            R.raw.cat_jump -> region("lift", 74, 91, 85, 106)
            R.raw.cat_meow -> region("mouth", 49, 71, 62, 82)
        }
    }
}
