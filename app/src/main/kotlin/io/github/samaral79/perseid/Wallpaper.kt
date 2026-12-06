package io.github.samaral79.perseid

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.Rect
import android.os.Environment
import android.util.Log
import java.io.File
import java.io.IOException
import kotlin.math.ceil
import kotlin.math.max

/** The sharp wallpaper, plus a tiny blurred copy that is stretched for glass and the app grid. */
class Wallpaper(val sharp: Bitmap, val blurred: Bitmap) {

    companion object {
        private val EXTENSIONS = setOf("jpg", "jpeg", "png", "webp")
        private const val BLUR_WIDTH = 96
        private const val BLUR_HEIGHT = 54

        private fun saved(context: Context) = File(context.filesDir, "wallpaper.jpg")

        /** Loads the user's wallpaper, as last seen by [refresh], or the bundled one. */
        fun load(context: Context, width: Int, height: Int): Wallpaper {
            val saved = saved(context)
            if (saved.exists()) {
                try {
                    return decode(ImageDecoder.createSource(saved), width, height)
                } catch (e: IOException) {
                    Log.w("Perseid", "Ignoring unreadable custom wallpaper", e)
                }
            }
            return decode(ImageDecoder.createSource(context.resources, R.drawable.wallpaper), width, height)
        }

        private val pictures: File
            get() = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)

        /** Names of the pictures the user can choose from. */
        fun available(): List<String> = pictures.listFiles().orEmpty()
            .filter { it.isFile && it.canRead() && it.extension.lowercase() in EXTENSIONS }
            .map { it.name }
            .sortedWith(String.CASE_INSENSITIVE_ORDER)

        /** Picks up a newly chosen, changed or removed picture. Returns whether anything changed. */
        fun refresh(context: Context): Boolean {
            val name = Prefs(context).wallpaper
            if (name == Prefs.BUNDLED) return saved(context).delete()
            val mounted = Environment.getExternalStorageState() == Environment.MEDIA_MOUNTED
            return try {
                sync(File(pictures, name), saved(context), mounted)
            } catch (e: IOException) {
                Log.w("Perseid", "Could not copy the custom wallpaper", e)
                false
            }
        }

        /**
         * Keeps [saved] equal to [custom]. We need our own copy because shared storage is not
         * mounted yet when the home screen starts at boot, although its folders already exist.
         */
        internal fun sync(custom: File, saved: File, mounted: Boolean): Boolean {
            if (!mounted) return false
            if (!custom.canRead()) return saved.delete()
            if (custom.length() == saved.length() && custom.lastModified() == saved.lastModified()) return false
            val partial = File(saved.path + ".tmp")
            custom.copyTo(partial, overwrite = true)
            partial.setLastModified(custom.lastModified())
            if (!partial.renameTo(saved)) throw IOException("Could not save $saved")
            return true
        }

        private fun decode(source: ImageDecoder.Source, width: Int, height: Int): Wallpaper {
            // A hardware bitmap lives only in graphics memory, so there is no second copy on the heap.
            val sharp = cover(source, width, height, ImageDecoder.ALLOCATOR_HARDWARE)
            val small = cover(source, BLUR_WIDTH, BLUR_HEIGHT, ImageDecoder.ALLOCATOR_SOFTWARE)
            val pixels = IntArray(BLUR_WIDTH * BLUR_HEIGHT)
            small.getPixels(pixels, 0, BLUR_WIDTH, 0, 0, BLUR_WIDTH, BLUR_HEIGHT)
            small.recycle()
            val soft = Blur.box(pixels, BLUR_WIDTH, BLUR_HEIGHT, radius = 3, passes = 3)
            return Wallpaper(sharp, Bitmap.createBitmap(soft, BLUR_WIDTH, BLUR_HEIGHT, Bitmap.Config.ARGB_8888))
        }

        private fun cover(source: ImageDecoder.Source, width: Int, height: Int, allocation: Int): Bitmap =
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
