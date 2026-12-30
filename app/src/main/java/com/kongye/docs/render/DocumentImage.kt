package com.kongye.docs.render

import android.graphics.Bitmap
import android.graphics.Canvas
import java.io.DataOutputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.DeflaterOutputStream
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal interface ImageTiles {
    val width: Int
    val height: Int
    fun tile(top: Int, rows: Int): Bitmap
}

internal class DocumentImage(
    override val width: Int,
    override val height: Int,
    private val draw: (Canvas, Int, Int) -> Unit,
) : ImageTiles {
    // StaticLayout reuses its paint. A preview tile and the encoder must not draw it concurrently.
    @Synchronized
    private fun render(bitmap: Bitmap, top: Int) {
        draw(Canvas(bitmap), top, top + bitmap.height)
    }

    override fun tile(top: Int, rows: Int): Bitmap =
        Bitmap.createBitmap(width, minOf(rows, height - top), Bitmap.Config.ARGB_8888).also { render(it, top) }

    /** Feed all strips to a single PNG stream. Only one strip and one RGB row are retained. */
    suspend fun writePng(output: OutputStream) {
        val png = DataOutputStream(output.buffered())
        png.writeLong(0x89504E470D0A1A0AUL.toLong())
        val header = ByteBuffer.allocate(13).putInt(width).putInt(height).put(8).put(2).array()
        png.chunk("IHDR", header, 0, header.size)
        val chunks = object : OutputStream() {
            override fun write(b: Int) = write(byteArrayOf(b.toByte()))
            override fun write(b: ByteArray, off: Int, len: Int) = png.chunk("IDAT", b, off, len)
        }
        val strip = Bitmap.createBitmap(width, minOf(1024, height), Bitmap.Config.ARGB_8888)
        val deflater = Deflater()
        try {
            val pixels = IntArray(width)
            val row = ByteArray(1 + width * 3) // PNG filter 0, opaque RGB
            DeflaterOutputStream(chunks, deflater, 32768).use { stream ->
                for (top in 0 until height step strip.height) {
                    currentCoroutineContext().ensureActive()
                    render(strip, top)
                    for (y in 0 until minOf(strip.height, height - top)) {
                        strip.getPixels(pixels, 0, width, 0, y, width, 1)
                        var pos = 1
                        for (pixel in pixels) {
                            row[pos++] = (pixel ushr 16).toByte()
                            row[pos++] = (pixel ushr 8).toByte()
                            row[pos++] = pixel.toByte()
                        }
                        stream.write(row)
                    }
                }
            }
        } finally {
            strip.recycle()
            deflater.end()
        }
        png.chunk("IEND", byteArrayOf(), 0, 0)
        png.flush()
    }

    private fun DataOutputStream.chunk(type: String, bytes: ByteArray, offset: Int, length: Int) {
        val tag = type.toByteArray(Charsets.US_ASCII)
        writeInt(length)
        write(tag)
        write(bytes, offset, length)
        val crc = CRC32()
        crc.update(tag)
        crc.update(bytes, offset, length)
        writeInt(crc.value.toInt())
    }
}
