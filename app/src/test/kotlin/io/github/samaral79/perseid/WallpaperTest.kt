package io.github.samaral79.perseid

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class WallpaperTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun `saved copy follows the custom wallpaper`() {
        val custom = File(folder.root, "perseid.jpg")
        val saved = File(folder.root, "saved.jpg")

        custom.writeText("one")
        assertTrue(Wallpaper.sync(custom, saved, mounted = true))
        assertEquals("one", saved.readText())
        assertFalse(Wallpaper.sync(custom, saved, mounted = true))

        custom.writeText("another")
        assertTrue(Wallpaper.sync(custom, saved, mounted = true))
        assertEquals("another", saved.readText())

        custom.delete()
        // At boot the file looks unreadable only because storage is not mounted yet.
        assertFalse(Wallpaper.sync(custom, saved, mounted = false))
        assertEquals("another", saved.readText())

        assertTrue(Wallpaper.sync(custom, saved, mounted = true))
        assertFalse(saved.exists())
    }
}
