package io.github.samaral79.perseid

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.os.Environment
import android.util.Log
import io.github.samaral79.perseid.shared.Backdrop
import java.io.File
import java.io.IOException

/** Finds the picture to show behind the home screen. */
object Wallpaper {
    private val EXTENSIONS = setOf("jpg", "jpeg", "png", "webp")

    private fun saved(context: Context) = File(context.filesDir, "wallpaper.jpg")

    /** Loads the user's wallpaper, as last seen by [refresh], or the bundled one. */
    fun load(context: Context, width: Int, height: Int): Backdrop {
        val saved = saved(context)
        if (saved.exists()) {
            try {
                return Backdrop.decode(ImageDecoder.createSource(saved), width, height)
            } catch (e: IOException) {
                Log.w("Perseid", "Ignoring unreadable custom wallpaper", e)
            }
        }
        return Backdrop.decode(ImageDecoder.createSource(context.resources, R.drawable.wallpaper), width, height)
    }

    private val pictures: File
        get() = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)

    /** A small version for lists, or null if the picture cannot be read. */
    fun thumbnail(context: Context, name: String, width: Int, height: Int): Bitmap? = try {
        val source = if (name == Prefs.BUNDLED) ImageDecoder.createSource(context.resources, R.drawable.wallpaper)
        else ImageDecoder.createSource(File(pictures, name))
        Backdrop.cover(source, width, height, ImageDecoder.ALLOCATOR_DEFAULT)
    } catch (e: IOException) {
        Log.w("Perseid", "No thumbnail for $name", e)
        null
    }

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
}
