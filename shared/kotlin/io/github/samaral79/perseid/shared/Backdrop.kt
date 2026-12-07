package io.github.samaral79.perseid.shared

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.Rect
import kotlin.math.ceil
import kotlin.math.max

/** The sharp wallpaper, plus a tiny blurred copy that is stretched for glass and the app grid. */
class Backdrop(val sharp: Bitmap, val blurred: Bitmap) {

    companion object {
        private const val BLUR_SHORT_SIDE = 54

        /** Decodes [source] to cover [width] x [height]. Throws IOException if it is not an image. */
        fun decode(source: ImageDecoder.Source, width: Int, height: Int): Backdrop {
            // A hardware bitmap lives only in graphics memory, so there is no second copy on the heap.
            val sharp = cover(source, width, height, ImageDecoder.ALLOCATOR_HARDWARE)
            val shortSide = minOf(width, height)
            val w = width * BLUR_SHORT_SIDE / shortSide
            val h = height * BLUR_SHORT_SIDE / shortSide
            val small = cover(source, w, h, ImageDecoder.ALLOCATOR_SOFTWARE)
            val pixels = IntArray(w * h)
            small.getPixels(pixels, 0, w, 0, 0, w, h)
            small.recycle()
            val soft = Blur.box(pixels, w, h, radius = 3, passes = 3)
            return Backdrop(sharp, Bitmap.createBitmap(soft, w, h, Bitmap.Config.ARGB_8888))
        }

        /** Scales and crops [source] to fill exactly [width] x [height]. */
        fun cover(source: ImageDecoder.Source, width: Int, height: Int, allocation: Int): Bitmap =
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                val scale = max(width / info.size.width.toFloat(), height / info.size.height.toFloat())
                val w = max(width, ceil(info.size.width * scale).toInt())
                val h = max(height, ceil(info.size.height * scale).toInt())
                decoder.allocator = allocation
                decoder.setTargetSize(w, h)
                val left = (w - width) / 2
                val top = (h - height) / 2
                decoder.crop = Rect(left, top, left + width, top + height)
            }
    }
}

object Blur {
    /** Repeated box blur over opaque ARGB pixels; edges repeat the border pixel. */
    fun box(pixels: IntArray, width: Int, height: Int, radius: Int, passes: Int): IntArray {
        var current = pixels
        repeat(passes) {
            current = pass(current, width, height, radius, dx = 1, dy = 0)
            current = pass(current, width, height, radius, dx = 0, dy = 1)
        }
        return current
    }

    private fun pass(src: IntArray, width: Int, height: Int, radius: Int, dx: Int, dy: Int): IntArray {
        val size = radius * 2 + 1
        return IntArray(src.size) { i ->
            val x = i % width
            val y = i / width
            var r = 0
            var g = 0
            var b = 0
            for (k in -radius..radius) {
                val sx = (x + k * dx).coerceIn(0, width - 1)
                val sy = (y + k * dy).coerceIn(0, height - 1)
                val p = src[sy * width + sx]
                r += p shr 16 and 0xFF
                g += p shr 8 and 0xFF
                b += p and 0xFF
            }
            (0xFF shl 24) or (r / size shl 16) or (g / size shl 8) or (b / size)
        }
    }
}
